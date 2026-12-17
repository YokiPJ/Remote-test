package com.yoki.silentprobe;

import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Process;
import android.util.Log;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One bounded worker pool for the two private, shell-authorized streaming modes. */
final class LocalHttpServer implements AutoCloseable {
    interface Handler { void serve(String route, LocalSocket socket) throws Exception; }
    private final String name;
    private final Handler handler;
    private final Set<LocalSocket> sockets=ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor workers=new ThreadPoolExecutor(3,3,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<Runnable>(3));
    private volatile boolean running;
    private LocalServerSocket server;
    private Thread acceptor;
    LocalHttpServer(String name, Handler handler) { this.name=name; this.handler=handler; }
    void start() throws IOException {
        server=new LocalServerSocket(name); running=true;
        acceptor=new Thread(()->{
            while (running) {
                LocalSocket s=null;
                try {
                    s=server.accept();
                    int uid=s.getPeerCredentials().getUid();
                    if (!running || (uid!=2000 && uid!=Process.myUid())) { closeSocket(s); continue; }
                    sockets.add(s);
                    final LocalSocket client=s;
                    workers.execute(()->handle(client));
                } catch (RejectedExecutionException e) { sockets.remove(s); closeSocket(s); }
                catch (IOException e) { if(s!=null)sockets.remove(s); closeSocket(s); if(running)Log.w("YokiHttp","accept failed",e); }
            }
        },"YokiLocalHttp");
        acceptor.setDaemon(true); acceptor.start();
    }
    private void handle(LocalSocket s) {
        try {
            s.setSoTimeout(4000);
            String path=LocalHttp.request(new BufferedInputStream(s.getInputStream()));
            handler.serve(path,s);
        } catch (LocalHttp.BadRequest e) {
            try { LocalHttp.response(s.getOutputStream(),"400 Bad Request","text/plain",new byte[0]); } catch(IOException ex){Log.d("YokiHttp","rejected client disconnected");}
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        catch (IOException e) { if(running)Log.d("YokiHttp","client disconnected: "+e.getClass().getSimpleName()); }
        catch (Exception e) { Log.w("YokiHttp","handler failed",e); }
        finally { sockets.remove(s); closeSocket(s); }
    }
    static void closeSocket(LocalSocket s) { if(s!=null)try{s.close();}catch(IOException e){Log.w("YokiHttp","socket close failed",e);} }
    @Override public void close() {
        running=false;
        if(server!=null)try{server.close();}catch(IOException e){Log.w("YokiHttp","server close failed",e);}
        for(LocalSocket s:sockets)closeSocket(s);
        workers.shutdownNow();
        try { if(acceptor!=null)acceptor.join(1000); workers.awaitTermination(1000,TimeUnit.MILLISECONDS); }
        catch(InterruptedException e){Thread.currentThread().interrupt();}
        sockets.clear();
    }
}
