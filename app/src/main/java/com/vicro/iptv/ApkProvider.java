package com.vicro.iptv;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

/** Sirve solo el APK descargado en cacheDir/updates al instalador de Android. */
public class ApkProvider extends ContentProvider {
    @Override public boolean onCreate(){ return true; }
    private File apkFile(){
        return new File(new File(getContext().getCacheDir(),"updates"),"vicro-iptv.apk");
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        File f=apkFile();
        if(!f.exists()) throw new FileNotFoundException("sin apk");
        return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri uri){ return "application/vnd.android.package-archive"; }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){ return null; }
    @Override public Uri insert(Uri u,ContentValues v){ return null; }
    @Override public int delete(Uri u,String s,String[] a){ return 0; }
    @Override public int update(Uri u,ContentValues v,String s,String[] a){ return 0; }
}
