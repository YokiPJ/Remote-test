package com.yoki.silentprobe;
import android.app.Activity;
import android.app.Instrumentation;
import android.app.Presentation;
import android.content.Context;
import android.graphics.PixelFormat;
import android.media.Image;
import android.media.ImageReader;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.FrameLayout;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.HashSet;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
public class Probe extends Instrumentation {
 PrivateDisplay vd; ImageReader reader; Presentation p; GLSurfaceView gl; Button button; HandlerThread ht;
 AtomicInteger frames=new AtomicInteger(), colors=new AtomicInteger(), draws=new AtomicInteger(), clicks=new AtomicInteger(), glErrors=new AtomicInteger(),captureErrors=new AtomicInteger();
 HashSet<Integer> seen=new HashSet<>();
 volatile String renderer="unavailable";
 int w=480,h=270,target=60; public void onCreate(Bundle b){super.onCreate(b);if(b!=null){if("720".equals(b.getString("size"))){w=1280;h=720;}else if("540".equals(b.getString("size"))){w=960;h=540;}else if("360".equals(b.getString("size"))){w=640;h=360;} if("30".equals(b.getString("fps")))target=30;else if("120".equals(b.getString("fps")))target=120;}start();}
 public void onStart(){
  Bundle result=new Bundle();
  try {
   Context ctx=getTargetContext();
   ht=new HandlerThread("Reader"); ht.start();
   reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3);
   reader.setOnImageAvailableListener(r->{try(Image im=r.acquireLatestImage()){if(im!=null){frames.incrementAndGet(); Image.Plane pl=im.getPlanes()[0]; int offset=(h/2)*pl.getRowStride()+(w/2)*pl.getPixelStride(); int pixel=pl.getBuffer().getInt(offset); if(seen.add(pixel))colors.incrementAndGet();}}catch(Exception e){captureErrors.incrementAndGet();android.util.Log.w("YokiGL","capture failed",e);}},new Handler(ht.getLooper()));
   vd=new PrivateDisplay(ctx,"YOKI-Private-GL-Test",w,h,160,reader.getSurface());
   result.putInt("display_id",vd.display().getDisplayId());
   runOnMainSync(()->{
    p=new Presentation(ctx,vd.display());
    FrameLayout root=new FrameLayout(p.getContext());
    gl=new GLSurfaceView(p.getContext());gl.setEGLContextClientVersion(2);
    gl.setRenderer(new Scene());gl.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
    root.addView(gl,new FrameLayout.LayoutParams(-1,-1));
    button=new Button(p.getContext());button.setText("Test");button.setOnClickListener(v->clicks.incrementAndGet());
    FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(100,50,Gravity.TOP|Gravity.LEFT);root.addView(button,bp);
    p.setContentView(root);p.show();
   });
   Thread.sleep(500);
   int startDraws=draws.get(), startFrames=frames.get(); long begin=SystemClock.elapsedRealtime(); long startNs=SystemClock.elapsedRealtimeNanos(); int requested=target*6; for(int i=0;i<requested;i++){gl.requestRender(); long due=startNs+(i+1)*1000000000L/target; long rest=due-SystemClock.elapsedRealtimeNanos();if(rest>0)Thread.sleep(rest/1000000L,(int)(rest%1000000L));} result.putInt("requested",requested);result.putInt("target_fps",target);result.putString("resolution",w+"x"+h); long duration=SystemClock.elapsedRealtime()-begin; result.putLong("benchmark_ms",duration);result.putInt("benchmark_draws",draws.get()-startDraws);result.putInt("benchmark_frames",frames.get()-startFrames);
   runOnMainSync(()->{long t=SystemClock.uptimeMillis(); MotionEvent d=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,30,20,0);MotionEvent u=MotionEvent.obtain(t,t+30,MotionEvent.ACTION_UP,30,20,0);button.dispatchTouchEvent(d);button.dispatchTouchEvent(u);d.recycle();u.recycle();});
   Thread.sleep(400);
   result.putInt("frames",frames.get());result.putInt("distinct_sample_colors",colors.get());result.putInt("gl_draws",draws.get());result.putInt("gl_errors",glErrors.get());result.putInt("local_button_clicks",clicks.get());result.putString("gl_renderer",renderer);result.putInt("display_state",vd.display().getState());
  }catch(Exception e){ProbeResults.error(result,"error",e);}
  finally{ProbeResults.cleanup(result,"presentation",()->runOnMainSync(()->{if(TestActivity.current!=null)TestActivity.current.finish();if(gl!=null)gl.onPause();if(p!=null)p.dismiss();}));if(vd!=null){ProbeResults.cleanup(result,"display",()->vd.close());result.putBoolean("display_released",vd.released());if(!vd.released())result.putString("cleanup_display","display still registered");}if(reader!=null)ProbeResults.cleanup(result,"listener",()->reader.setOnImageAvailableListener(null,null));if(ht!=null){ht.quitSafely();ProbeResults.cleanup(result,"reader_thread",()->ht.join(1500));}if(reader!=null)ProbeResults.cleanup(result,"reader",()->reader.close());}
  result.putInt("capture_errors",captureErrors.get());if(captureErrors.get()>0)result.putString("capture_error","reader callback failed");result.putString("cleanup",ProbeResults.cleanupOk(result)?"released":"see result errors");
  finish(ProbeResults.ok(result)?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
 }
 class Scene implements GLSurfaceView.Renderer {
  int prog, pos, col; FloatBuffer verts;
  int shader(int type,String s){int id=GLES20.glCreateShader(type);GLES20.glShaderSource(id,s);GLES20.glCompileShader(id);return id;}
  public void onSurfaceCreated(GL10 unused,EGLConfig conf){
   renderer=GLES20.glGetString(GLES20.GL_RENDERER);
   prog=GLES20.glCreateProgram();GLES20.glAttachShader(prog,shader(GLES20.GL_VERTEX_SHADER,"attribute vec4 a;void main(){gl_Position=a;}"));GLES20.glAttachShader(prog,shader(GLES20.GL_FRAGMENT_SHADER,"precision mediump float;uniform vec4 c;void main(){gl_FragColor=c;}"));GLES20.glLinkProgram(prog);pos=GLES20.glGetAttribLocation(prog,"a");col=GLES20.glGetUniformLocation(prog,"c");
   verts=ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer();verts.put(new float[]{-0.9f,-0.8f,0.9f,-0.8f,0f,0.9f}).position(0);
  }
  public void onSurfaceChanged(GL10 u,int w,int h){GLES20.glViewport(0,0,w,h);}
  public void onDrawFrame(GL10 u){
   int n=draws.incrementAndGet();
   GLES20.glClearColor(0.1f,0.1f,0.1f,1);GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
   GLES20.glUseProgram(prog);GLES20.glEnableVertexAttribArray(pos);GLES20.glVertexAttribPointer(pos,2,GLES20.GL_FLOAT,false,0,verts);GLES20.glUniform4f(col,(n%3==0?1:0),(n%3==1?1:0),(n%3==2?1:0),1);GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,3);if(GLES20.glGetError()!=0)glErrors.incrementAndGet();
  }
 }
}
