package io.github.alokdebnath.parlo.feature.recorder.autopair

import android.annotation.SuppressLint
import android.content.Context
import java.util.Locale

/*
 * What the pairing helper sees and what it does about it, kept apart from Android's accessibility
 * classes so it can be tested. The service flattens the active window into [ScreenNode]s, asks
 * [nextMove], and carries the move out.
 */

internal const val SETTINGS_PACKAGE = "com.android.settings"
internal const val SYSTEM_UI_PACKAGE = "com.android.systemui"

/** One view of the window, as much of it as the decision needs. */
internal data class ScreenNode(
    val id: String? = null,
    val text: String? = null,
    val className: String? = null,
    val checkable: Boolean = false,
    val checked: Boolean = false,
    val enabled: Boolean = true,
    /** It or one of its ancestors takes a click. */
    val clickable: Boolean = false,
)

internal data class Screen(val packageName: String?, val nodes: List<ScreenNode>)

/**
 * The words Settings uses, in the phone's language: read from Settings' own resources by name
 * (they come from SettingsLib and Settings), with the English ones as a fallback. Each set is
 * normalised with [normalise].
 */
internal data class SettingsLabels(
    /** The Developer options row, and the Wireless debugging page's title. */
    val wireless: Set<String>,
    val pairWithCode: Set<String>,
    /** The page's main switch, "Use wireless debugging". */
    val mainSwitch: Set<String>,
    val pairDialogTitle: Set<String>,
) {
    companion object {
        val English = SettingsLabels(
            wireless = setOf(normalise("Wireless debugging")),
            pairWithCode = setOf(normalise("Pair device with pairing code")),
            mainSwitch = setOf(normalise("Use wireless debugging")),
            pairDialogTitle = setOf(normalise("Pair with device")),
        )

        // Another app's strings can only be found by name.
        @SuppressLint("DiscouragedApi")
        fun load(context: Context): SettingsLabels {
            val resources = runCatching {
                context.packageManager.getResourcesForApplication(SETTINGS_PACKAGE)
            }.getOrNull()

            fun read(vararg names: String): Set<String> = names.mapNotNull { name ->
                val id = resources?.getIdentifier(name, "string", SETTINGS_PACKAGE) ?: 0
                if (id == 0) null else runCatching { resources?.getString(id) }.getOrNull()
            }.filter { it.isNotBlank() }.map(::normalise).toSet()

            return SettingsLabels(
                wireless = read("enable_adb_wireless", "adb_wireless_settings") + English.wireless,
                pairWithCode = read("adb_pair_method_code_title") + English.pairWithCode,
                mainSwitch = read("wireless_debugging_main_switch_title") + English.mainSwitch,
                pairDialogTitle = read("adb_pairing_device_dialog_title") + English.pairDialogTitle,
            )
        }
    }
}

/** Lower case, plain hyphens and single spaces, so a label matches however Settings spaced or hyphenated it. */
internal fun normalise(text: String): String = text
    .replace('‑', '-')
    .replace('‐', '-')
    .replace(' ', ' ')
    .replace(Regex("\\s+"), " ")
    .trim()
    .lowercase(Locale.ROOT)

/** What the helper does next. */
internal sealed interface Move {
    /** Click [index] in the screen's nodes; [stage] is what that click is for. */
    data class Tap(val index: Int, val stage: AutoPairStage) : Move

    /** The pairing dialog shows [code]; [port] is its port when the dialog shows one. */
    data class Pair(val code: String, val port: Int?) : Move

    /** Nothing to do yet; [stage] is what the helper is waiting for, null when it can't tell. */
    data class Wait(val stage: AutoPairStage?) : Move
}

/** Decides what to do on [screen]. */
internal fun nextMove(screen: Screen, labels: SettingsLabels): Move = when (screen.packageName) {
    SYSTEM_UI_PACKAGE -> networkPrompt(screen.nodes)
    SETTINGS_PACKAGE -> settingsMove(screen.nodes, labels)
    else -> Move.Wait(null)
}

/** "Allow wireless debugging on this network?": tick "Always allow on this network", then Allow. */
private fun networkPrompt(nodes: List<ScreenNode>): Move {
    val always = nodes.indexOfFirst { it.id == ALWAYS_USE_ID }
    val allow = nodes.indexOfFirst { it.id == POSITIVE_BUTTON_ID && it.enabled }
    // Any other System UI window (the shade, a different prompt) is not Parlo's business.
    if (always < 0 || allow < 0) return Move.Wait(null)
    return if (!nodes[always].checked) {
        Move.Tap(always, AutoPairStage.AllowingNetwork)
    } else {
        Move.Tap(allow, AutoPairStage.AllowingNetwork)
    }
}

