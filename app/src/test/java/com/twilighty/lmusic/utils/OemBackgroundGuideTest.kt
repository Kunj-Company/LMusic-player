package com.twilighty.lmusic.utils

import com.google.common.truth.Truth.assertThat
import com.twilighty.lmusic.R
import com.twilighty.lmusic.utils.OemBackgroundGuide.Maker
import org.junit.jupiter.api.Test

class OemBackgroundGuideTest {

    @Test
    fun `brand decides when the manufacturer is a parent company`() {
        assertThat(OemBackgroundGuide.forDevice("Xiaomi", "POCO").maker).isEqualTo(Maker.XIAOMI)
        assertThat(OemBackgroundGuide.forDevice("BBK", "realme").maker).isEqualTo(Maker.OPPO_FAMILY)
        assertThat(OemBackgroundGuide.forDevice("vivo", "iQOO").maker).isEqualTo(Maker.VIVO)
    }

    @Test
    fun `names are matched whatever their case or padding`() {
        assertThat(OemBackgroundGuide.forDevice(" SAMSUNG ", "samsung").maker).isEqualTo(Maker.SAMSUNG)
        assertThat(OemBackgroundGuide.forDevice("OnePlus", "OnePlus").maker).isEqualTo(Maker.OPPO_FAMILY)
        assertThat(OemBackgroundGuide.forDevice("HONOR", "HONOR").maker).isEqualTo(Maker.HUAWEI_HONOR)
    }

    @Test
    fun `each maker gets its own steps and at least one settings screen to try`() {
        val samsung = OemBackgroundGuide.forDevice("samsung", "samsung")
        assertThat(samsung.stepsRes).isEqualTo(R.string.background_help_steps_samsung)
        assertThat(samsung.settingsScreens).isNotEmpty()

        val xiaomi = OemBackgroundGuide.forDevice("Xiaomi", "Redmi")
        assertThat(xiaomi.stepsRes).isEqualTo(R.string.background_help_steps_xiaomi)
        assertThat(xiaomi.settingsScreens.first().first).isEqualTo("com.miui.securitycenter")
    }

    @Test
    fun `unknown or missing names fall back to the general steps with no maker screen`() {
        for (guide in listOf(
            OemBackgroundGuide.forDevice("Google", "google"),
            OemBackgroundGuide.forDevice(null, null),
            OemBackgroundGuide.forDevice("", "  "),
        )) {
            assertThat(guide.maker).isEqualTo(Maker.OTHER)
            assertThat(guide.stepsRes).isEqualTo(R.string.background_help_steps_other)
            assertThat(guide.settingsScreens).isEmpty()
        }
    }
}
