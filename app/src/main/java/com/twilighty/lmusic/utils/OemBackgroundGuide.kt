package com.twilighty.lmusic.utils

import androidx.annotation.StringRes
import com.twilighty.lmusic.R

/**
 * Where a phone maker's own battery manager hides the switches that let a music app keep
 * playing in the background. Android's "battery optimisation" exemption does not cover these.
 *
 * [settingsScreens] are (package, activity) pairs of the maker's settings screen, tried in order.
 * They are undocumented and change between system versions, so opening one may fail; the caller
 * must fall back to LMusic's own app info page.
 */
data class OemBackgroundGuide(
    val maker: Maker,
    @param:StringRes val stepsRes: Int,
    val settingsScreens: List<Pair<String, String>>,
) {
    enum class Maker { XIAOMI, OPPO_FAMILY, VIVO, SAMSUNG, HUAWEI_HONOR, OTHER }

    companion object {
        /** Picks the guide from `Build.MANUFACTURER` and `Build.BRAND` (case and spaces ignored). */
        fun forDevice(manufacturer: String?, brand: String?): OemBackgroundGuide {
            val names = setOf(manufacturer.normalised(), brand.normalised())
            return when {
                names.any { it in XIAOMI_NAMES } -> OemBackgroundGuide(
                    Maker.XIAOMI,
                    R.string.background_help_steps_xiaomi,
                    listOf(
                        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
                    ),
                )
                names.any { it in OPPO_FAMILY_NAMES } -> OemBackgroundGuide(
                    Maker.OPPO_FAMILY,
                    R.string.background_help_steps_oppo,
                    listOf(
                        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                        "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
                        "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
                    ),
                )
                names.any { it in VIVO_NAMES } -> OemBackgroundGuide(
                    Maker.VIVO,
                    R.string.background_help_steps_vivo,
                    listOf(
                        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
                        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
                    ),
                )
                "samsung" in names -> OemBackgroundGuide(
                    Maker.SAMSUNG,
                    R.string.background_help_steps_samsung,
                    listOf(
                        "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
                    ),
                )
                names.any { it in HUAWEI_HONOR_NAMES } -> OemBackgroundGuide(
                    Maker.HUAWEI_HONOR,
                    R.string.background_help_steps_huawei,
                    listOf(
                        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                        "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                    ),
                )
                else -> OemBackgroundGuide(Maker.OTHER, R.string.background_help_steps_other, emptyList())
            }
        }

        private fun String?.normalised(): String = this?.trim()?.lowercase().orEmpty()

        private val XIAOMI_NAMES = setOf("xiaomi", "redmi", "poco")
        private val OPPO_FAMILY_NAMES = setOf("oppo", "realme", "oneplus")
        private val VIVO_NAMES = setOf("vivo", "iqoo")
        private val HUAWEI_HONOR_NAMES = setOf("huawei", "honor")
    }
}
