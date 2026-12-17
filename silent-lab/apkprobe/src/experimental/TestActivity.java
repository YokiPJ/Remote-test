package com.yoki.silentprobe;
import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicInteger;
public class TestActivity extends Activity {
 static final AtomicInteger created=new AtomicInteger(),resumed=new AtomicInteger();
 static volatile int displayId=-1;
 static volatile TestActivity current;
 static void reset(){created.set(0);resumed.set(0);displayId=-1;}
 public void onCreate(Bundle b){super.onCreate(b);current=this;created.incrementAndGet();displayId=getWindowManager().getDefaultDisplay().getDisplayId();TextView t=new TextView(this);t.setText("YOKI own activity test");setContentView(t);}
 protected void onResume(){super.onResume();resumed.incrementAndGet();}
 protected void onDestroy(){current=null;super.onDestroy();}
}
