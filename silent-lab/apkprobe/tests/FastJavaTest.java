package com.yoki.silentprobe;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class FastJavaTest {
    private static int checks;
    static void check(boolean b,String message){checks++;if(!b)throw new AssertionError(message);}
    interface Action{void run()throws Exception;}
    static void rejects(Action a)throws Exception{checks++;try{a.run();}catch(IllegalArgumentException|LocalHttp.BadRequest expected){return;}throw new AssertionError("expected rejection");}
    static String http(String s)throws Exception{return LocalHttp.request(new ByteArrayInputStream(s.getBytes(StandardCharsets.US_ASCII)));}
    public static void main(String[] args)throws Exception{
        byte[] raw={0x65,0x12},annex={0,0,0,1,0x65,0x12},avcc={0,0,0,2,0x65,0x12};
        check(Arrays.equals(H264.normalize(raw),annex),"raw NAL");
        check(Arrays.equals(H264.normalize(annex),annex),"Annex B");
        check(Arrays.equals(H264.normalize(avcc),annex),"AVCC");
        check(Arrays.equals(H264.normalize(new byte[]{0,0,1,0x67,0x64}),new byte[]{0,0,1,0x67,0x64}),"3-byte prefix");
        check(H264.normalize(new byte[0]).length==0,"empty CSD");
        rejects(()->H264.normalize(new byte[]{0,0,0,8,0x65}));
        rejects(()->H264.normalize(new byte[]{0,0,0,0}));
        rejects(()->H264.normalize(new byte[]{0,0,0,1,0}));
        ByteArrayOutputStream out=new ByteArrayOutputStream();new FramePacket(annex,123,true).write(new DataOutputStream(out));
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(out.toByteArray()));
        check(in.readInt()==annex.length&&in.readLong()==123&&in.readByte()==1,"packet header");
        byte[] got=new byte[annex.length];in.readFully(got);check(Arrays.equals(annex,got),"packet payload");
        rejects(()->new FramePacket(new byte[0],0,false));
        LatestFrameQueue q=new LatestFrameQueue(2);
        FramePacket k=new FramePacket(annex,1,true),d=new FramePacket(annex,2,false);
        q.offer(d);check(q.poll(1)==null&&q.dropped.get()==1,"first delta skipped");
        q.offer(k);q.offer(d);q.offer(d);check(q.poll(1)==null&&q.dropped.get()==4,"overflow clears GOP");
        q.offer(k);check(q.poll(1)==k,"resync at key");
        check(http("GET / HTTP/1.1\r\nHost: 127.0.0.1:18784\r\n\r\n").equals("/"),"root");
        check(http("GET /?offset=-1.5 HTTP/1.1\r\nHost: localhost\r\n\r\n").equals("/"),"offset");
        check(http("GET /video HTTP/1.1\r\nHost: [::1]:1234\r\n\r\n").equals("/video"),"video");
        rejects(()->http("GET /../../x HTTP/1.1\r\nHost: localhost\r\n\r\n"));
        rejects(()->http("GET / HTTP/1.1\r\nHost: external.test\r\n\r\n"));
        rejects(()->http("GET / HTTP/1.1\r\nHost: localhost\r\nHost: localhost\r\n\r\n"));
        rejects(()->http("POST / HTTP/1.1\r\nHost: localhost\r\n\r\n"));
        rejects(()->http("GET / HTTP/1.1\r\nHost: localhost\r\nContent-Length: 1\r\n\r\n"));
        rejects(()->http("GET / HTTP/1.1\r\nHost: localhost\r\nX: "+new String(new char[8192]).replace('\0','x')+"\r\n\r\n"));
        byte[] jpeg={(byte)255,(byte)216,(byte)255,(byte)192,0,8,8,1,104,2,(byte)128,0,(byte)255,(byte)217};
        check(Arrays.equals(JpegInfo.dimensions(jpeg),new int[]{640,360}),"JPEG dimensions");
        rejects(()->JpegInfo.dimensions(new byte[]{1,2,3}));
        System.out.println("JAVA_FAST_OK checks="+checks);
    }
}
