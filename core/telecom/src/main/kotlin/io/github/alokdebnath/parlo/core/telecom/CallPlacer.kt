package io.github.alokdebnath.parlo.core.telecom

import android.Manifest
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import androidx.annotation.RequiresPermission
import androidx.core.content.getSystemService

object CallPlacer {
    @RequiresPermission(Manifest.permission.CALL_PHONE)
    fun placeCall(context: Context, number: String) {
        val telecom = context.getSystemService<TelecomManager>() ?: return
        telecom.placeCall(Uri.fromParts("tel", number, null), Bundle())
    }
}
