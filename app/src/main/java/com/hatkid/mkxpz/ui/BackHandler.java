package com.hatkid.mkxpz.ui;

import android.app.Activity;
import android.os.Build;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/**
 * Back navigation for every Android version. Apps targeting Android 16+
 * use predictive back, where Activity.onBackPressed() is no longer called,
 * so the callback is registered through OnBackInvokedDispatcher on API 33+.
 * Activities still forward onBackPressed() to {@link #handle()} for older
 * versions.
 */
public class BackHandler
{
    public interface Callback
    {
        /** @return true if the back event was consumed. */
        boolean onBack();
    }

    private final Activity activity;
    private final Callback callback;
    private Object registered;

    public BackHandler(Activity activity, Callback callback)
    {
        this.activity = activity;
        this.callback = callback;
        if (Build.VERSION.SDK_INT >= 33)
            register33();
    }

    private void register33()
    {
        OnBackInvokedCallback cb = () -> {
            if (!callback.onBack())
                activity.finish();
        };
        activity.getOnBackInvokedDispatcher()
            .registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
        registered = cb;
    }

    /** Call from Activity.onBackPressed(). Returns true if consumed. */
    public boolean handle()
    {
        return callback.onBack();
    }

    public void unregister()
    {
        if (Build.VERSION.SDK_INT >= 33 && registered != null) {
            activity.getOnBackInvokedDispatcher()
                .unregisterOnBackInvokedCallback((OnBackInvokedCallback) registered);
            registered = null;
        }
    }
}
