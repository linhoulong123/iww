package com.iww.module.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.LinearGradient
import android.graphics.Shader
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.iww.module.R
import androidx.core.graphics.toColorInt
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.Volley
import org.json.JSONObject
import com.android.volley.toolbox.JsonObjectRequest
import com.android.volley.VolleyError
import android.view.View
import androidx.core.view.WindowCompat
import android.view.ViewGroup
import android.graphics.Color
import java.io.File
import android.widget.ImageView
import androidx.appcompat.app.AlertDialog
import androidx.cardview.widget.CardView
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import com.iww.module.core.constants.AppConstants
import com.iww.module.core.constants.Constants

class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "MainActivity"
    }

    private lateinit var tvRandomQuote: TextView
    private lateinit var requestQueue: RequestQueue

    private var gradientAnimator: ValueAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContentView(R.layout.activity_main)

        Log.d(TAG, "onCreate: Activity 创建")

        // 初始化模块数据目录权限，让微信进程可以访问
        setupDataDirectoryPermissions()

        setupVersion()

        // 设置WindowInsets监听器
        setupWindowInsets()

        setupQrCodeButton()

        checkAllAppVersions()  // 检测应用版本

        setupRestartButtons()  // 设置重启按钮

    }

    private fun setupWindowInsets() {


        // 使用WindowCompat设置
        WindowCompat.setDecorFitsSystemWindows(window, false)


        // 监听Insets变化并应用
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())

            // 为根布局设置内边距
            view.updatePadding(
                left = insets.left,
                right = insets.right,
                bottom = 0
            )

            // 为底栏添加额外的底部内边距
            findViewById<View>(R.id.bottom_layout).updateLayoutParams<ViewGroup.MarginLayoutParams> {
            }

            windowInsets
        }

        tvRandomQuote = findViewById(R.id.tv_random_quote)

        requestQueue = Volley.newRequestQueue(this)

        try {
            fetchQuoteFromAPI()

            displayRandomQuote()

        } catch (e: Throwable) {
            Log.e(TAG, "onCreate中发生错误", e)
            Toast.makeText(this, "初始化失败: ${e.message}", Toast.LENGTH_LONG).show()
        }

    }

    private fun setupVersion() {
        try {
            val tvVersion: TextView? = findViewById(R.id.tv_version)
            if (tvVersion != null) {
                val versionInfo = packageManager.getPackageInfo(packageName, 0)
                tvVersion.text = "v${versionInfo.versionName}"
            }
        } catch (e: Exception) {
            // 静默处理，不影响名言显示
        }
    }

    private fun fetchQuoteFromAPI() {
        val url = "https://v1.hitokoto.cn/"

        val jsonObjectRequest = JsonObjectRequest(
            Request.Method.GET,
            url,
            null as JSONObject?,
            { response ->
                try {

                    val prefs = getSharedPreferences("quotes", MODE_PRIVATE)
                    prefs.edit().putString("cached_quote", response.toString()).apply()

                    // v1.hitokoto.cn 直接获取 hitokoto 字段（无 code 字段）
                    var hitokoto = response.getString("hitokoto")

                    // 限制文字长度（防止API返回过长文本）
                    val maxLength = 20  // 最大20个字符
                    if (hitokoto.length > maxLength) {
                        hitokoto = hitokoto.take(maxLength) + "..."
                    }

                    // 显示名言
                    val displayText = hitokoto

                    tvRandomQuote.text = displayText

                    // 启动渐变动画
                    startGradientAnimation()
                } catch (e: Exception) {
                    e.printStackTrace()
                    Toast.makeText(this, "解析失败，使用本地名言", Toast.LENGTH_SHORT).show()
                    displayRandomQuote()
                }
            },

            { _: VolleyError ->
                // 网络请求失败，切换到本地
                Toast.makeText(this, "网络连接失败，使用本地名言", Toast.LENGTH_SHORT).show()
                displayRandomQuote()
            }
        )

        // 将请求添加到队列
        requestQueue.add(jsonObjectRequest)
    }



    private fun displayRandomQuote() {
        // 名言数组
        val quotes = arrayOf(
            "撒下勤奋的种子,收获金色的果实",
            "我自信,故我成功,我行,我一定能行",
            "只有登上山顶,才能看到那边的风光",
            "为了开一次花,它付出了比别的树种更长久的努力",
            "隔岸无旧情，姑苏有钟声",
            "谎言从不伤人，真相才是快刀",
            "因为你喜欢海，所以我一直浪",
            "年年今日，灯明如昼。原火不灭，愿人依旧",
            "我之所以想变强，是为了活得轻松写意"
        )

        // 随机选择一句
        val randomIndex = (Math.random() * quotes.size).toInt()
        val randomQuote = quotes[randomIndex]

        // 显示名言
        tvRandomQuote.text = randomQuote

        // 设置动态渐变彩色效果
        startGradientAnimation()
    }


    private fun startGradientAnimation() {
        // 使用更多颜色，确保同时显示6种以上颜色
        // 颜色序列：红 → 橙 → 黄 → 绿 → 蓝 → 靛 → 紫 → 粉 → 红（形成循环）
        val colors = intArrayOf(
            "#FF0000".toColorInt(),  // 纯红色
            "#FF7F00".toColorInt(),  // 橙色
            "#FFFF00".toColorInt(),  // 黄色
            "#00FF00".toColorInt(),  // 绿色
            "#0000FF".toColorInt(),  // 蓝色
            "#4B0082".toColorInt(),  // 靛蓝色
            "#9400D3".toColorInt(),  // 紫色
            "#FF00FF".toColorInt(),  // 粉红色
            "#FF0000".toColorInt() // 回到红色，形成循环
        )


        gradientAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 5000L          // 5秒完成一个周期
            repeatCount = ValueAnimator.INFINITE  // 无限循环
            repeatMode = ValueAnimator.RESTART     // 重新开始

            addUpdateListener { animation ->
                val value = animation.animatedValue as Float
                updateGradient(value, colors)
            }

            start()
        }
    }

    // 确保在UI线程中更新
    private fun updateGradient(value: Float, colors: IntArray) {
        val textWidth = tvRandomQuote.width

        // 确保 TextView 已测量
        if (textWidth <= 0) return

        // 计算偏移量
        val offset = value * (textWidth * 4)

        // 创建线性渐变
        // ⚠️ 关键修正：参数类型必须匹配

        val gradient = LinearGradient(
            -offset, 0f,
            textWidth * 2 - offset, 0f,
            colors,
            null,  // ✅ 传 null 表示不指定位置，自动均匀分布
            Shader.TileMode.REPEAT
        )

        // 应用渐变
        tvRandomQuote.paint.shader = gradient
        tvRandomQuote.invalidate()
    }

    private fun setupQrCodeButton() {
        val cardQrCode: CardView = findViewById(R.id.card_qr_code)
        cardQrCode.setOnClickListener {
            showQrCodeDialog()
        }
    }

    private fun showQrCodeDialog() {
        val dialog = AlertDialog.Builder(this)
        dialog.setTitle("谢谢支持")

        // 创建 ImageView 显示二维码
        val imageView = ImageView(this)
        imageView.setImageResource(R.drawable.qr_code)  // 确保你有这个图片
        imageView.setPadding(50, 50, 50, 50)
        imageView.adjustViewBounds = true

        dialog.setView(imageView)
        dialog.setPositiveButton("关闭", null)

        dialog.show()
    }

    private fun checkAllAppVersions() {
        for ((packageName, appInfo) in AppConstants.AppList.AppLists) {
            val (appName, textViewId, _) = appInfo
            updateVersionText(packageName, textViewId)
        }
    }

    private fun updateVersionText(packageName: String, textViewId: Int) {
        val tvVersion: TextView = findViewById(textViewId)

        try {
            val packageInfo = packageManager.getPackageInfo(packageName, 0)
            val versionName = packageInfo.versionName

            tvVersion.text = "v$versionName"
            tvVersion.setTextColor(Color.parseColor("#9E9E9E"))  // 绿色表示已安装

            Log.d("VersionCheck", "$packageName: v$versionName")

        } catch (e: PackageManager.NameNotFoundException) {
            tvVersion.text = "未安装"
            tvVersion.setTextColor(Color.parseColor("#F44336"))  // 红色表示未安装

            Log.d("VersionCheck", "$packageName: 未安装")
        }
    }

    object AppRestartHelper {

        /**
         * 关闭指定应用的所有进程
         */
        @SuppressLint("ServiceCast")
        fun killApp(context: Context, packageName: String): Boolean {
            try {
                val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

                // 方法1: 结束后台进程（需要权限）
                activityManager.killBackgroundProcesses(packageName)

                // 方法2: 获取所有进程ID并杀死（需要root或权限）
                val processes = activityManager.runningAppProcesses
                for (processInfo in processes) {
                    if (processInfo.processName.contains(packageName)) {
                        android.os.Process.killProcess(processInfo.pid)
                    }
                }

                return true
            } catch (e: Exception) {
                e.printStackTrace()
                return false
            }
        }

        /**
         * 重启指定应用
         */
        fun restartApp(context: Context, packageName: String): Boolean {
            try {
                val packageManager = context.packageManager
                val intent = packageManager.getLaunchIntentForPackage(packageName)

                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    return true
                }
                return false
            } catch (e: Exception) {
                e.printStackTrace()
                return false
            }
        }

        /**
         * 关闭进程后重启
         */
        fun killAndRestart(context: Context, packageName: String) {
            // 先关闭
            killApp(context, packageName)

            // 延迟重启（等待进程完全关闭）
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                restartApp(context, packageName)
            }, 500)
        }
    }


    private fun setupRestartButtons() {
        // 微信重启按钮
        findViewById<TextView>(R.id.card_wechat)?.setOnClickListener {
            showRestartDialog(Constants.PACKAGE_NAME_WECHAT, "微信")
        }

        // 抖音重启按钮
        findViewById<TextView>(R.id.card_douyin)?.setOnClickListener {
            showRestartDialog("com.ss.android.ugc.aweme", "抖音")
        }

        // 快手重启按钮
        //findViewById<TextView>(R.id.btn_restart_kuaishou)?.setOnClickListener {
           //showRestartDialog("com.smile.gifgame", "快手")
        //}
    }

    private fun showRestartDialog(packageName: String, appName: String) {
        AlertDialog.Builder(this)
            .setTitle(appName)
            .setMessage("是否继续重启")
            .setPositiveButton("重启应用") { _, _ ->
                MainActivity.AppRestartHelper.killAndRestart(this, packageName)
            }

            .setNeutralButton("取消", null)
            .show()
    }

    /**
     * 初始化模块数据目录权限
     * 让微信进程可以访问模块的数据目录
     */
    private fun setupDataDirectoryPermissions() {
        try {
            val dataDir = filesDir.parentFile
            Log.i(TAG, "模块数据目录: ${dataDir?.absolutePath}")

            if (dataDir != null && dataDir.exists()) {
                // 设置数据目录权限为 777，让其他应用可读写
                dataDir.setReadable(true, false)
                dataDir.setWritable(true, false)
                dataDir.setExecutable(true, false)

                // 设置 files 目录权限
                filesDir.setReadable(true, false)
                filesDir.setWritable(true, false)
                filesDir.setExecutable(true, false)

                // 设置 cache 目录权限
                cacheDir.setReadable(true, false)
                cacheDir.setWritable(true, false)
                cacheDir.setExecutable(true, false)

                // 创建并设置 shared_prefs 目录权限
                val sharedPrefsDir = File(dataDir, "shared_prefs")
                if (!sharedPrefsDir.exists()) {
                    sharedPrefsDir.mkdirs()
                }
                sharedPrefsDir.setReadable(true, false)
                sharedPrefsDir.setWritable(true, false)
                sharedPrefsDir.setExecutable(true, false)

                // 创建并设置 iww_config 目录权限
                val configDir = File(filesDir, "config")
                if (!configDir.exists()) {
                    configDir.mkdirs()
                }
                configDir.setReadable(true, false)
                configDir.setWritable(true, false)
                configDir.setExecutable(true, false)

                // 创建并设置 hook_cache 目录权限
                val hookCacheDir = File(cacheDir, "hook_cache")
                if (!hookCacheDir.exists()) {
                    hookCacheDir.mkdirs()
                }
                hookCacheDir.setReadable(true, false)
                hookCacheDir.setWritable(true, false)
                hookCacheDir.setExecutable(true, false)

                val iwwCacheDir = File(filesDir, "iww_cache")
                if (!iwwCacheDir.exists()) {
                    iwwCacheDir.mkdirs()
                }
                iwwCacheDir.setReadable(true, false)
                iwwCacheDir.setWritable(true, false)
                iwwCacheDir.setExecutable(true, false)

                Log.i(TAG, "✅ 模块数据目录权限设置完成")
                Log.i(TAG, "📁 filesDir: ${filesDir.absolutePath}")
                Log.i(TAG, "📁 cacheDir: ${cacheDir.absolutePath}")
                Log.i(TAG, "📁 configDir: ${configDir.absolutePath}")
                Log.i(TAG, "📁 hookCacheDir: ${hookCacheDir.absolutePath}")
                Log.i(TAG, "📁 iwwCacheDir: ${iwwCacheDir.absolutePath}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 设置模块数据目录权限失败: ${e.message}")
            e.printStackTrace()
        }
    }
}

