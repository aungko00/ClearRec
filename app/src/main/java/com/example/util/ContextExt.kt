package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent

/**
 * Unwraps LocaleHelper / Compose ContextWrappers to find the host Activity when available.
 */
tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Safely launches an external Activity intent from any Compose/wrapped Context
 * without throwing AndroidRuntimeException (missing FLAG_ACTIVITY_NEW_TASK).
 */
fun Context.safeStartActivity(intent: Intent) {
    val host = findActivity()
    if (host != null) {
        runCatching { host.startActivity(intent) }.onFailure {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { applicationContext.startActivity(intent) }
        }
    } else {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
    }
}
