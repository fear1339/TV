package com.noir.tvsetup;

import java.util.Set;

final class SafetyPolicy {
    private static final Set<String> READ_ONLY = new java.util.HashSet<>(java.util.Arrays.asList(
        "getprop ro.product.model","getprop ro.product.manufacturer","getprop ro.build.version.release",
        "getprop ro.build.version.sdk","getprop ro.build.fingerprint","getprop ro.build.characteristics",
        "pm has-feature android.software.leanback",
        "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME",
        "df -k /data","settings get global window_animation_scale",
        "settings get global transition_animation_scale","settings get global animator_duration_scale",
        "pm list packages -u","pm list packages -s -u","am get-current-user"
    ));
    static final long MAX_APK=128L*1024*1024;
    static void requireReadOnly(String command) {
        if (command == null || !READ_ONLY.contains(command))
            throw new SecurityException("Команда вне списка разрешённых");
    }
    static boolean safePackage(String p){return p!=null&&p.matches("com\\.noir\\.[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*")&&!p.equals("com.noir.tvsetup");}
    static boolean exactPackage(String list,String p){
        if(!safePackage(p))throw new SecurityException("Пакет вне пространства имён NOIR");
        for(String line:list.split("\\r?\\n"))if(line.trim().equals("package:"+p))return true;
        return false;
    }
    static String installService(long size,boolean authorized){
        if(!authorized||size<=0||size>MAX_APK)throw new SecurityException("Установка не разрешена");
        return "exec:cmd package install -R --user 0 -S "+size;
    }
    private SafetyPolicy() {}
}
