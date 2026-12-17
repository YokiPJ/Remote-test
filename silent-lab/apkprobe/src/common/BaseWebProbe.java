package com.yoki.silentprobe;

import android.app.Instrumentation;
import android.app.Presentation;
import android.content.Context;
import android.os.Bundle;
import android.net.Uri;
import android.webkit.WebView;
import android.webkit.WebChromeClient;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.ConsoleMessage;
import android.util.Log;
import android.view.Surface;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

abstract class BaseWebProbe extends Instrumentation {
    private static final Set<String> ASSETS=new HashSet<>(Arrays.asList("/index.html","/game.js","/lab-simulation.js","/node_modules/three/build/three.module.js","/node_modules/three/build/three.core.js"));
    Bundle args;
    LabConfig config;
    PrivateDisplay display;
    Presentation presentation;
    WebView web;
    final AtomicInteger errors=new AtomicInteger();
    @Override public void onCreate(Bundle b){super.onCreate(b);args=b==null?new Bundle():b;start();}
    String js(String expression)throws Exception{
        CountDownLatch latch=new CountDownLatch(1);AtomicReference<String> value=new AtomicReference<>();
        runOnMainSync(()->web.evaluateJavascript(expression,v->{value.set(v);latch.countDown();}));
        if(!latch.await(2,TimeUnit.SECONDS))throw new IOException("WebView JS timeout");
        return value.get();
    }
    private static boolean allowed(Uri u){
        return "https".equals(u.getScheme())&&"yoki.test".equals(u.getHost())&&u.getPort()==-1&&u.getUserInfo()==null&&ASSETS.contains(u.getEncodedPath());
    }
    private static WebResourceResponse blocked(int code,String reason){
        return new WebResourceResponse("text/plain","UTF-8",code,reason,java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
    }
    void openGame(Context ctx,Surface surface,String name,Bundle r)throws Exception{
        display=new PrivateDisplay(ctx,name,config.width,config.height,config.density,surface);
        r.putInt("display_id",display.id());r.putString("resolution",config.width+"x"+config.height);
        runOnMainSync(()->{
            presentation=new Presentation(ctx,display.display());
            web=new WebView(presentation.getContext());
            web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);
            web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);
            web.getSettings().setBlockNetworkLoads(true);web.getSettings().setMediaPlaybackRequiresUserGesture(true);
            web.setWebChromeClient(new WebChromeClient(){
                @Override public boolean onConsoleMessage(ConsoleMessage message){
                    if(message.messageLevel()==ConsoleMessage.MessageLevel.ERROR){errors.incrementAndGet();Log.w("YokiGame","WebView console error at line "+message.lineNumber());}
                    return true;
                }
            });
            web.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){return !allowed(req.getUrl());}
                @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                    Uri u=req.getUrl();if(!"GET".equals(req.getMethod())||!allowed(u))return blocked(403,"Forbidden");
                    String path=u.getEncodedPath();
                    try{return new WebResourceResponse(path.endsWith(".js")?"application/javascript":"text/html","UTF-8",ctx.getAssets().open("game"+path));}
                    catch(IOException e){errors.incrementAndGet();Log.w("YokiGame","required local asset missing",e);return blocked(404,"Not Found");}
                }
            });
            presentation.setContentView(web);presentation.show();
            web.loadUrl("https://yoki.test/index.html?seed="+config.seed+"&scenario="+config.scenario);
        });
        boolean ready=false;
        for(int i=0;i<20;i++){Thread.sleep(350);if("true".equals(js("!!window.strikezone"))){ready=true;break;}}
        r.putBoolean("game_ready",ready);
        if(!ready)throw new IOException("game did not initialize");
        if(config.injectFailure)throw new IOException("injected lifecycle failure");
    }
    void closeGame(Bundle r){
        ProbeResults.cleanup(r,"presentation",()->runOnMainSync(()->{
            try{if(presentation!=null)presentation.dismiss();}
            finally{if(web!=null){web.stopLoading();web.destroy();}}
        }));
        if(display!=null){
            ProbeResults.cleanup(r,"display",()->display.close());
            r.putBoolean("display_released",display.released());
            if(!r.getBoolean("display_released"))r.putString("cleanup_display","display still registered");
        }
        r.putInt("console_errors",errors.get());
        if(errors.get()>0)r.putString("console_error","WebView reported errors");
    }
}
