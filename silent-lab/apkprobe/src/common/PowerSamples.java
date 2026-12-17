package com.yoki.silentprobe;
import android.app.KeyguardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.PowerManager;
import java.io.IOException;

/** Observes device power/keyguard state; never changes it. */
final class PowerSamples {
    private final PowerManager power;
    private final KeyguardManager keyguard;
    private int samples, locked, nonInteractive;
    PowerSamples(Context ctx) {
        power=(PowerManager)ctx.getSystemService(Context.POWER_SERVICE);
        keyguard=(KeyguardManager)ctx.getSystemService(Context.KEYGUARD_SERVICE);
        if(power==null||keyguard==null)throw new IllegalStateException("power telemetry unavailable");
    }
    void sample(Bundle r){
        boolean off=!power.isInteractive();
        samples++;
        if(off)nonInteractive++;
        if(off&&keyguard.isKeyguardLocked())locked++;
        r.putInt("power_samples",samples);
        r.putInt("noninteractive_samples",nonInteractive);
        r.putInt("locked_samples",locked);
    }
    void requireLocked(String scenario)throws IOException{
        if("locked".equals(scenario)&&(samples<2||locked!=samples))throw new IOException("locked scenario not maintained");
    }
}
