package com.noir.tvsetup;

public final class SafetyPolicyTest {
    public static void main(String[] args) {
        String[] allowed={
            "getprop ro.product.model","getprop ro.product.manufacturer",
            "getprop ro.build.version.release","getprop ro.build.fingerprint",
            "getprop ro.build.characteristics","pm has-feature android.software.leanback",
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
        System.out.println("PASS: "+allowed.length+" allowed and "+denied.length+" rejected commands");
    }
}
