package com.yoki.silentprobe;

import android.content.Context;
import android.media.MediaFormat;
import android.net.LocalSocket;
import android.os.SystemClock;
import android.util.Log;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicLong;

public final class AvcStream implements AutoCloseable {
    private final Context ctx;
    private final LocalHttpServer server;
    private volatile boolean running=true;
    private volatile Client client;
    private volatile byte[] csd=new byte[0];
    final AtomicLong sent=new AtomicLong(),drops=new AtomicLong(),sentBytes=new AtomicLong();
    private Thread watchdog;
    private static final class Client {
        final LocalSocket socket;
        final LatestFrameQueue queue=new LatestFrameQueue(12);
        volatile long progress=SystemClock.elapsedRealtime();
        Client(LocalSocket socket){this.socket=socket;}
    }
    AvcStream(Context context){ctx=context;server=new LocalHttpServer("yoki_silent_avc_v10",this::serve);}
    void config(MediaFormat f){csd=H264.concat(H264.normalize(H264.bytes(f.getByteBuffer("csd-0"))),H264.normalize(H264.bytes(f.getByteBuffer("csd-1"))));}
    void publish(ByteBuffer b,long pts,boolean key){
        Client c=client;
        if(c==null||!running)return;
        try{
            byte[] data=H264.normalize(H264.bytes(b));
            if(key)data=H264.concat(csd,data);
            c.queue.offer(new FramePacket(data,pts,key));
        }catch(IllegalArgumentException e){drops.incrementAndGet();c.queue.clear();Log.w("YokiAvc","invalid access unit",e);}
    }
    void start()throws IOException{
        server.start();
        watchdog=new Thread(()->{
            while(running){
                try{Thread.sleep(500);}catch(InterruptedException e){Thread.currentThread().interrupt();break;}
                Client c=client;
                if(c!=null&&SystemClock.elapsedRealtime()-c.progress>5000)LocalHttpServer.closeSocket(c.socket);
            }
        },"YokiAvcWatch");watchdog.setDaemon(true);watchdog.start();
    }
    private byte[] asset(String name)throws IOException{
        try(InputStream in=ctx.getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);return out.toByteArray();
        }
    }
    private void serve(String path,LocalSocket s)throws Exception{
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
        if("/".equals(path)){LocalHttp.response(out,"200 OK","text/html; charset=utf-8",asset("avc-viewer.html"));return;}
        if("/player.js".equals(path)){LocalHttp.response(out,"200 OK","application/javascript",asset("player.js"));return;}
        if(!"/video".equals(path)){LocalHttp.response(out,"404 Not Found","text/plain",new byte[0]);return;}
        Client own=new Client(s);
        synchronized(this){if(client!=null){LocalHttp.response(out,"409 Conflict","text/plain",new byte[0]);return;}client=own;}
        try{
            LocalHttp.ascii(out,"HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nCross-Origin-Resource-Policy: same-origin\r\nConnection: close\r\n\r\n");out.flush();
            while(running){FramePacket p=own.queue.poll(300);if(p==null)continue;p.write(out);out.flush();sent.incrementAndGet();sentBytes.addAndGet(p.data.length);own.progress=SystemClock.elapsedRealtime();}
        }finally{
            synchronized(this){if(client==own)client=null;}
            own.queue.clear();drops.addAndGet(own.queue.dropped.get());
        }
    }
    @Override public void close(){running=false;if(watchdog!=null)watchdog.interrupt();server.close();if(watchdog!=null)try{watchdog.join(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
}
