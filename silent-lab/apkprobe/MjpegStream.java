package com.yoki.silentprobe;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
public class MjpegStream {
 final AtomicInteger frames=new AtomicInteger(),sent=new AtomicInteger(),clients=new AtomicInteger();
 volatile boolean running=true; volatile byte[] latest; LocalServerSocket server; volatile LocalSocket active;
 void start()throws IOException{
  server=new LocalServerSocket("yoki_silent_game_preview_v8");
  Thread t=new Thread(()->{while(running){try{LocalSocket s=server.accept();active=s;serve(s);}catch(IOException e){}finally{active=null;}}},"PrivateGamePreview");t.setDaemon(true);t.start();
 }
 boolean hasClient(){return clients.get()>0;}
 void publish(byte[] jpeg){latest=jpeg;frames.incrementAndGet();}
 void serve(LocalSocket s){
  try{ s.setSoTimeout(4000);BufferedReader in=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII));String first=in.readLine();if(first==null)return;String line;while((line=in.readLine())!=null&&!line.isEmpty()){}
   OutputStream o=s.getOutputStream();
   if(first.startsWith("GET /stream ")){
    clients.incrementAndGet();try{
     o.write("HTTP/1.1 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=frame\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));byte[] prev=null;
     while(running){byte[] b=latest;if(b!=null&&b!=prev){o.write(("--frame\r\nContent-Type: image/jpeg\r\nContent-Length: "+b.length+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));o.write(b);o.write("\r\n".getBytes(StandardCharsets.US_ASCII));o.flush();prev=b;sent.incrementAndGet();}Thread.sleep(15);}
    }finally{clients.decrementAndGet();}
   }else{byte[] b=("<!doctype html><meta name='viewport' content='width=device-width,initial-scale=1'><title>YOKI Silent Lab</title><body style='margin:0;background:#111;color:#eee;font-family:system-ui;text-align:center'><h2>YOKI Silent Lab | Live</h2><img style='width:100%;max-width:960px' src='/stream'><p>Private game preview · 640 × 360 · session limited to 90 seconds</p></body>").getBytes(StandardCharsets.UTF_8);o.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "+b.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));o.write(b);o.flush();}
  }catch(Exception ignored){}finally{try{s.close();}catch(Exception ignored){}}
 }
 void close(){running=false;try{if(active!=null)active.close();}catch(Exception e){}try{if(server!=null)server.close();}catch(Exception e){}}
}
