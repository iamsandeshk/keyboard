package com.sandesh.glowkeys.app

import androidx.core.graphics.ColorUtils.calculateContrast
import com.sandesh.glowkeys.render.Themes
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppColorsTest {
    @Test fun accentsStayReadableInLightAndDark() {
        val extremes = listOf(0xFFFFFFFF, 0xFF000000, 0xFFFFFF00, 0xFF0066FF, 0xFFD97706).map { it.toInt() }
        for (dark in listOf(false, true)) for (accent in Themes.all.map { it.defaultAccent } + extremes) {
            val p = appColors(accent, dark)
            for (back in listOf(p.card, p.surface)) for (ink in listOf(p.accent, p.text, p.muted))
                assertTrue("%08X on %08X, dark=$dark".format(ink, back), calculateContrast(ink, back) >= 4.5)
            assertTrue("label on %08X".format(p.accent), calculateContrast(p.onAccent, p.accent) >= 4.5)
        }
    }
}
