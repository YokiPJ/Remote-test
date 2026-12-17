package com.yoki.silentprobe;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Encoder never waits for a consumer. Overflow invalidates the current GOP. */
final class LatestFrameQueue {
    private final ArrayBlockingQueue<FramePacket> queue;
    private boolean waiting=true;
    final AtomicLong dropped=new AtomicLong();
    LatestFrameQueue(int capacity){queue=new ArrayBlockingQueue<>(capacity);}
    synchronized void offer(FramePacket p){
        if(waiting&&!p.key){dropped.incrementAndGet();return;}
        if(queue.remainingCapacity()==0){dropped.addAndGet(queue.size());queue.clear();waiting=true;}
        if(waiting&&!p.key){dropped.incrementAndGet();return;}
        if(p.key)waiting=false;
        if(!queue.offer(p)){dropped.incrementAndGet();waiting=true;}
    }
    FramePacket poll(long ms)throws InterruptedException{return queue.poll(ms,TimeUnit.MILLISECONDS);}
    synchronized void clear(){dropped.addAndGet(queue.size());queue.clear();waiting=true;}
}
