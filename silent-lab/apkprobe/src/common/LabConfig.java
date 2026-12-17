package com.yoki.silentprobe;

import android.content.Context;
import android.os.Bundle;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class LabConfig {
    final int width,height,fps,seconds,seed,density,bitrate,keyframeSeconds,jpegQuality,jpegIntervalMs;
    final String scenario;
    final boolean stream,live,injectFailure;
    LabConfig(Context ctx,Bundle args)throws Exception {
        JSONObject j;
        try(InputStream in=ctx.getAssets().open("lab-config.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
            j=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
        }
        String size=args.getString("size","720");
        if(!"720".equals(size)&&!"540".equals(size)&&!"360".equals(size))throw new IllegalArgumentException("size must be 360, 540 or 720");
        width=j.getInt("360".equals(size)?"smallWidth":"540".equals(size)?"mediumWidth":"width");height=j.getInt("360".equals(size)?"smallHeight":"540".equals(size)?"mediumHeight":"height");
        fps=Integer.parseInt(args.getString("fps",String.valueOf(j.getInt("targetFps"))));
        if(fps!=30&&fps!=60)throw new IllegalArgumentException("fps must be 30 or 60");
        stream="1".equals(args.getString("stream"));live=stream||"1".equals(args.getString("live"));
        seconds=Integer.parseInt(args.getString("seconds",String.valueOf(live?j.getInt("defaultDurationSeconds"):6)));
        if(seconds<1||seconds>j.getInt("maxDurationSeconds"))throw new IllegalArgumentException("duration must be 1..90");
        seed=Integer.parseInt(args.getString("seed",String.valueOf(j.getInt("seed"))));
        scenario=args.getString("scenario","normal");
        if(!scenario.matches("normal|locked|background|no-audio"))throw new IllegalArgumentException("unknown scenario");
        density=j.getInt("densityDpi");bitrate=j.getInt("bitrate");keyframeSeconds=j.getInt("keyframeSeconds");
        jpegQuality=j.getInt("jpegQuality");jpegIntervalMs=j.getInt("jpegIntervalMs");
        injectFailure="1".equals(args.getString("inject_failure"));
    }
}
