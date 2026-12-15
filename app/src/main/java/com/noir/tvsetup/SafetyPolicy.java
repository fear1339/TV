package com.noir.tvsetup;

import java.util.Set;

/** Fail closed: no remote mutation until the television APK and firmware are validated. */
final class SafetyPolicy {
    private static final Set<String> READ_ONLY = new java.util.HashSet<>(java.util.Arrays.asList(
        "getprop ro.product.model",
        "getprop ro.product.manufacturer",
        "getprop ro.build.version.release",
        "getprop ro.build.fingerprint",
        "getprop ro.build.characteristics",
        "pm has-feature android.software.leanback",
        "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME",
        "df -k /data",
        "settings get global window_animation_scale",
        "settings get global transition_animation_scale",
        "settings get global animator_duration_scale"
    ));
    static void requireReadOnly(String command) {
        if (command == null || !READ_ONLY.contains(command))
            throw new SecurityException("Команда заблокирована: режим только для чтения");
    }
    private SafetyPolicy() {}
}
