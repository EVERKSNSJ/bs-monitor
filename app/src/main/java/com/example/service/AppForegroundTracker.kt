package com.example.service

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.Collections

/**
 * Tracks whether any Activity of БС Монитор is currently visible on screen so we only
 * restore MainActivity to front when Clash Mi was launched while the user was in our app.
 */
class AppForegroundTracker : Application.ActivityLifecycleCallbacks {

    private val startedActivityIds = Collections.synchronizedSet(mutableSetOf<Int>())

    val isAppInForeground: Boolean
        get() = startedActivityIds.isNotEmpty()

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityStarted(activity: Activity) {
        startedActivityIds.add(System.identityHashCode(activity))
    }

    override fun onActivityResumed(activity: Activity) {
        startedActivityIds.add(System.identityHashCode(activity))
    }

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) {
        startedActivityIds.remove(System.identityHashCode(activity))
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) {
        startedActivityIds.remove(System.identityHashCode(activity))
    }
}
