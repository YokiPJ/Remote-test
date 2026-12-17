package com.yoki.silentprobe;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.media.Image;
import android.media.ImageReader;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;

/** ImageReader and MJPEG mode; private debug mailbox remains opt-in. */
public final class WebProbe extends BaseWebProbe {
    private ImageReader reader;
    private HandlerThread worker;
    private MjpegStream stream;
    private File dir;
    private long lastStream;
    private volatile boolean snapshot;
    private volatile String shot="idle";
    private final AtomicInteger frames=new AtomicInteger(),changes=new AtomicInteger(),captureErrors=new AtomicInteger();
    private final HashSet<Integer> seen=new HashSet<>();
    private void write(String name,String value)throws IOException{
        File tmp=new File(dir,name+".tmp");try(FileOutputStream out=new FileOutputStream(tmp)){out.write(value.getBytes(StandardCharsets.UTF_8));}
        if(!tmp.renameTo(new File(dir,name)))throw new IOException("mailbox rename failed");
    }
    private void capture(ImageReader q){
        try(Image im=q.acquireLatestImage()){
            if(im==null)return;
            frames.incrementAndGet();
            Image.Plane pl=im.getPlanes()[0];int hash=1;
            for(int y=config.height/8;y<config.height;y+=config.height/8)for(int x=config.width/16;x<config.width;x+=config.width/16)hash=31*hash+pl.getBuffer().getInt(y*pl.getRowStride()+x*pl.getPixelStride());
            if(seen.size()<4096&&seen.add(hash))changes.incrementAndGet();
            if(stream!=null&&stream.hasClient()&&SystemClock.elapsedRealtime()-lastStream>=config.jpegIntervalMs){
                lastStream=SystemClock.elapsedRealtime();
                try(ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    FrameCapture.write(im,config.width,config.height,640,360,Bitmap.CompressFormat.JPEG,config.jpegQuality,out);stream.publish(out.toByteArray());
                }
            }
            if(snapshot){
                snapshot=false;
                try(FileOutputStream out=new FileOutputStream(new File(dir,"frame.tmp"))){FrameCapture.write(im,config.width,config.height,config.width,config.height,Bitmap.CompressFormat.PNG,100,out);}
                if(!new File(dir,"frame.tmp").renameTo(new File(dir,"frame.png")))throw new IOException("snapshot rename failed");
                shot="saved";
            }
        }catch(Exception e){captureErrors.incrementAndGet();shot="failed";android.util.Log.w("YokiCapture","frame capture failed",e);}
    }
    private void mailbox(Bundle r,PowerSamples power)throws Exception{
        File command=new File(dir,"command");command.delete();write("status","READY "+js("window.strikezone.stats()"));
        long stop=SystemClock.elapsedRealtime()+config.seconds*1000L;int count=0;long nextSample=SystemClock.elapsedRealtime()+1000;
        while(SystemClock.elapsedRealtime()<stop){
            if(SystemClock.elapsedRealtime()>=nextSample){power.sample(r);nextSample=SystemClock.elapsedRealtime()+1000;}
            if(command.exists()){
                String line;try(BufferedReader br=new BufferedReader(new FileReader(command))){line=br.readLine();}command.delete();
                if(line==null||line.length()>256)continue;
                String[] a=line.trim().split(" ",2);String id=a[0],op=a.length>1?a[1]:"";
                if(!id.matches("[a-zA-Z0-9_-]{1,64}"))continue;
                String out;
                switch(op){
                    case "forward":out=js("dispatchEvent(new KeyboardEvent('keydown',{code:'KeyW'}));true");break;
                    case "stop":out=js("dispatchEvent(new KeyboardEvent('keyup',{code:'KeyW'}));dispatchEvent(new KeyboardEvent('keyup',{code:'KeyF'}));true");break;
                    case "fire":out=js("dispatchEvent(new KeyboardEvent('keydown',{code:'KeyF'}));true");break;
                    case "reload":out=js("dispatchEvent(new KeyboardEvent('keydown',{code:'KeyR'}));dispatchEvent(new KeyboardEvent('keyup',{code:'KeyR'}));true");break;
                    case "snapshot":shot="pending";snapshot=true;for(int i=0;i<20&&"pending".equals(shot);i++)Thread.sleep(100);out=shot;break;
                    case "stats":out=js("window.strikezone.stats()");break;
                    case "quit":write("status",id+" OK");r.putInt("live_commands",count);return;
                    default:out="unknown command";
                }
                count++;write("status",id+" "+out);
            }
            Thread.sleep(75);
        }
        r.putInt("live_commands",count);write("status","ENDED");
    }
    @Override public void onStart(){
        Bundle r=new Bundle();
        try{
            Context ctx=getTargetContext();config=new LabConfig(ctx,args);
            dir=new File(ctx.getFilesDir(),"silent-session");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("private directory unavailable");
            if(config.stream){stream=new MjpegStream();stream.start();}
            worker=new HandlerThread("YokiImageReader");worker.start();
            reader=ImageReader.newInstance(config.width,config.height,PixelFormat.RGBA_8888,3);
            reader.setOnImageAvailableListener(this::capture,new Handler(worker.getLooper()));
            openGame(ctx,reader.getSurface(),"YOKI-Private-Game-Test",r);
            js("window.strikezone.start();true");
            PowerSamples power=new PowerSamples(ctx);power.sample(r);
            long begin=SystemClock.elapsedRealtime();int base=frames.get();
            if(config.live){if("1".equals(args.getString("autoplay")))js("if(window.yokiLabStart)window.yokiLabStart();true");mailbox(r,power);}
            else{js("if(window.yokiLabStart)window.yokiLabStart();true");for(int i=0;i<config.seconds;i++){Thread.sleep(1000);power.sample(r);}}
            power.sample(r);power.requireLocked(config.scenario);
            r.putLong("sample_ms",SystemClock.elapsedRealtime()-begin);r.putInt("sample_frames",frames.get()-base);
            r.putString("after",js("window.strikezone.stats()"));r.putString("gameplay",js("JSON.stringify(window.yokiLab||null)"));r.putInt("display_state",display.display().getState());
        }catch(Exception e){ProbeResults.error(r,"error",e);}
        finally{
            closeGame(r);
            if(reader!=null)ProbeResults.cleanup(r,"listener",()->reader.setOnImageAvailableListener(null,null));
            if(worker!=null){worker.quitSafely();ProbeResults.cleanup(r,"reader_thread",()->worker.join(1500));if(worker.isAlive())r.putString("cleanup_thread","reader thread still alive");}
            if(reader!=null)ProbeResults.cleanup(r,"reader",()->reader.close());
            if(stream!=null){stream.close();r.putInt("stream_frames",stream.frames.get());r.putInt("stream_sent",stream.sent.get());r.putLong("live_drops",stream.drops.get());r.putLong("live_bytes",stream.sentBytes.get());}
        }
        r.putInt("total_frames",frames.get());r.putInt("distinct_frames",changes.get());r.putInt("capture_errors",captureErrors.get());
        if(captureErrors.get()>0)r.putString("capture_error","ImageReader callback failed");
        r.putString("cleanup",ProbeResults.cleanupOk(r)?"released":"see result errors");
        finish(ProbeResults.ok(r)?Activity.RESULT_OK:Activity.RESULT_CANCELED,r);
    }
}
