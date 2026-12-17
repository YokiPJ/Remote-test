package com.yoki.silentprobe;

import android.os.Bundle;
import android.util.Log;

final class ProbeResults {
    interface Action {void run()throws Exception;}
    static void error(Bundle result,String key,Throwable e){
        result.putString(key,e.getClass().getSimpleName()+": "+String.valueOf(e.getMessage()));
        Log.w("YokiLab",key,e);
        if(e instanceof InterruptedException)Thread.currentThread().interrupt();
    }
    static void cleanup(Bundle r,String label,Action action){
        try{action.run();}catch(Exception e){error(r,"cleanup_"+label,e);}
    }
    static boolean cleanupOk(Bundle r){for(String key:r.keySet())if(key.startsWith("cleanup_"))return false;return true;}
    static boolean ok(Bundle r){
        for(String key:r.keySet())if(key.equals("error")||key.endsWith("_error")||key.startsWith("cleanup_"))return false;
        return true;
    }
}
