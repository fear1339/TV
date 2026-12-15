package com.noir.tvsetup;

public final class SafetyPolicyTest {
    public static void main(String[] args) {
        String[] allowed={
            "getprop ro.product.model","getprop ro.product.manufacturer",
            "getprop ro.build.version.release","getprop ro.build.fingerprint",
            "getprop ro.build.characteristics","getprop ro.build.version.sdk","pm has-feature android.software.leanback",
            "pm list packages -u","pm list packages -s -u","am get-current-user",
            "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME",
            "df -k /data","settings get global window_animation_scale",
            "settings get global transition_animation_scale","settings get global animator_duration_scale"
        };
        String[] denied={
            null,"","reboot","reboot bootloader","su","remount","root","adb root",
            "pm install -r /data/local/tmp/test.apk","pm disable-user com.google.android.apps.tv.launcherx",
            "pm uninstall --user 0 com.android.tv.settings","pm clear com.android.tv.settings",
            "cmd package set-home-activity example/.Home","settings put global window_animation_scale 0.5",
            "settings delete global window_animation_scale","am start -a android.settings.HOME_SETTINGS",
            "rm -rf /data","dd if=/dev/zero of=/dev/block/test","sync:",
            "getprop ro.product.model; reboot","getprop ro.product.model\nreboot",
            "getprop ro.product.model ","getprop ro.product.model\0","settings get secure android_id"
        };
        for(String command:allowed) SafetyPolicy.requireReadOnly(command);
        for(String command:denied){
            boolean rejected=false;
            try{SafetyPolicy.requireReadOnly(command);}catch(SecurityException expected){rejected=true;}
            if(!rejected) throw new AssertionError("Unexpectedly allowed: "+command);
        }
        if(!SafetyPolicy.safePackage("com.noir.tv")||SafetyPolicy.safePackage("com.noir.tvsetup")||SafetyPolicy.safePackage("com.android.settings")||SafetyPolicy.safePackage("com.noir.tv; reboot"))throw new AssertionError("Package namespace");
        if(!SafetyPolicy.exactPackage("package:com.noir.tv\npackage:com.noir.tv2","com.noir.tv")||SafetyPolicy.exactPackage("package:com.noir.tv2","com.noir.tv"))throw new AssertionError("Package equality");
        for(long n:new long[]{-1,0,SafetyPolicy.MAX_APK+1}){
            boolean rejected=false;try{SafetyPolicy.installService(n,true);}catch(SecurityException expected){rejected=true;}
            if(!rejected)throw new AssertionError("Invalid size");
        }
        boolean rejected=false;try{SafetyPolicy.installService(1024,false);}catch(SecurityException expected){rejected=true;}
        if(!rejected)throw new AssertionError("Unauthorised install");
        if(!SafetyPolicy.installService(1024,true).equals("exec:cmd package install -R --user 0 -S 1024"))throw new AssertionError("Unexpected install command");
        System.out.println("PASS: "+allowed.length+" allowed and "+denied.length+" rejected shell commands; fresh-install policy and package identity checks");
    }
}
