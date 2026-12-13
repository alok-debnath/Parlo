package io.github.alokdebnath.parlo.feature.incall

import androidx.compose.ui.graphics.Color
import io.github.alokdebnath.parlo.core.designsystem.theme.ContrastRules
import io.github.alokdebnath.parlo.core.designsystem.theme.composite
import io.github.alokdebnath.parlo.core.designsystem.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoLegibilityTest {
    private fun flat(color: Color) = Region(color, color, color)

    private fun shownInk(l: Legibility, background: Color): Double =
        contrastRatio(l.ink, composite(l.scrim.copy(alpha = l.alpha), background))

    @Test
    fun darkPhotoNeedsNoShade() {
        val l = PhotoLegibility.forText(flat(Color(0xFF202020)))
        assertTrue(l.isLightInk)
        assertEquals(0f, l.alpha, 0f)
    }

    @Test
    fun whitePhotoGetsDarkTextWithoutShade() {
        val l = PhotoLegibility.forText(flat(Color.White))
        assertEquals(PhotoLegibility.DarkInk, l.ink)
        assertEquals(0f, l.alpha, 0f)
    }

    @Test
    fun redPhotoReachesTheTargetWithTheChosenInk() {
        val reds = listOf(Color(0xFFE53935), Color(0xFFFF1A1A), Color(0xFFB71C1C), Color(0xFFFF6659))
        for (red in reds) {
            val region = flat(red)
            val l = PhotoLegibility.forText(region)
            val bg = if (l.isLightInk) region.lightest else region.darkest
            assertTrue(
                "$red: ${shownInk(l, bg)}",
                shownInk(l, bg) >= PhotoLegibility.TARGET - 0.02,
            )
        }
    }

    @Test
    fun midGreyReachesTheTarget() {
        // Mid greys are the worst case for both inks.
        for (v in 0x40..0xC0 step 8) {
            val region = flat(Color(v / 255f, v / 255f, v / 255f))
            val l = PhotoLegibility.forText(region)
            val bg = if (l.isLightInk) region.lightest else region.darkest
            assertTrue("grey $v: ${shownInk(l, bg)}", shownInk(l, bg) >= PhotoLegibility.TARGET - 0.02)
        }
    }

    @Test
    fun busyPhotoIsJudgedByItsWorstSpot() {
        // Mostly dark, with bright specks: the average alone would pass white text.
        val busy = Region(average = Color(0xFF303030), lightest = Color(0xFFF0F0F0), darkest = Color(0xFF000000))
        val l = PhotoLegibility.forText(busy)
        assertTrue(l.isLightInk)
        assertTrue("a speck behind the text needs shade", l.alpha > 0.3f)
    }

    @Test
    fun scrimIsTheLeastThatWorks() {
        val bg = Color(0xFFB0B0B0)
        val alpha = PhotoLegibility.scrimNeeded(Color.White, bg, Color.Black, 4.5, 0.9f)
        assertTrue(contrastRatio(Color.White, composite(Color.Black.copy(alpha = alpha), bg)) >= 4.5)
        val less = alpha - 0.03f
        assertTrue(contrastRatio(Color.White, composite(Color.Black.copy(alpha = less), bg)) < 4.5)
    }

    @Test
    fun scrimStopsAtItsCapWhenNothingWorks() {
        val alpha = PhotoLegibility.scrimNeeded(Color.White, Color.White, Color.Black, 21.0, 0.5f)
        assertEquals(0.5f, alpha, 0f)
    }

    @Test
    fun footOverBrightPhotoIsDarkerThanOverDark() {
        val bright = PhotoLegibility.footShade(flat(Color(0xFFEEEEEE)))
        val dark = PhotoLegibility.footShade(flat(Color(0xFF101010)))
        assertTrue(bright > dark)
        assertEquals(0f, dark, 0f)
    }

    @Test
    fun darkeningTheScreenLowersWhatTextNeeds() {
        val bright = PosterLight(flat(Color(0xFFDDDDDD)), flat(Color(0xFFDDDDDD)))
        val before = PhotoLegibility.forText(bright.top)
        val after = PhotoLegibility.forText(bright.shaded(0.6f).top)
        assertTrue(before.ink == PhotoLegibility.DarkInk || before.alpha > after.alpha)
    }

    @Test
    fun sampleSplitsTopAndBottomAndCropsToTheScreen() {
        // 10 wide, 20 tall: red top half, white bottom half. A square screen crops to the middle
        // 10x10 rows (5..15), so the top band (36%) is red and the bottom band (from 50%) is white.
        val w = 10
        val h = 20
        val px = IntArray(w * h) { i -> if (i / w < 10) 0xFFFF0000.toInt() else 0xFFFFFFFF.toInt() }
        val light = PhotoLegibility.sample(px, w, h, screenAspect = 1f)
        assertTrue(light.top.average.red > 0.9f && light.top.average.green < 0.1f)
        assertTrue(light.bottom.average.green > 0.9f)
    }

    @Test
    fun sampleOfABusyBandHasWideExtremes() {
        val w = 8
        val h = 8
        val px = IntArray(w * h) { i -> if (i % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF000000.toInt() }
        val region = PhotoLegibility.sample(px, w, h, 1f).top
        assertTrue(region.lightest.green > 0.9f)
        assertTrue(region.darkest.green < 0.1f)
    }

    @Test
    fun colourPosterIsLegibleWithItsOwnInk() {
        // The poster fills the avatar's hues use: S .5 V .62 over S .6 V .22.
        for (hue in 0 until 360 step 20) {
            val light = PhotoLegibility.fillLight(
                posterTop(hue.toFloat()),
                posterBottom(hue.toFloat()),
            )
            val l = PhotoLegibility.forText(light.top)
            val bg = if (l.isLightInk) light.top.lightest else light.top.darkest
            assertTrue(
                "hue $hue: ${shownInk(l, bg)}",
                shownInk(l, bg) >= PhotoLegibility.TARGET - 0.02,
            )
        }
    }

    @Test
    fun iconsOnTheFootKeepGraphicContrastOnAnyPhoto() {
        // White icons sit on glass (a white fill) over the shaded, blurred photo.
        val photos =
            listOf(Color.White, Color(0xFFF5F5F5), Color(0xFFE53935), Color(0xFFFFD600), Color(0xFF808080), Color.Black)
        for (photo in photos) {
            val region = flat(photo)
            val shade = PhotoLegibility.footShade(region)
            val behind = composite(Color.Black.copy(alpha = shade), photo)
            val glass = composite(Color.White.copy(alpha = 0.2f), behind)
            val ratio = contrastRatio(Color.White, glass)
            assertTrue("$photo: icons $ratio", ratio >= ContrastRules.GRAPHIC)
        }
    }

    @Test
    fun iconsInTheHeaderKeepGraphicContrastOnAnyPhoto() {
        val photos =
            listOf(Color.White, Color(0xFFF5F5F5), Color(0xFFE53935), Color(0xFFFFD600), Color(0xFF808080), Color.Black)
        for (photo in photos) {
            val region = flat(photo)
            val l = PhotoLegibility.forText(region)
            val behind = composite(l.scrim.copy(alpha = l.alpha), photo)
            val ratio = contrastRatio(l.ink, behind)
            assertTrue("$photo: icons $ratio", ratio >= ContrastRules.GRAPHIC)
        }
    }

    @Test
    fun glassOverALightPhotoDarkensForItsIcons() {
        for (photo in listOf(Color.White, Color(0xFFF5F5F5), Color(0xFFFFD600), Color(0xFF808080), Color.Black)) {
            val fill = PhotoLegibility.glassFill(PhotoLegibility.glassShade(flat(photo)))
            val ratio = contrastRatio(Color.White, composite(fill, photo))
            assertTrue("$photo: glass icon $ratio", ratio >= ContrastRules.GRAPHIC)
        }
        assertEquals(0f, PhotoLegibility.glassShade(flat(Color.Black)), 0f)
        assertEquals(PhotoLegibility.GLASS_TINT, PhotoLegibility.glassFill(0f).alpha, 0.001f)
    }

    @Test
    fun secondaryInkReachesTheTargetToo() {
        for (v in 0x00..0xFF step 8) {
            val region = flat(Color(v / 255f, v / 255f, v / 255f))
            val l = PhotoLegibility.forText(region)
            // Only photos the shade can fix: the cap is the cap.
            if (l.alpha >= 0.59f) continue
            val bg = if (l.isLightInk) region.lightest else region.darkest
            val ratio = contrastRatio(l.mutedInk, composite(l.scrim.copy(alpha = l.alpha), bg))
            assertTrue("grey $v: muted $ratio", ratio >= PhotoLegibility.TARGET - 0.03)
        }
    }

    @Test
    fun seeThroughPixelsCountAsTheyLookOverTheBase() {
        // Fully transparent white over the poster's dark base is dark, not white.
        val px = IntArray(16) { 0x00FFFFFF }
        val light = PhotoLegibility.sample(px, 4, 4, 1f)
        assertTrue(light.top.average.green < 0.1f)
        // Half-see-through white is between.
        val half = PhotoLegibility.sample(IntArray(16) { 0x80FFFFFF.toInt() }, 4, 4, 1f)
        assertTrue(half.top.average.green in 0.3f..0.9f)
    }

    @Test
    fun aSinglePixelPictureIsRead() {
        val light = PhotoLegibility.sample(intArrayOf(0xFF336699.toInt()), 1, 1, 0.5f)
        assertEquals(light.top.average.red, light.bottom.average.red, 0.001f)
        assertEquals(0.2f, light.top.average.red, 0.01f)
    }

    @Test
    fun anUnusableScreenAspectFallsBackToSquare() {
        val px = IntArray(100) { 0xFFFFFFFF.toInt() }
        for (aspect in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            val light = PhotoLegibility.sample(px, 10, 10, aspect)
            assertTrue("aspect $aspect", light.top.average.green > 0.9f)
        }
    }
}
