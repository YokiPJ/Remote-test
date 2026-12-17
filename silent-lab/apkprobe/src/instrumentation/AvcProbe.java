package com.yoki.silentprobe;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.Bundle;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Surface;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** H.264 surface benchmark and optional stream. No physical-screen capture. */
public final class AvcProbe extends BaseWebProbe {
    private MediaCodec codec;
    private MediaMuxer mux;
    private Surface input;
    private Thread drain;
    private volatile boolean draining=true,muxStarted=false,codecStarted=false;
    private volatile String drainError;
    private int track=-1;
    private final AtomicInteger encoded=new AtomicInteger(),keys=new AtomicInteger();
    private final AtomicLong bytes=new AtomicLong();
    private AvcStream stream;

    private void drainLoop(){
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        try{
            while(draining&&!Thread.currentThread().isInterrupted()){
                int index=codec.dequeueOutputBuffer(info,10000);
                if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    if(muxStarted)throw new IOException("encoder format changed twice");
                    MediaFormat format=codec.getOutputFormat();
                    if(stream!=null)stream.config(format);
                    track=mux.addTrack(format);if(track<0)throw new IOException("mux track unavailable");
                    mux.start();muxStarted=true;
                }else if(index>=0){
                    try{
                        ByteBuffer data=codec.getOutputBuffer(index);
                        if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                            if(data==null||!muxStarted||info.offset<0||(long)info.offset+info.size>data.capacity())throw new IOException("invalid codec output");
                            data.position(info.offset);data.limit(info.offset+info.size);
                            boolean key=(info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)!=0;
                            if(stream!=null)stream.publish(data.duplicate(),info.presentationTimeUs,key);
                            mux.writeSampleData(track,data,info);
                            encoded.incrementAndGet();bytes.addAndGet(info.size);if(key)keys.incrementAndGet();
                        }
                    }finally{codec.releaseOutputBuffer(index,false);}
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                }
            }
        }catch(Exception e){drainError=e.toString();android.util.Log.w("YokiAvc","encoder drain failed",e);}
    }
    @Override public void onStart(){
        Bundle r=new Bundle();Context ctx=getTargetContext();
        File file=new File(ctx.getFilesDir(),"silent-session/avc-test.mp4");
        try{
            config=new LabConfig(ctx,args);
            r.putString("scenario",config.scenario);r.putInt("seed",config.seed);r.putInt("target_fps",config.fps);
            if(!file.getParentFile().isDirectory()&&!file.getParentFile().mkdirs())throw new IOException("private directory unavailable");
            if(file.exists()&&!file.delete())throw new IOException("cannot replace previous private recording");
            if(config.stream){stream=new AvcStream(ctx);stream.start();}
            MediaFormat f=MediaFormat.createVideoFormat("video/avc",config.width,config.height);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(MediaFormat.KEY_BIT_RATE,config.bitrate);f.setInteger(MediaFormat.KEY_FRAME_RATE,config.fps);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,config.keyframeSeconds);f.setFloat("max-fps-to-encoder",config.fps);
            codec=MediaCodec.createEncoderByType("video/avc");
            r.putString("encoder",codec.getName());r.putBoolean("hardware",codec.getCodecInfo().isHardwareAccelerated());
            codec.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);input=codec.createInputSurface();
            mux=new MediaMuxer(file.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            codec.start();codecStarted=true;
            drain=new Thread(this::drainLoop,"YokiAvcDrain");drain.start();
            openGame(ctx,input,"YOKI-Private-AVC-Test",r);
            js("window.strikezone.start();if(window.yokiLabStart)window.yokiLabStart();true");Thread.sleep(800);
            int base=encoded.get();long baseBytes=bytes.get(),begin=SystemClock.elapsedRealtime();
            r.putString("before",js("window.strikezone.stats()"));
            PowerManager pm=(PowerManager)ctx.getSystemService(Context.POWER_SERVICE);
            KeyguardManager km=(KeyguardManager)ctx.getSystemService(Context.KEYGUARD_SERVICE);
            int samples=0,locked=0;
            while(SystemClock.elapsedRealtime()-begin<config.seconds*1000L){
                if(drainError!=null)throw new IOException("encoder failed: "+drainError);
                Thread.sleep(1000);samples++;
                if(!pm.isInteractive()&&km.isKeyguardLocked())locked++;
            }
            r.putInt("power_samples",samples);r.putInt("locked_samples",locked);
            if("locked".equals(config.scenario)&&locked!=samples)throw new IOException("locked scenario not maintained");
            r.putString("gameplay",js("JSON.stringify(window.yokiLab)"));
            r.putLong("sample_ms",SystemClock.elapsedRealtime()-begin);r.putInt("sample_frames",encoded.get()-base);r.putLong("sample_bytes",bytes.get()-baseBytes);
            r.putString("after",js("window.strikezone.stats()"));r.putInt("display_state",display.display().getState());
        }catch(Exception e){ProbeResults.error(r,"error",e);r.putBoolean("fallback_available",true);}
        finally{
            closeGame(r);
            if(codecStarted)ProbeResults.cleanup(r,"eos",()->codec.signalEndOfInputStream());
            if(drain!=null)ProbeResults.cleanup(r,"drain",()->drain.join(2500));
            draining=false;
            if(drain!=null&&drain.isAlive()){drain.interrupt();ProbeResults.cleanup(r,"drain_join",()->drain.join(1000));}
            if(codec!=null){
                if(codecStarted)ProbeResults.cleanup(r,"codec_stop",()->codec.stop());
                ProbeResults.cleanup(r,"codec_release",()->{codec.release();r.putBoolean("codec_released",true);});
            }
            if(input!=null)ProbeResults.cleanup(r,"surface",()->{input.release();r.putBoolean("input_surface_released",!input.isValid());});
            if(drain!=null&&drain.isAlive())r.putString("cleanup_thread","drain still alive");
            if(mux!=null){if(muxStarted)ProbeResults.cleanup(r,"mux_stop",()->mux.stop());ProbeResults.cleanup(r,"mux_release",()->{mux.release();r.putBoolean("mux_released",true);});}
            if(stream!=null){stream.close();r.putLong("live_packets",stream.sent.get());r.putLong("live_drops",stream.drops.get());r.putLong("live_bytes",stream.sentBytes.get());}
        }
        r.putInt("encoded_frames",encoded.get());r.putInt("keyframes",keys.get());r.putLong("encoded_bytes",bytes.get());r.putLong("mp4_bytes",file.length());
        if(drainError!=null)r.putString("drain_error",drainError);
        if(!r.containsKey("error")){
            MediaExtractor ex=new MediaExtractor();
            try{
                ex.setDataSource(file.getAbsolutePath());
                if(ex.getTrackCount()!=1)throw new IOException("expected one video track");
                MediaFormat fmt=ex.getTrackFormat(0);
                if(!"video/avc".equals(fmt.getString(MediaFormat.KEY_MIME))||fmt.getInteger(MediaFormat.KEY_WIDTH)!=config.width||fmt.getInteger(MediaFormat.KEY_HEIGHT)!=config.height)throw new IOException("invalid MP4 dimensions or codec");
                ex.selectTrack(0);int n=0,duplicates=0;long prev=-1;
                while(ex.getSampleTime()>=0){long pts=ex.getSampleTime();if(pts==prev)duplicates++;prev=pts;if(ex.getSampleSize()<=0)throw new IOException("empty sample");n++;if(!ex.advance())break;}
                r.putInt("verified_mp4_samples",n);r.putInt("duplicate_pts",duplicates);
                if(n==0||n!=encoded.get())throw new IOException("MP4 frame count mismatch");
            }catch(Exception e){ProbeResults.error(r,"verify_error",e);}finally{ex.release();}
        }
        r.putString("cleanup",ProbeResults.cleanupOk(r)?"released":"see result errors");
        finish(ProbeResults.ok(r)?Activity.RESULT_OK:Activity.RESULT_CANCELED,r);
    }
}
