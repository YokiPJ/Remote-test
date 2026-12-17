package com.yoki.silentprobe;
import android.content.Context;
import android.media.MediaFormat;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Process;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
public class AvcStream {
 final Context ctx; volatile boolean running=true; LocalServerSocket server; volatile Client client; volatile byte[] csd=new byte[0];
 final AtomicInteger sent=new AtomicInteger(),drops=new AtomicInteger();
 AvcStream(Context c){ctx=c;}
 static byte[] bytes(ByteBuffer b){if(b==null)return new byte[0];b=b.duplicate();byte[] a=new byte[b.remaining()];b.get(a);return a;}
 static byte[] concat(byte[] a,byte[] b){byte[] out=new byte[a.length+b.length];System.arraycopy(a,0,out,0,a.length);System.arraycopy(b,0,out,a.length,b.length);return out;}
 static boolean annex(byte[] a){return a.length>=4&&a[0]==0&&a[1]==0&&(a[2]==1||(a[2]==0&&a[3]==1));}
 static byte[] normalize(byte[] a){if(annex(a)||a.length==0)return a;ByteBuffer b=ByteBuffer.wrap(a);ByteArrayOutputStream out=new ByteArrayOutputStream();try{while(b.remaining()>=4){int n=b.getInt();if(n<=0||n>b.remaining())throw new IOException();byte[] x=new byte[n];b.get(x);out.write(new byte[]{0,0,0,1});out.write(x);}if(b.remaining()!=0)throw new IOException();return out.toByteArray();}catch(Exception e){return concat(new byte[]{0,0,0,1},a);}}
 void config(MediaFormat f){csd=concat(normalize(bytes(f.getByteBuffer("csd-0"))),normalize(bytes(f.getByteBuffer("csd-1"))));}
 static class Packet{byte[] data;long pts;boolean key;Packet(byte[] d,long p,boolean k){data=d;pts=p;key=k;}}
 static class Client{final LocalSocket s;final ArrayBlockingQueue<Packet> q=new ArrayBlockingQueue<>(90);boolean waiting=true;Client(LocalSocket s){this.s=s;}}
 synchronized void publish(ByteBuffer b,long pts,boolean key){
  Client c=client;if(c==null||!running)return;
  if(c.waiting&&!key)return;
  byte[] data=normalize(bytes(b));if(key){data=concat(csd,data);c.waiting=false;}
  if(!c.q.offer(new Packet(data,pts,key))){drops.incrementAndGet();c.q.clear();c.waiting=true;}
 }
 void start()throws IOException{
  server=new LocalServerSocket("yoki_silent_avc_v10");
  Thread t=new Thread(()->{while(running){try{LocalSocket s=server.accept();int uid=s.getPeerCredentials().getUid();if(uid!=2000&&uid!=Process.myUid()){s.close();continue;}Thread w=new Thread(()->serve(s),"AVC-viewer");w.setDaemon(true);w.start();}catch(IOException e){if(running)android.util.Log.w("YokiAvc","accept",e);}}},"AVC-server");t.setDaemon(true);t.start();
 }
 void serve(LocalSocket s){
  Client own=null;
  try{
   s.setSoTimeout(4000);BufferedReader in=new BufferedReader(new InputStreamReader(s.getInputStream(),StandardCharsets.US_ASCII));String first=in.readLine();if(first==null)return;String line;while((line=in.readLine())!=null&&!line.isEmpty()){}
   DataOutputStream o=new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
   if(first.startsWith("GET /video ")){
    synchronized(this){if(client!=null){o.writeBytes("HTTP/1.1 409 Conflict\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");o.flush();return;}own=new Client(s);client=own;}
    o.writeBytes("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n");o.flush();
    while(running){Packet p=own.q.poll(300,TimeUnit.MILLISECONDS);if(p==null)continue;o.writeInt(p.data.length);o.writeLong(p.pts);o.writeByte(p.key?1:0);o.write(p.data);o.flush();sent.incrementAndGet();}
   }else if(first.startsWith("GET / ")){
    ByteArrayOutputStream b=new ByteArrayOutputStream();try(InputStream a=ctx.getAssets().open("avc-viewer.html")){byte[] buf=new byte[4096];int n;while((n=a.read(buf))!=-1)b.write(buf,0,n);}byte[] body=b.toByteArray();
    o.writeBytes("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n");o.write(body);o.flush();
   }else{o.writeBytes("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");o.flush();}
  }catch(Exception ignored){}finally{synchronized(this){if(own!=null&&client==own)client=null;}try{s.close();}catch(Exception ignored){}}
 }
 void close(){running=false;try{if(client!=null)client.s.close();}catch(Exception ignored){}try{if(server!=null)server.close();}catch(Exception ignored){}}
}
