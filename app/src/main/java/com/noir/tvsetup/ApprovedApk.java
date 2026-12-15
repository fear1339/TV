package com.noir.tvsetup;

import android.content.Context;
import android.content.pm.*;
import android.os.Build;
import org.json.*;
import java.io.*;
import java.security.*;
import java.util.*;

final class ApprovedApk {
    final File file;
    final String packageName, fingerprint, digest;
    final int minSdk;
    private ApprovedApk(File f,String p,String fp,String h,int sdk){file=f;packageName=p;fingerprint=fp;digest=h;minSdk=sdk;}
    static String hex(byte[] data){
        StringBuilder b=new StringBuilder();for(byte x:data)b.append(String.format(Locale.US,"%02x",x&255));return b.toString();
    }
    static String digest(File file)throws Exception{
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream s=new FileInputStream(file)){byte[] b=new byte[65536];int n;while((n=s.read(b))!=-1)d.update(b,0,n);}
        return hex(d.digest());
    }
    static JSONArray profiles(Context c)throws Exception{
        try(InputStream in=c.getAssets().open("approved-tv.json");ByteArrayOutputStream b=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){b.write(buf,0,n);if(b.size()>1000000)throw new IOException("Список совместимости повреждён");}
            return new JSONObject(b.toString("UTF-8")).getJSONArray("approved");
        }
    }
    static ApprovedApk verify(Context c,File f,String fingerprint,int sdk)throws Exception{
        if(fingerprint==null||fingerprint.isEmpty()||sdk<26)throw new IOException("Сначала подключитесь и проверьте телевизор");
        if(f.length()<=0||f.length()>SafetyPolicy.MAX_APK)throw new IOException("Неверный размер APK");
        String hash=digest(f);JSONArray entries=profiles(c);
        JSONObject match=null;
        for(int i=0;i<entries.length();i++){
            JSONObject e=entries.getJSONObject(i);
            if(hash.equalsIgnoreCase(e.optString("apkSha256"))&&fingerprint.equals(e.optString("firmwareFingerprint"))){match=e;break;}
        }
        if(match==null)throw new SecurityException("Для этого APK и точной прошивки нет подтверждённого профиля совместимости. Установка остановлена.");
        int flags=PackageManager.GET_ACTIVITIES|PackageManager.GET_PERMISSIONS|PackageManager.GET_RECEIVERS;
        if(Build.VERSION.SDK_INT>=28)flags|=PackageManager.GET_SIGNING_CERTIFICATES;else flags|=PackageManager.GET_SIGNATURES;
        PackageInfo info=c.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(),flags);
        if(info==null||info.applicationInfo==null||!SafetyPolicy.safePackage(info.packageName)||!info.packageName.equals(match.getString("packageName")))throw new SecurityException("Имя пакета не совпадает с проверенным профилем");
        if(info.sharedUserId!=null||info.applicationInfo.minSdkVersion>sdk||(info.applicationInfo.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP|ApplicationInfo.FLAG_TEST_ONLY))!=0)throw new SecurityException("Неподдерживаемый тип APK или Android");
        android.content.pm.Signature[] signers;
        if(Build.VERSION.SDK_INT>=28){if(info.signingInfo==null)throw new SecurityException("Нет подписи");signers=info.signingInfo.getApkContentsSigners();}
        else signers=info.signatures;
        if(signers==null||signers.length!=1||!hex(MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())).equalsIgnoreCase(match.getString("certificateSha256")))throw new SecurityException("Подпись APK не совпадает");
        long code=Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
        if(code!=match.getLong("versionCode"))throw new SecurityException("Версия APK не совпадает");
        Set<String> allowed=new HashSet<>(Arrays.asList("android.permission.INTERNET","android.permission.ACCESS_NETWORK_STATE","android.permission.ACCESS_WIFI_STATE","android.permission.VIBRATE","android.permission.WAKE_LOCK","android.permission.SET_WALLPAPER","android.permission.QUERY_ALL_PACKAGES","com.android.launcher.permission.INSTALL_SHORTCUT"));
        if(info.requestedPermissions!=null)for(String p:info.requestedPermissions)if(!allowed.contains(p))throw new SecurityException("Непроверенное разрешение: "+p);
        if(info.receivers!=null)for(ActivityInfo r:info.receivers)if(r.exported)throw new SecurityException("Экспортируемый broadcast receiver не разрешён в первой установке");
        return new ApprovedApk(f,info.packageName,fingerprint,hash,info.applicationInfo.minSdkVersion);
    }
    void verifyUnchanged()throws Exception{
        if(!digest.equals(digest(file)))throw new SecurityException("Файл APK изменился");
    }
}
