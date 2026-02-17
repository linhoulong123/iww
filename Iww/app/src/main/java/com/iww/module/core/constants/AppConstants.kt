package com.iww.module.core.constants

import com.iww.module.R

object AppConstants {
    data class AppInfo(
        val appName: String,
        val versionTextViewId: Int,
        val restartCardViewId: Int
    )

    object AppList {
        val AppLists = mapOf(
            "com.tencent.mm" to AppInfo("微信", R.id.tv_wechat_version, R.id.card_wechat),
            "com.ss.android.ugc.aweme" to AppInfo("抖音", R.id.tv_douyin_version, R.id.card_douyin)
        )
    }
}
