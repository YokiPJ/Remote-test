package com.yoki.silentprobe;

import android.graphics.Bitmap;
import android.media.Image;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;

/** Converts only the supplied ImageReader frame, respecting row padding. */
final class FrameCapture {
    static void write(Image image,int width,int height,int outputWidth,int outputHeight,Bitmap.CompressFormat format,int quality,OutputStream out)throws IOException{
        if(image.getWidth()!=width||image.getHeight()!=height)throw new IOException("unexpected frame size");
        Image.Plane plane=image.getPlanes()[0];
        int stride=plane.getRowStride()/plane.getPixelStride();
        if(plane.getPixelStride()!=4||stride<width)throw new IOException("unexpected pixel format");
        Bitmap raw=null,cropped=null,scaled=null;
        try{
            raw=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            ByteBuffer buffer=plane.getBuffer().duplicate();
            ByteBuffer packed=ByteBuffer.allocateDirect(width*height*4);
            for(int y=0;y<height;y++){int off=y*plane.getRowStride();buffer.limit(buffer.capacity());buffer.position(off);buffer.limit(off+width*4);packed.put(buffer);}
            packed.flip();raw.copyPixelsFromBuffer(packed);cropped=raw;
            scaled=Bitmap.createScaledBitmap(cropped,outputWidth,outputHeight,true);
            if(!scaled.compress(format,quality,out))throw new IOException("bitmap compression failed");
        }finally{
            if(scaled!=null&&scaled!=cropped&&scaled!=raw)scaled.recycle();
            if(cropped!=null&&cropped!=raw)cropped.recycle();
            if(raw!=null)raw.recycle();
        }
    }
}
