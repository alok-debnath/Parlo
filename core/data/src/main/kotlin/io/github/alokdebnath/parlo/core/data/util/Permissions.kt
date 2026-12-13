package io.github.alokdebnath.parlo.core.data.util

import android.content.Context
import android.content.pm.PackageManager

/** Whether the app holds [permission]. */
fun Context.isGranted(permission: String): Boolean =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
