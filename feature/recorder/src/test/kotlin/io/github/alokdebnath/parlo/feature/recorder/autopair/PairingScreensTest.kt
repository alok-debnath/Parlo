package io.github.alokdebnath.parlo.feature.recorder.autopair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PairingScreensTest {
    private val english = SettingsLabels.English

    /** The same labels in German, as the phone's Settings would give them. */
    private val german = SettingsLabels(
        wireless = setOf(normalise("Drahtloses Debugging")) + english.wireless,
        pairWithCode = setOf(normalise("Gerät über einen Kopplungscode koppeln")) + english.pairWithCode,
        mainSwitch = setOf(normalise("Drahtloses Debugging verwenden")) + english.mainSwitch,
        pairDialogTitle = setOf(normalise("Mit Gerät koppeln")) + english.pairDialogTitle,
    )

    private fun settings(vararg nodes: ScreenNode) = Screen(SETTINGS_PACKAGE, nodes.toList())

    @Test
    fun `developer options opens the wireless debugging row`() {
        val screen = settings(
            ScreenNode(text = "Developer options"),
            ScreenNode(text = "USB debugging", clickable = true),
            ScreenNode(text = "Wireless debugging", clickable = true),
            ScreenNode(className = "android.widget.Switch", checkable = true, clickable = true),
        )
        assertEquals(Move.Tap(2, AutoPairStage.OpeningSettings), nextMove(screen, english))
    }

    @Test
    fun `the page switches wireless debugging on when it is off`() {
        val screen = settings(
            ScreenNode(text = "Wireless debugging"),
            ScreenNode(text = "Use wireless debugging", clickable = true),
            ScreenNode(className = "android.widget.Switch", checkable = true, checked = false, clickable = true),
        )
        assertEquals(Move.Tap(2, AutoPairStage.TurningOnWireless), nextMove(screen, english))
    }

    @Test
    fun `a page whose switch title is unknown is still found by its title and only switch`() {
        val screen = settings(
            ScreenNode(text = "Wireless debugging"),
            ScreenNode(text = "Something an OEM renamed", clickable = true),
            ScreenNode(
                className = "com.google.android.material.materialswitch.MaterialSwitch",
                checkable = true,
                clickable = true,
            ),
        )
        assertEquals(Move.Tap(2, AutoPairStage.TurningOnWireless), nextMove(screen, english))
    }

    @Test
    fun `the page opens pairing with a code once it is on`() {
        val screen = settings(
            ScreenNode(text = "Wireless debugging"),
            ScreenNode(text = "Use wireless debugging", clickable = true),
            ScreenNode(className = "android.widget.Switch", checkable = true, checked = true, clickable = true),
            ScreenNode(text = "Pair device with QR code", clickable = true),
            ScreenNode(text = "Pair device with pairing code", clickable = true),
        )
        assertEquals(Move.Tap(4, AutoPairStage.OpeningPairing), nextMove(screen, english))
    }

    @Test
    fun `an on page still loading its rows waits`() {
        val screen = settings(
            ScreenNode(text = "Use wireless debugging", clickable = true),
            ScreenNode(className = "android.widget.Switch", checkable = true, checked = true, clickable = true),
        )
        assertEquals(Move.Wait(AutoPairStage.OpeningPairing), nextMove(screen, english))
    }

    @Test
    fun `labels in the phone's language are followed`() {
        val screen = settings(
            ScreenNode(text = "Drahtloses Debugging"),
            ScreenNode(text = "Gerät über einen Kopplungscode koppeln", clickable = true),
        )
        assertEquals(Move.Tap(1, AutoPairStage.OpeningPairing), nextMove(screen, german))
        assertEquals(Move.Wait(AutoPairStage.OpeningSettings), nextMove(screen, english))
    }

    @Test
    fun `the dialog's code and port are read by their ids, in any language`() {
        val screen = settings(
            ScreenNode(id = "com.android.settings:id/l_adbwirelessdialog"),
            ScreenNode(text = "Mit Gerät koppeln"),
            ScreenNode(id = "com.android.settings:id/pairing_code", text = "482913"),
            ScreenNode(id = "com.android.settings:id/ip_addr", text = "192.168.1.20:37105"),
        )
        assertEquals(Move.Pair("482913", 37105), nextMove(screen, english))
    }

    @Test
    fun `the code alone is enough while the address is still a placeholder`() {
        val screen = settings(
            ScreenNode(id = "com.android.settings:id/pairing_code", text = "482913"),
            ScreenNode(id = "com.android.settings:id/ip_addr", text = ""),
        )
        assertEquals(Move.Pair("482913", null), nextMove(screen, english))
    }

    @Test
    fun `a dialog without its code yet waits for it`() {
        val screen = settings(
            ScreenNode(id = "com.android.settings:id/l_adbwirelessdialog"),
            ScreenNode(id = "com.android.settings:id/pairing_code", text = ""),
        )
        assertEquals(Move.Wait(AutoPairStage.ReadingCode), nextMove(screen, english))
    }

    @Test
    fun `a dialog without ids is found by its title and its code by shape`() {
        val screen = settings(
            ScreenNode(text = "Pair with device"),
            ScreenNode(text = "Wi‑Fi pairing code"),
            ScreenNode(text = "482 913"),
            ScreenNode(text = "IP address & Port"),
            ScreenNode(text = "10.0.0.7:41234"),
        )
        assertEquals(Move.Pair("482913", 41234), nextMove(screen, english))
    }

    @Test
    fun `the network prompt ticks always allow, then allows`() {
        val unticked = Screen(
            SYSTEM_UI_PACKAGE,
            listOf(
                ScreenNode(text = "Allow wireless debugging on this network?"),
                ScreenNode(id = "android:id/alwaysUse", checkable = true, checked = false, clickable = true),
                ScreenNode(id = "android:id/button2", text = "Cancel", clickable = true),
                ScreenNode(id = "android:id/button1", text = "Allow", clickable = true),
            ),
        )
        assertEquals(Move.Tap(1, AutoPairStage.AllowingNetwork), nextMove(unticked, english))
        val ticked = unticked.copy(nodes = unticked.nodes.toMutableList().also { it[1] = it[1].copy(checked = true) })
        assertEquals(Move.Tap(3, AutoPairStage.AllowingNetwork), nextMove(ticked, english))
    }

    @Test
    fun `other system ui windows and other apps are left alone`() {
        val shade =
            Screen(
                SYSTEM_UI_PACKAGE,
                listOf(ScreenNode(id = "android:id/button1", text = "Clear all", clickable = true)),
            )
        assertEquals(Move.Wait(null), nextMove(shade, english))
        val other = Screen("com.example", listOf(ScreenNode(text = "Wireless debugging", clickable = true)))
        assertEquals(Move.Wait(null), nextMove(other, english))
    }

    @Test
    fun `codes and ports are parsed strictly`() {
        assertEquals("123456", pairingCode(" 123456 "))
        assertEquals("123456", pairingCode("123-456"))
        assertNull(pairingCode("1234567"))
        assertNull(pairingCode("192.168.1.2"))
        assertNull(pairingCode("37105"))
        assertEquals(37105, pairingPort("192.168.1.20:37105"))
        assertEquals(37105, pairingPort("[fe80::1]:37105"))
        assertNull(pairingPort("192.168.1.20"))
        assertNull(pairingPort("192.168.1.20:99999"))
    }

    @Test
    fun `labels match however Settings spaces or hyphenates them`() {
        assertEquals(normalise("Wi-Fi pairing code"), normalise("Wi‑Fi pairing  code"))
    }

    @Test
    fun `the page's own address gives the connect port, the pairing dialog's does not`() {
        val page = settings(
            ScreenNode(text = "Use wireless debugging", clickable = true),
            ScreenNode(text = "IP address & Port"),
            ScreenNode(text = "192.168.1.207:35425"),
            ScreenNode(text = "Pair device with pairing code", clickable = true),
        )
        assertEquals(35425, connectPortOn(page, english))
        val dialog = settings(
            ScreenNode(id = "com.android.settings:id/pairing_code", text = "482913"),
            ScreenNode(id = "com.android.settings:id/ip_addr", text = "192.168.1.207:41557"),
        )
        assertNull(connectPortOn(dialog, english))
        val off = settings(ScreenNode(text = "Use wireless debugging", clickable = true))
        assertNull(connectPortOn(off, english))
    }
}
