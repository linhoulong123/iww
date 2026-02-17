package com.iww.module.core.config

import android.app.Activity
import android.content.Context
import java.lang.ref.WeakReference

object RuntimeConfig {

    private var launcherUIActivityRef: WeakReference<Activity>? = null
    private var applicationContextRef: WeakReference<Context>? = null
    private var launcherUIActivityCallback: WeakReference<((Activity) -> Unit)>? = null

    fun setLauncherUIActivity(activity: Activity?) {
        launcherUIActivityRef = if (activity != null) {
            WeakReference(activity)
        } else {
            null
        }
        
        if (activity != null) {
            launcherUIActivityCallback?.get()?.invoke(activity)
        }
    }

    fun getLauncherUIActivity(): Activity? {
        return launcherUIActivityRef?.get()?.takeIf {
            !it.isFinishing && !it.isDestroyed
        }
    }

    fun setLauncherUIActivityCallback(callback: ((Activity) -> Unit)?) {
        launcherUIActivityCallback = if (callback != null) {
            WeakReference(callback)
        } else {
            null
        }
    }

    fun setApplicationContext(context: Context?) {
        applicationContextRef = if (context != null) {
            WeakReference(context.applicationContext)
        } else {
            null
        }
    }

    fun getApplicationContext(): Context? {
        return applicationContextRef?.get()
    }

    fun reset() {
        launcherUIActivityRef = null
        applicationContextRef = null
        launcherUIActivityCallback = null
    }

    fun clear() {
        reset()
    }
}
