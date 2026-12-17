package com.yoki.silentprobe;

import android.net.LocalSocket;
import android.os.SystemClock;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class MjpegStream implements AutoCloseable {
    final AtomicInteger frames=new AtomicInteger(),sent=new AtomicInteger(),clients=new AtomicInteger();
    final AtomicLong drops=new AtomicLong(),sentBytes=new AtomicLong();
    private volatile boolean running=true;
    private volatile Frame latest;
    private volatile LocalSocket active;
    private volatile long progress;
    private Thread watchdog;
    private final LocalHttpServer server=new LocalHttpServer("yoki_silent_game_preview_v8",this::serve);
    private static final class Frame { final int seq;final byte[] jpeg;Frame(int seq,byte[] jpeg){this.seq=seq;this.jpeg=jpeg;} }
    void start()throws java.io.IOException {
        server.start();watchdog=new Thread(()->{while(running){try{Thread.sleep(500);}catch(InterruptedException e){Thread.currentThread().interrupt();break;}LocalSocket s=active;if(s!=null&&SystemClock.elapsedRealtime()-progress>5000)LocalHttpServer.closeSocket(s);}},"YokiMjpegWatch");watchdog.setDaemon(true);watchdog.start();
    }
    boolean hasClient(){return clients.get()>0;}
    void publish(byte[] jpeg){try{int[] size=JpegInfo.dimensions(jpeg);if(size[0]!=640||size[1]!=360)throw new IllegalArgumentException("wrong JPEG size");}catch(IllegalArgumentException e){drops.incrementAndGet();android.util.Log.w("YokiMjpeg","invalid JPEG",e);return;}latest=new Frame(frames.incrementAndGet(),jpeg);}
    private void serve(String path,LocalSocket s)throws Exception{
        OutputStream out=s.getOutputStream();
        if("/".equals(path)){
            byte[] body=("<!doctype html><meta name='viewport' content='width=device-width,initial-scale=1'><title>YOKI MJPEG</title><h2>Private MJPEG preview</h2><img style='width:100%;max-width:960px' src='/stream' onerror=\"document.getElementById('status').textContent='Disconnected / ended'\"><p id='status'>Live session</p><button onclick='location.reload()'>Reconnect</button>").getBytes(StandardCharsets.UTF_8);
            LocalHttp.response(out,"200 OK","text/html; charset=utf-8",body);return;
        }
        if(!"/stream".equals(path)){LocalHttp.response(out,"404 Not Found","text/plain",new byte[0]);return;}
        synchronized(this){if(active!=null){LocalHttp.response(out,"409 Conflict","text/plain",new byte[0]);return;}active=s;latest=null;progress=SystemClock.elapsedRealtime();clients.incrementAndGet();}
        try{
            LocalHttp.ascii(out,"HTTP/1.1 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=frame\r\nCache-Control: no-store\r\nCross-Origin-Resource-Policy: same-origin\r\nConnection: close\r\n\r\n");out.flush();
            int prev=frames.get();
            while(running){Frame f=latest;if(f!=null&&f.seq>prev){drops.addAndGet(Math.max(0,f.seq-prev-1));LocalHttp.ascii(out,"--frame\r\nContent-Type: image/jpeg\r\nContent-Length: "+f.jpeg.length+"\r\n\r\n");out.write(f.jpeg);LocalHttp.ascii(out,"\r\n");out.flush();prev=f.seq;sent.incrementAndGet();sentBytes.addAndGet(f.jpeg.length);progress=SystemClock.elapsedRealtime();}Thread.sleep(15);}
        }finally{synchronized(this){active=null;clients.decrementAndGet();latest=null;}}
    }
    @Override public void close(){running=false;if(watchdog!=null)watchdog.interrupt();server.close();if(watchdog!=null)try{watchdog.join(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
}
