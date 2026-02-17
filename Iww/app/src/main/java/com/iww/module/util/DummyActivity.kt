package com.iww.module.util

import android.app.Activity
import android.os.Bundle
import android.util.Log

/**
 * 透明 Activity
 *
 * 这个 Activity 的作用是暴露模块包名，让微信进程可以通过 createPackageContext 访问模块
 * 从而获取模块自身的数据目录，实现卸载模块时自动清除缓存
 *
 * 注意：此 Activity 不需要实际功能，只需在 AndroidManifest.xml 中声明并 exported="true"
 */
class DummyActivity : Activity() {

    companion object {
        private const val TAG = "Iww-Xposed"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "DummyActivity 被创建 - 这是正常的，用于暴露模块包名")
        // 立即 finish，不需要显示任何内容
        finish()
    }
}
