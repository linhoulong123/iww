package com.iww.module.core.constants

object MMVersion {

    const val V_8_0_67 = "8.0.67"
    const val MM_8_0_67 = 3000

    const val V_8_0_66 = "8.0.66"
    const val MM_8_0_66 = 2980

    const val V_8_0_65 = "8.0.65"
    const val MM_8_0_65 = 2960

    const val V_8_0_64 = "8.0.64"
    const val MM_8_0_64 = 2940

    const val V_8_0_63 = "8.0.63"
    const val MM_8_0_63 = 2920

    const val V_8_0_62 = "8.0.62"
    const val MM_8_0_62 = 2900

    const val V_8_0_61 = "8.0.61"
    const val MM_8_0_61 = 2880

    const val V_8_0_60 = "8.0.60"
    const val MM_8_0_60 = 2860

    const val V_8_0_58 = "8.0.58"
    const val MM_8_0_58 = 2840

    const val V_8_0_57 = "8.0.57"
    const val MM_8_0_57 = 2820

    const val V_8_0_56 = "8.0.56"
    const val MM_8_0_56 = 2780

    const val V_8_0_49 = "8.0.49"
    const val MM_8_0_49 = 2600

    fun getMaxSupportedVersionCode(): Int {
        return MM_8_0_67
    }

    fun getMaxSupportedVersion(): String {
        return V_8_0_67
    }

    fun isVersionSupported(versionCode: Int): Boolean {
        return versionCode in MM_8_0_49..MM_8_0_67
    }

    fun getVersionString(versionCode: Int): String {
        return when (versionCode) {
            MM_8_0_67 -> V_8_0_67
            MM_8_0_66 -> V_8_0_66
            MM_8_0_65 -> V_8_0_65
            MM_8_0_64 -> V_8_0_64
            MM_8_0_63 -> V_8_0_63
            MM_8_0_62 -> V_8_0_62
            MM_8_0_61 -> V_8_0_61
            MM_8_0_60 -> V_8_0_60
            MM_8_0_58 -> V_8_0_58
            MM_8_0_57 -> V_8_0_57
            MM_8_0_56 -> V_8_0_56
            MM_8_0_49 -> V_8_0_49
            else -> ""
        }
    }

    fun getAllSupportedVersions(): List<Int> {
        return listOf(
            MM_8_0_49, MM_8_0_56, MM_8_0_57, MM_8_0_58,
            MM_8_0_60, MM_8_0_61, MM_8_0_62, MM_8_0_63,
            MM_8_0_64, MM_8_0_65, MM_8_0_66, MM_8_0_67
        )
    }
}
