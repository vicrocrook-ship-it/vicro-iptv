package com.vicro.iptv;
import android.os.*;
public class Ui {
    private static final Handler H=new Handler(Looper.getMainLooper());
    public static void post(Runnable r){ H.post(r); }
}
