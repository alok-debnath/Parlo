package io.github.alokdebnath.parlo.core.messaging

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService

/** Parlo must be the default SMS app to receive messages and to write to the message store. */
object SmsRole {
    fun isHeld(context: Context): Boolean =
        context.getSystemService<RoleManager>()?.isRoleHeld(RoleManager.ROLE_SMS) == true

    /** The system dialog that asks the user to make Parlo the default SMS app; null where there is no such role. */
    fun requestIntent(context: Context): Intent? = context.getSystemService<RoleManager>()
        ?.takeIf { it.isRoleAvailable(RoleManager.ROLE_SMS) }
        ?.createRequestRoleIntent(RoleManager.ROLE_SMS)
}
