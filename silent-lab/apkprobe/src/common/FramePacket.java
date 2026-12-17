package com.yoki.silentprobe;

import java.io.DataOutputStream;
import java.io.IOException;

final class FramePacket {
    final byte[] data; final long pts; final boolean key;
    FramePacket(byte[] data,long pts,boolean key) {
        if(data.length==0||data.length>H264.MAX_PACKET||pts<0)throw new IllegalArgumentException("invalid frame");
        this.data=data;this.pts=pts;this.key=key;
    }
    void write(DataOutputStream out)throws IOException {
        out.writeInt(data.length);out.writeLong(pts);out.writeByte(key?1:0);out.write(data);
    }
}
