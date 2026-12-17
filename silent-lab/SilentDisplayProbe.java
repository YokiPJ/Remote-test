import android.content.Context;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.ImageReader;
import android.media.Image;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import java.util.concurrent.atomic.AtomicInteger;
public class SilentDisplayProbe {
 public static void main(String[] args) throws Exception {
  Looper.prepareMainLooper();
  Class<?> at = Class.forName("android.app.ActivityThread");
  Object thread = at.getMethod("systemMain").invoke(null);
  Context sys = (Context) at.getMethod("getSystemContext").invoke(thread);
  Context ctx = sys.createPackageContext("com.android.shell",0);
  DisplayManager dm = (DisplayManager)ctx.getSystemService(Context.DISPLAY_SERVICE);
  HandlerThread ht = new HandlerThread("SilentProbe"); ht.start();
  ImageReader reader = ImageReader.newInstance(480,270,PixelFormat.RGBA_8888,2);
  AtomicInteger frames = new AtomicInteger();
  reader.setOnImageAvailableListener(r -> { try(Image i = r.acquireLatestImage()) { if(i!=null) frames.incrementAndGet(); } catch(Exception e) {} },new Handler(ht.getLooper()));
  VirtualDisplay vd=null;
  try {
   vd=dm.createVirtualDisplay("YOKI-Silent-Probe",480,270,160,reader.getSurface(),DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY);
   if(vd==null) throw new IllegalStateException("createVirtualDisplay returned null");
   System.out.println("DISPLAY_ID="+vd.getDisplay().getDisplayId());
   android.app.Presentation p = new android.app.Presentation(ctx, vd.getDisplay()); android.widget.TextView v = new android.widget.TextView(p.getContext()); v.setText("YOKI TEST"); v.setTextSize(26); p.setContentView(v); try { p.show(); Handler h = new Handler(Looper.getMainLooper()); for(int i=0;i<4;i++){ final int n=i; h.postDelayed(() -> {v.setText("YOKI TEST "+n); System.out.println("STATE="+p.getDisplay().getState()+" FRAMES="+frames.get());}, 700L*i); } final VirtualDisplay display=vd; h.postDelayed(() -> {p.dismiss(); display.release(); reader.close(); ht.quitSafely(); System.out.println("RELEASED"); System.exit(0);}, 3500); Looper.loop(); } finally {p.dismiss();}
  } finally { if(vd!=null)vd.release(); reader.close(); ht.quitSafely(); }
  System.out.println("RELEASED");
  System.exit(0);
 }
}
