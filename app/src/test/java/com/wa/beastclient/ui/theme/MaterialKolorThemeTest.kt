package com.wa.beastclient.ui.theme

import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MaterialKolorThemeTest {

    @Test
    fun resolvePaletteStyleMatchesThemeCharacter() {
        assertEquals(PaletteStyle.Vibrant, resolvePaletteStyleForTheme(WuppThemeMode.SYNTHWAVE))
        assertEquals(PaletteStyle.Vibrant, resolvePaletteStyleForTheme(WuppThemeMode.EMBER))
        assertEquals(PaletteStyle.Neutral, resolvePaletteStyleForTheme(WuppThemeMode.PAPER_INK))
        assertEquals(PaletteStyle.Neutral, resolvePaletteStyleForTheme(WuppThemeMode.NOIR_GOLD))
        assertEquals(PaletteStyle.Expressive, resolvePaletteStyleForTheme(WuppThemeMode.AMOLED))
        assertEquals(PaletteStyle.Expressive, resolvePaletteStyleForTheme(WuppThemeMode.LIGHT))
    }

    @Test
    fun buildWuppMaterialColorSchemeGeneratesHarmonizedTonalRolesForLightDarkAndAmoled() {
        val lightScheme = buildWuppMaterialColorScheme(
            waColors = WaLightColors,
            themeMode = WuppThemeMode.LIGHT,
            pureBlackOled = false,
            dynamicScheme = null
        )
        assertEquals(WaLightColors.accentGreen, lightScheme.primary)
        assertEquals(WaLightColors.appSurface, lightScheme.background)
        assertNotEquals(Color.Unspecified, lightScheme.tertiaryContainer)
        assertNotEquals(Color.Unspecified, lightScheme.inversePrimary)

        val amoledScheme = buildWuppMaterialColorScheme(
            waColors = WaAmoledColors,
            themeMode = WuppThemeMode.AMOLED,
            pureBlackOled = true,
            dynamicScheme = null
        )
        assertEquals(WaAmoledColors.accentGreen, amoledScheme.primary)
        assertEquals(Color.Black, amoledScheme.surfaceContainerLowest)
    }
}
