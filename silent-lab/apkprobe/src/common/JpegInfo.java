package com.yoki.silentprobe;

/** Reads only JPEG metadata; no decoder or sample image required. */
final class JpegInfo {
    static int[] dimensions(byte[] data){
        if(data.length<4||(data[0]&255)!=255||(data[1]&255)!=216||(data[data.length-2]&255)!=255||(data[data.length-1]&255)!=217)throw new IllegalArgumentException("not a complete JPEG");
        int i=2;
        while(i+3<data.length){
            if((data[i++]&255)!=255)throw new IllegalArgumentException("invalid JPEG marker");
            while(i<data.length&&(data[i]&255)==255)i++;
            if(i>=data.length)break;int marker=data[i++]&255;
            if(marker==0xda||marker==0xd9)break;
            if(marker==0x01||(marker>=0xd0&&marker<=0xd7))continue;
            if(i+2>data.length)break;int n=((data[i]&255)<<8)|(data[i+1]&255);
            if(n<2||i+n>data.length)throw new IllegalArgumentException("invalid JPEG segment");
            if(marker>=0xc0&&marker<=0xcf&&marker!=0xc4&&marker!=0xc8&&marker!=0xcc){
                if(n<8)throw new IllegalArgumentException("short SOF");
                int h=((data[i+3]&255)<<8)|(data[i+4]&255),w=((data[i+5]&255)<<8)|(data[i+6]&255);
                if(w<1||h<1)throw new IllegalArgumentException("invalid JPEG dimensions");return new int[]{w,h};
            }
            i+=n;
        }
        throw new IllegalArgumentException("JPEG SOF missing");
    }
}
