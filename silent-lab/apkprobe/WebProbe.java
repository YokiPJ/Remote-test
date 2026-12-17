package com.yoki.silentprobe;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.os.*;
import android.webkit.*;
import android.view.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.HashSet;
public class WebProbe extends Instrumentation {
 VirtualDisplay vd; ImageReader reader; Presentation p; WebView web; HandlerThread ht;
 AtomicInteger frames=new AtomicInteger(), changes=new AtomicInteger(), errors=new AtomicInteger();
 HashSet<Integer> seen=new HashSet<>();
 MjpegStream stream; long lastStream=0; boolean streaming=false; boolean live=false; volatile boolean snapshot=false; volatile String shot="idle"; File dir; public void onCreate(Bundle b){super.onCreate(b);live=b!=null&&"1".equals(b.getString("live"));streaming=b!=null&&"1".equals(b.getString("stream"));if(streaming)live=true;start();}
 String js(String expression)throws Exception{
  CountDownLatch l=new CountDownLatch(1); AtomicReference<String> value=new AtomicReference<>("timeout");
  runOnMainSync(()->web.evaluateJavascript(expression,v->{value.set(v);l.countDown();}));
  l.await(2,TimeUnit.SECONDS);return value.get();
 }

 void write(String name,String value)throws Exception{File temp=new File(dir,name+".tmp");try(FileOutputStream o=new FileOutputStream(temp)){o.write(value.getBytes("UTF-8"));}if(!temp.renameTo(new File(dir,name)))throw new IOException("rename");}
 void liveLoop(Bundle r)throws Exception{
  File command=new File(dir,"command");command.delete();new File(dir,"frame.png").delete();
  js("window.strikezone.start();true");write("status","READY "+js("window.strikezone.stats()"));
  long until=SystemClock.elapsedRealtime()+(streaming?90000:30000);int count=0;
  while(SystemClock.elapsedRealtime()<until){
   if(command.exists()){String line;try(BufferedReader br=new BufferedReader(new FileReader(command))){line=br.readLine();}command.delete();if(line==null)continue;
    String[] a=line.trim().split(" ",2);String id=a[0],op=a.length>1?a[1]:"";String out;
    if("forward".equals(op)){out=js("dispatchEvent(new KeyboardEvent('keydown',{code:'KeyW'}));true");}
    else if("stop".equals(op)){out=js("dispatchEvent(new KeyboardEvent('keyup',{code:'KeyW'}));dispatchEvent(new KeyboardEvent('keyup',{code:'KeyF'}));true");}
    else if("fire".equals(op)){out=js("dispatchEvent(new KeyboardEvent('keydown',{code:'KeyF'}));true");}
    else if("reload".equals(op)){out=js("dispatchEvent(new KeyboardEvent('keydown',{code:'KeyR'}));dispatchEvent(new KeyboardEvent('keyup',{code:'KeyR'}));true");}
    else if("snapshot".equals(op)){shot="pending";snapshot=true;for(int i=0;i<20&&"pending".equals(shot);i++)Thread.sleep(100);out=shot;}
    else if("stats".equals(op)){out=js("window.strikezone.stats()");}
    else if("quit".equals(op)){write("status",id+" OK");break;}
    else {out="unknown command";}
    count++;write("status",id+" "+out);
   }Thread.sleep(75);
  }r.putInt("live_commands",count);r.putString("live_final",js("window.strikezone.stats()"));write("status","ENDED");
 }
 public void onStart(){
  Bundle r=new Bundle();
  try {
   Context ctx=getTargetContext(); dir=new File(ctx.getFilesDir(),"silent-session");dir.mkdirs();if(streaming){stream=new MjpegStream();stream.start();}
   ht=new HandlerThread("GameReader");ht.start();
   reader=ImageReader.newInstance(1280,720,PixelFormat.RGBA_8888,3);
   reader.setOnImageAvailableListener(q->{try(Image im=q.acquireLatestImage()){if(im!=null){frames.incrementAndGet();Image.Plane pl=im.getPlanes()[0];int h=1;for(int y=90;y<720;y+=90)for(int x=80;x<1280;x+=80)h=31*h+pl.getBuffer().getInt(y*pl.getRowStride()+x*pl.getPixelStride());if(seen.add(h))changes.incrementAndGet();if(stream!=null&&stream.hasClient()&&SystemClock.elapsedRealtime()-lastStream>=80){lastStream=SystemClock.elapsedRealtime();try{int stride=pl.getRowStride()/pl.getPixelStride();Bitmap raw=Bitmap.createBitmap(stride,720,Bitmap.Config.ARGB_8888);pl.getBuffer().rewind();raw.copyPixelsFromBuffer(pl.getBuffer());Bitmap scaled=Bitmap.createScaledBitmap(Bitmap.createBitmap(raw,0,0,1280,720),640,360,true);ByteArrayOutputStream b=new ByteArrayOutputStream();scaled.compress(Bitmap.CompressFormat.JPEG,70,b);stream.publish(b.toByteArray());scaled.recycle();raw.recycle();}catch(Exception ex){android.util.Log.w("YokiStream","frame",ex);}}if(snapshot){snapshot=false;try{int stride=pl.getRowStride()/pl.getPixelStride();Bitmap raw=Bitmap.createBitmap(stride,720,Bitmap.Config.ARGB_8888);pl.getBuffer().rewind();raw.copyPixelsFromBuffer(pl.getBuffer());Bitmap cropped=Bitmap.createBitmap(raw,0,0,1280,720);try(FileOutputStream out=new FileOutputStream(new File(dir,"frame.tmp"))){cropped.compress(Bitmap.CompressFormat.PNG,100,out);}new File(dir,"frame.tmp").renameTo(new File(dir,"frame.png"));if(cropped!=raw)cropped.recycle();raw.recycle();shot="saved";}catch(Exception e){shot=e.toString();}}}}catch(Exception e){}},new Handler(ht.getLooper()));
   DisplayManager dm=(DisplayManager)ctx.getSystemService(Context.DISPLAY_SERVICE);
   vd=dm.createVirtualDisplay("YOKI-Private-Game-Test",1280,720,160,reader.getSurface(),DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY|DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION);
   if(vd==null)throw new Exception("null display");
   r.putInt("display_id",vd.getDisplay().getDisplayId());
   runOnMainSync(()->{
    p=new Presentation(ctx,vd.getDisplay());
    web=new WebView(p.getContext());web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setBlockNetworkLoads(true);web.getSettings().setMediaPlaybackRequiresUserGesture(true);
    web.setWebChromeClient(new WebChromeClient(){public boolean onConsoleMessage(ConsoleMessage c){if(c.messageLevel()==ConsoleMessage.MessageLevel.ERROR){errors.incrementAndGet();android.util.Log.i("YokiGameProbe",c.message());}return true;}});
    web.setWebViewClient(new WebViewClient(){public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
     android.net.Uri u=req.getUrl();if(!"yoki.test".equals(u.getHost()))return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
     String path=u.getPath();if(path==null||path.contains(".."))return null;
     String mime=path.endsWith(".js")?"application/javascript":"text/html";
     try{return new WebResourceResponse(mime,"UTF-8",ctx.getAssets().open("game"+path));}catch(Exception e){return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));}
    }});
    p.setContentView(web);p.show();web.loadUrl("https://yoki.test/index.html");
   });
   boolean ready=false;for(int i=0;i<12;i++){Thread.sleep(400);if("true".equals(js("!!window.strikezone"))){ready=true;break;}}
   r.putBoolean("game_ready",ready);
   r.putString("menu",js("window.strikezone ? window.strikezone.stats() : {loading:document.getElementById('loading')?.textContent,visibility:document.visibilityState}"));
   if(ready&&live){liveLoop(r);} else if(ready){js("window.strikezone.start(); true");Thread.sleep(1000);int f=frames.get(),c=changes.get();long t=SystemClock.elapsedRealtime();r.putString("before",js("window.strikezone.stats()"));js("dispatchEvent(new KeyboardEvent('keydown',{code:'KeyW'}));dispatchEvent(new KeyboardEvent('keydown',{code:'KeyF'}));true");Thread.sleep(1800);js("dispatchEvent(new KeyboardEvent('keyup',{code:'KeyW'}));dispatchEvent(new KeyboardEvent('keyup',{code:'KeyF'}));true");r.putString("movement_fire",js("window.strikezone.stats()"));js("dispatchEvent(new KeyboardEvent('keydown',{code:'KeyR'}));dispatchEvent(new KeyboardEvent('keyup',{code:'KeyR'}));true");Thread.sleep(2500);r.putLong("sample_ms",SystemClock.elapsedRealtime()-t);r.putInt("sample_frames",frames.get()-f);r.putInt("sample_distinct",changes.get()-c);r.putString("after",js("window.strikezone.stats()"));}
   r.putInt("total_frames",frames.get());r.putInt("distinct_frames",changes.get());r.putInt("console_errors",errors.get());r.putInt("display_state",vd.getDisplay().getState());
  }catch(Throwable e){r.putString("error",android.util.Log.getStackTraceString(e));}
  finally{if(stream!=null){r.putInt("stream_frames",stream.frames.get());r.putInt("stream_sent",stream.sent.get());stream.close();}try{runOnMainSync(()->{if(web!=null){web.stopLoading();web.destroy();}if(p!=null)p.dismiss();});}catch(Throwable e){} if(vd!=null)vd.release();if(reader!=null)reader.close();if(ht!=null)ht.quitSafely();}
  r.putString("cleanup","released");finish(r.containsKey("error")?Activity.RESULT_CANCELED:Activity.RESULT_OK,r);
 }
}
