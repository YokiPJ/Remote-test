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
import java.nio.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public class AvcProbe extends WebProbe {
 MediaCodec codec; MediaMuxer mux; Surface input; Thread drain;
 volatile boolean draining=true; volatile String drainError="", encoderName="";
 AtomicInteger encoded=new AtomicInteger(), keys=new AtomicInteger();AtomicLong bytes=new AtomicLong();
 AvcStream liveAvc; boolean liveMode=false; int duration=20; int target=60, track=-1; boolean muxStarted=false;
 public void onCreate(Bundle b){if(b!=null&&"30".equals(b.getString("fps")))target=30;liveMode=b!=null&&"1".equals(b.getString("stream"));if(b!=null&&"90".equals(b.getString("seconds")))duration=90;super.onCreate(b);}
 void drainLoop(){
  MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
  try{while(draining){
   int index=codec.dequeueOutputBuffer(info,10000);
   if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){if(liveAvc!=null)liveAvc.config(codec.getOutputFormat());track=mux.addTrack(codec.getOutputFormat());mux.start();muxStarted=true;}
   else if(index>=0){
    ByteBuffer data=codec.getOutputBuffer(index);
    if(data!=null&&info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
     data.position(info.offset);data.limit(info.offset+info.size);
     if(liveAvc!=null)liveAvc.publish(data.duplicate(),info.presentationTimeUs,(info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)!=0);if(muxStarted)mux.writeSampleData(track,data,info);
     encoded.incrementAndGet();bytes.addAndGet(info.size);if((info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)!=0)keys.incrementAndGet();
    }
    codec.releaseOutputBuffer(index,false);
    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
   }
  }}catch(Throwable e){drainError=android.util.Log.getStackTraceString(e);}
 }
 @Override public void onStart(){
  Bundle r=new Bundle();
  File file=new File(getTargetContext().getFilesDir(),"silent-session/avc-test.mp4");
  try {
   Context ctx=getTargetContext();file.getParentFile().mkdirs();file.delete();if(liveMode){liveAvc=new AvcStream(ctx);liveAvc.start();}
   MediaFormat f=MediaFormat.createVideoFormat("video/avc",1280,720);
   f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
   f.setInteger(MediaFormat.KEY_BIT_RATE,2000000);
   f.setInteger(MediaFormat.KEY_FRAME_RATE,target);
   f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
   f.setFloat("max-fps-to-encoder",(float)target);
   codec=MediaCodec.createEncoderByType("video/avc");encoderName=codec.getName();r.putString("encoder",encoderName);r.putBoolean("hardware",codec.getCodecInfo().isHardwareAccelerated());
   codec.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);input=codec.createInputSurface();
   mux=new MediaMuxer(file.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);codec.start();
   drain=new Thread(this::drainLoop,"AVC-drain");drain.start();
   DisplayManager dm=(DisplayManager)ctx.getSystemService(Context.DISPLAY_SERVICE);
   vd=dm.createVirtualDisplay("YOKI-Private-AVC-Test",1280,720,160,input,DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY|DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION);
   if(vd==null)throw new IOException("no display");
   r.putInt("display_id",vd.getDisplay().getDisplayId());
   runOnMainSync(()->{
    p=new Presentation(ctx,vd.getDisplay());web=new WebView(p.getContext());
    web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setBlockNetworkLoads(true);
    web.setWebChromeClient(new WebChromeClient(){public boolean onConsoleMessage(ConsoleMessage c){if(c.messageLevel()==ConsoleMessage.MessageLevel.ERROR)errors.incrementAndGet();return true;}});
    web.setWebViewClient(new WebViewClient(){public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
     android.net.Uri u=req.getUrl();String path=u.getPath();if(!"yoki.test".equals(u.getHost())||path==null||path.contains(".."))return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
     try{return new WebResourceResponse(path.endsWith(".js")?"application/javascript":"text/html","UTF-8",ctx.getAssets().open("game"+path));}catch(Exception e){return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));}
    }});
    p.setContentView(web);p.show();web.loadUrl("https://yoki.test/index.html");
   });
   boolean ready=false;for(int i=0;i<14;i++){Thread.sleep(350);if("true".equals(js("!!window.strikezone"))){ready=true;break;}}
   if(!ready)throw new IOException("game not ready");
   js("window.strikezone.start();if(window.yokiLabStart)window.yokiLabStart();true");Thread.sleep(800);
   int base=encoded.get();long b=bytes.get(),begin=SystemClock.elapsedRealtime();
   r.putString("before",js("window.strikezone.stats()"));
   long stop=begin+(liveMode?duration*1000L:6000);int samples=0,locked=0;while(SystemClock.elapsedRealtime()<stop){Thread.sleep(1000);samples++;PowerManager pm=(PowerManager)ctx.getSystemService(Context.POWER_SERVICE);KeyguardManager km=(KeyguardManager)ctx.getSystemService(Context.KEYGUARD_SERVICE);if(!pm.isInteractive()&&km.isKeyguardLocked())locked++;if(samples%5==0)android.util.Log.i("YokiLab","interactive="+pm.isInteractive()+" locked="+km.isKeyguardLocked()+" "+js("JSON.stringify(window.yokiLab)"));}r.putInt("power_samples",samples);r.putInt("locked_samples",locked);r.putString("gameplay",js("JSON.stringify(window.yokiLab)"));
   long elapsed=SystemClock.elapsedRealtime()-begin;
   r.putInt("target_fps",target);r.putLong("sample_ms",elapsed);r.putInt("sample_frames",encoded.get()-base);r.putLong("sample_bytes",bytes.get()-b);r.putString("after",js("window.strikezone.stats()"));
   r.putInt("display_state",vd.getDisplay().getState());
  }catch(Throwable e){r.putString("error",android.util.Log.getStackTraceString(e));}
  finally{
   try{runOnMainSync(()->{if(web!=null){web.stopLoading();web.destroy();}if(p!=null)p.dismiss();});}catch(Throwable ignored){}
   if(vd!=null)vd.release();
   try{if(codec!=null)codec.signalEndOfInputStream();if(drain!=null)drain.join(2500);}catch(Exception ignored){}
   draining=false;try{if(drain!=null)drain.join(600);}catch(Exception ignored){}
   if(codec!=null){try{codec.stop();}catch(Exception ignored){}codec.release();}if(input!=null)input.release();
   if(mux!=null){try{if(muxStarted)mux.stop();}catch(Exception e){r.putString("mux_error",e.toString());}mux.release();}
  }
  if(liveAvc!=null){r.putInt("live_packets",liveAvc.sent.get());r.putInt("live_drops",liveAvc.drops.get());liveAvc.close();}r.putInt("encoded_frames",encoded.get());r.putInt("keyframes",keys.get());r.putInt("console_errors",errors.get());r.putLong("mp4_bytes",file.length());
  if(!drainError.isEmpty())r.putString("drain_error",drainError);
  try{MediaExtractor ex=new MediaExtractor();ex.setDataSource(file.getAbsolutePath());MediaFormat fmt=ex.getTrackFormat(0);ex.selectTrack(0);int n=0;while(ex.getSampleTime()>=0){n++;if(!ex.advance())break;}r.putInt("verified_mp4_samples",n);r.putString("verified_format",fmt.toString());ex.release();}catch(Exception e){r.putString("verify_error",e.toString());}
  r.putString("cleanup","released");finish(r.containsKey("error")||r.containsKey("drain_error")||r.containsKey("verify_error")?Activity.RESULT_CANCELED:Activity.RESULT_OK,r);
 }
}
