package io.github.alokdebnath.parlo.core.messaging

import android.annotation.SuppressLint
import android.content.Context
import android.telephony.CarrierConfigManager
import androidx.core.content.getSystemService

/** What the carrier accepts in an MMS. Carriers often leave these unset; AOSP's defaults fill in. */
internal data class MmsLimits(
    val maxMessageBytes: Int,
    val maxImageWidth: Int,
    val maxImageHeight: Int,
    val groupMmsEnabled: Boolean,
) {
    companion object {
        private const val DEFAULT_MAX_BYTES = 300 * 1024
        private const val DEFAULT_MAX_WIDTH = 640
        private const val DEFAULT_MAX_HEIGHT = 480

        @SuppressLint("MissingPermission") // READ_PHONE_STATE, held by the default phone app; a refusal falls back.
        fun of(context: Context, subscriptionId: Int?): MmsLimits {
            val config = runCatching {
                val manager = context.getSystemService<CarrierConfigManager>()
                if (subscriptionId != null) manager?.getConfigForSubId(subscriptionId) else manager?.config
            }.getOrNull()
            fun int(key: String, default: Int) = config?.getInt(key, 0)?.takeIf { it > 0 } ?: default
            return MmsLimits(
                maxMessageBytes = int(CarrierConfigManager.KEY_MMS_MAX_MESSAGE_SIZE_INT, DEFAULT_MAX_BYTES),
                maxImageWidth = int(CarrierConfigManager.KEY_MMS_MAX_IMAGE_WIDTH_INT, DEFAULT_MAX_WIDTH),
                maxImageHeight = int(CarrierConfigManager.KEY_MMS_MAX_IMAGE_HEIGHT_INT, DEFAULT_MAX_HEIGHT),
                groupMmsEnabled = config?.getBoolean(CarrierConfigManager.KEY_MMS_GROUP_MMS_ENABLED_BOOL, true) ?: true,
            )
        }
    }
}
