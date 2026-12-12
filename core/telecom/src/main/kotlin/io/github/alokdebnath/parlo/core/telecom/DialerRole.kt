package io.github.alokdebnath.parlo.core.telecom

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService

/** Parlo must hold the dialer role to receive calls through its InCallService. */
object DialerRole {
    fun isHeld(context: Context): Boolean =
        context.getSystemService<RoleManager>()?.isRoleHeld(RoleManager.ROLE_DIALER) == true

    /** The system dialog that asks the user to make Parlo the default phone app. */
    fun requestIntent(context: Context): Intent? = context.getSystemService<RoleManager>()
        ?.takeIf { it.isRoleAvailable(RoleManager.ROLE_DIALER) }
        ?.createRequestRoleIntent(RoleManager.ROLE_DIALER)
}
