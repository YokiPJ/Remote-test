package com.yoki.silentprobe;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.SystemClock;
import android.view.Display;
import android.view.Surface;

/** Only app-owned content; no public, mirror, or secure-display flags. */
final class PrivateDisplay implements AutoCloseable {
    private final DisplayManager manager;
    private final VirtualDisplay virtual;
    private final int id;
    private boolean closed;
    PrivateDisplay(Context context,String name,int width,int height,int density,Surface surface) {
        if(surface==null||!surface.isValid())throw new IllegalArgumentException("invalid display surface");
        manager=(DisplayManager)context.getSystemService(Context.DISPLAY_SERVICE);
        if(manager==null)throw new IllegalStateException("display manager unavailable");
        virtual=manager.createVirtualDisplay(name,width,height,density,surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY|DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION);
        if(virtual==null)throw new IllegalStateException("virtual display creation failed");
        Display d=virtual.getDisplay();
        if(d==null||!d.isValid()){virtual.release();throw new IllegalStateException("invalid virtual display");}
        id=d.getDisplayId();
    }
    Display display(){return virtual.getDisplay();}
    int id(){return id;}
    @Override public void close(){if(!closed){closed=true;virtual.release();}}
    boolean released(){for(int i=0;i<20;i++){if(manager.getDisplay(id)==null)return true;SystemClock.sleep(50);}return manager.getDisplay(id)==null;}
}
