package com.example.sitebrowser;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

/**
 * রানটাইম পারমিশন চাহিদা (ফিচার ৪)।
 * বিদ্যমান কোনো পারমিশন হ্যান্ডলিং কোড নেই, তাই নতুন কেন্দ্রীভূত হেল্পার।
 */
public final class PermissionHelper {

    public interface Result {
        void onResult(boolean granted);
    }

    private static final int REQUEST_CODE = 4101;
    private static Result pending;

    private PermissionHelper() {
    }

    public static boolean isGranted(Context c, String permission) {
        return ContextCompat.checkSelfPermission(c, permission) == PackageManager.PERMISSION_GRANTED;
    }

    /** প্রয়োজনীয় পারমিশনগুলো চায়; সব আগে থেকেই থাকলে সাথে সাথে true। */
    public static void request(Activity activity, String[] permissions, Result callback) {
        if (permissions == null || permissions.length == 0) {
            callback.onResult(true);
            return;
        }
        java.util.List<String> needed = new java.util.ArrayList<>();
        for (String p : permissions) {
            if (!isGranted(activity, p)) {
                needed.add(p);
            }
        }
        if (needed.isEmpty()) {
            callback.onResult(true);
            return;
        }
        pending = callback;
        ActivityCompat.requestPermissions(activity, needed.toArray(new String[0]), REQUEST_CODE);
    }

    /** MainActivity.onRequestPermissionsResult থেকে ফরওয়ার্ড করা হয়। */
    public static void handleResult(int requestCode, int[] grantResults) {
        if (requestCode != REQUEST_CODE || pending == null) {
            return;
        }
        boolean granted = grantResults != null && grantResults.length > 0;
        for (int r : grantResults) {
            if (r != PackageManager.PERMISSION_GRANTED) {
                granted = false;
            }
        }
        Result cb = pending;
        pending = null;
        cb.onResult(granted);
    }
}