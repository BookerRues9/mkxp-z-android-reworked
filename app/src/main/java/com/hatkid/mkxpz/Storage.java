package com.hatkid.mkxpz;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

/** Shared ("external") storage permission for every Android version. */
public final class Storage
{
    public static final int REQUEST_LEGACY = 501;
    public static final int REQUEST_ALL_FILES = 502;

    private Storage() {}

    public static boolean hasAccess(Context ctx)
    {
        if (Build.VERSION.SDK_INT >= 30)
            return Environment.isExternalStorageManager();
        if (Build.VERSION.SDK_INT >= 23)
            return ctx.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
        return true; // granted at install time on Android 4.4 - 5.1
    }

    public static void request(Activity a)
    {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + a.getPackageName()));
                a.startActivityForResult(i, REQUEST_ALL_FILES);
            } catch (Exception e) {
                a.startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                    REQUEST_ALL_FILES);
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            a.requestPermissions(new String[] {
                Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE
            }, REQUEST_LEGACY);
        }
    }
}