private fun settingsMove(nodes: List<ScreenNode>, labels: SettingsLabels): Move {
    // 1. The pairing dialog: read the code (and the port, once it shows).
    pairingDialog(nodes, labels)?.let { return it }

    // 2. The Wireless debugging page, on: open "Pair device with pairing code".
    val pair = nodes.indexOfFirst { it.enabled && it.clickable && it.matches(labels.pairWithCode) }
    if (pair >= 0) return Move.Tap(pair, AutoPairStage.OpeningPairing)

    // 3. The page, off: its main switch. Found by its title, or, on a page titled Wireless debugging
    //    with no clickable row of that name (so not Developer options), as its only switch.
    val switchTitle = nodes.indexOfFirst { it.matches(labels.mainSwitch) }
    val onWirelessPage = switchTitle >= 0 ||
        (nodes.any { it.matches(labels.wireless) } && nodes.none { it.clickable && it.matches(labels.wireless) })
    if (onWirelessPage) {
        val switch = nodes.indexOfFirst { it.checkable && it.enabled && it.className.isSwitch() }
        return when {
            switch >= 0 && !nodes[switch].checked -> Move.Tap(switch, AutoPairStage.TurningOnWireless)

            switch < 0 && switchTitle >= 0 && nodes[switchTitle].clickable -> Move.Tap(
                switchTitle,
                AutoPairStage.TurningOnWireless,
            )

            // On, and the pairing rows are still appearing.
            else -> Move.Wait(AutoPairStage.OpeningPairing)
        }
    }

    // 4. Developer options: the Wireless debugging row opens the page.
    val row = nodes.indexOfFirst { it.enabled && it.clickable && it.matches(labels.wireless) }
    if (row >= 0) return Move.Tap(row, AutoPairStage.OpeningSettings)

    return Move.Wait(AutoPairStage.OpeningSettings)
}

/**
 * Wireless debugging's own port, from the page's "IP address & Port" row, when [screen] is the
 * Wireless debugging page and it is on. Starting the recorder on it needs no mDNS search.
 */
internal fun connectPortOn(screen: Screen, labels: SettingsLabels): Int? {
    if (screen.packageName != SETTINGS_PACKAGE) return null
    val nodes = screen.nodes
    val onPage = nodes.any { it.matches(labels.pairWithCode) || it.matches(labels.mainSwitch) }
    val inDialog = nodes.any { it.id?.endsWith(PAIRING_CODE_ID) == true || it.id?.endsWith(DIALOG_ID) == true }
    if (!onPage || inDialog) return null
    return nodes.firstNotNullOfOrNull { it.text?.let(::pairingPort) }
}

private fun pairingDialog(nodes: List<ScreenNode>, labels: SettingsLabels): Move? {
    val codeNode = nodes.firstOrNull { it.id?.endsWith(PAIRING_CODE_ID) == true }
    val byId = codeNode != null || nodes.any { it.id?.endsWith(DIALOG_ID) == true }
    val byTitle = nodes.any { it.matches(labels.pairDialogTitle) }
    if (!byId && !byTitle) return null
    // Settings fills in the code and the address separately; the code alone is enough to pair.
    val code = codeNode?.text?.let(::pairingCode) ?: nodes.firstNotNullOfOrNull { it.text?.let(::pairingCode) }
        ?: return Move.Wait(AutoPairStage.ReadingCode)
    val address = nodes.firstOrNull { it.id?.endsWith(IP_ADDRESS_ID) == true }?.text
    val port = (address?.let(::pairingPort)) ?: nodes.firstNotNullOfOrNull { it.text?.let(::pairingPort) }
    return Move.Pair(code, port)
}

private fun ScreenNode.matches(labels: Set<String>): Boolean = text?.let { normalise(it) in labels } == true

private fun String?.isSwitch(): Boolean =
    this != null && (endsWith("Switch") || endsWith("SwitchCompat") || endsWith("SwitchMaterial"))

/** The pairing code when [text] is one: six digits, perhaps split in two by a space or hyphen. */
internal fun pairingCode(text: String): String? = CODE.matchEntire(text.trim())?.groupValues?.let { it[1] + it[2] }

/** The port at the end of an "address:port" text, such as "192.168.1.20:37105" or "[fe80::1]:37105". */
internal fun pairingPort(text: String): Int? {
    val match = ADDRESS.find(text.trim()) ?: return null
    return match.groupValues[1].toIntOrNull()?.takeIf { it in 1..65_535 }
}

private val CODE = Regex("""(\d{3})[ \-‑]?(\d{3})""")
private val ADDRESS = Regex("""(?:\d{1,3}(?:\.\d{1,3}){3}|\[[0-9a-fA-F:]+])\s*:\s*(\d{2,5})$""")

private const val PAIRING_CODE_ID = ":id/pairing_code"
private const val IP_ADDRESS_ID = ":id/ip_addr"
private const val DIALOG_ID = ":id/l_adbwirelessdialog"
private const val ALWAYS_USE_ID = "android:id/alwaysUse"
private const val POSITIVE_BUTTON_ID = "android:id/button1"
