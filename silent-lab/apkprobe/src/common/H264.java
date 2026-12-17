package com.yoki.silentprobe;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Converts codec access units to Annex B. Malformed length prefixes are rejected. */
final class H264 {
    static final int MAX_PACKET = 4_000_000;
    private static final byte[] START = {0, 0, 0, 1};
    static byte[] bytes(ByteBuffer buffer) {
        if (buffer == null) return new byte[0];
        ByteBuffer copy = buffer.duplicate();
        byte[] data = new byte[copy.remaining()]; copy.get(data); return data;
    }
    static byte[] concat(byte[] a, byte[] b) {
        if ((long)a.length + b.length > MAX_PACKET) throw new IllegalArgumentException("access unit too large");
        byte[] result = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, result, a.length, b.length); return result;
    }
    private static boolean nal(byte b) { int type = b & 31; return (b & 128)==0 && type>=1 && type<=23; }
    static byte[] normalize(byte[] a) {
        if (a.length == 0) return a;
        if (a.length > MAX_PACKET) throw new IllegalArgumentException("access unit too large");
        if (a.length >= 4 && a[0]==0 && a[1]==0 &&
            ((a[2]==1 && nal(a[3])) || (a.length>=5 && a[2]==0 && a[3]==1 && nal(a[4])))) return a;
        if (nal(a[0])) return concat(START, a);
        ByteBuffer in = ByteBuffer.wrap(a);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (in.remaining() > 0) {
            if (in.remaining() < 4) throw new IllegalArgumentException("truncated NAL length");
            int n = in.getInt();
            if (n <= 0 || n > in.remaining() || !nal(in.get(in.position()))) throw new IllegalArgumentException("invalid NAL length/header");
            byte[] unit = new byte[n]; in.get(unit);
            out.write(START, 0, 4); out.write(unit, 0, n);
            if (out.size() > MAX_PACKET) throw new IllegalArgumentException("access unit too large");
        }
        return out.toByteArray();
    }
}
