package com.iww.module.hook.loader

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import java.lang.ref.WeakReference

class DexFinderDialog(context: Context) {

    companion object {
        private const val TAG = "Iww-Xposed"
        private const val WIDTH_RATIO = 0.8f
    }

    private val contextRef = WeakReference(context)
    private var dialog: Dialog? = null
    private var progressBar: ProgressBar? = null
    private var progressText: TextView? = null
    private var statusText: TextView? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    
    private var displayProgress = 0
    private var targetProgress = 0
    private var isAnimating = false
    private var isDismissed = false

    private var countdownRunnable: Runnable? = null

    private val progressRunnable = object : Runnable {
        override fun run() {
            if (isDismissed) return
            
            if (displayProgress < targetProgress) {
                displayProgress++
                progressBar?.progress = displayProgress
                progressText?.text = "$displayProgress%"
                mainHandler.postDelayed(this, 15)
            } else {
                isAnimating = false
            }
        }
    }

    fun show() {
        val context = contextRef.get() as? Activity ?: run {
            Log.e(TAG, "Context已回收或不是Activity")
            return
        }
        
        if (context.isFinishing || context.isDestroyed) {
            Log.e(TAG, "Activity已结束")
            return
        }

        try {
            dialog = Dialog(context, android.R.style.Theme_Translucent_NoTitleBar).apply {
                window?.apply {
                    setBackgroundDrawableResource(android.R.color.transparent)
                    setGravity(Gravity.CENTER)
                    val width = (context.resources.displayMetrics.widthPixels * WIDTH_RATIO).toInt()
                    setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
                }
                setContentView(createLoadingView())
                setCancelable(false)
                setCanceledOnTouchOutside(false)
            }
            dialog?.show()
            Log.i(TAG, "✅ 加载弹窗已显示")
        } catch (e: Exception) {
            Log.e(TAG, "显示弹窗失败: ${e.message}")
        }
    }

    private fun createLoadingView(): View {
        val context = contextRef.get() ?: return View(null)
        val scale = context.resources.displayMetrics.density

        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dpToPx(24, scale), dpToPx(24, scale), dpToPx(24, scale), dpToPx(24, scale))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 24f * scale
                setColor(Color.WHITE)
            }
            elevation = 8f * scale

            addView(createTextView("正在加载模块功能", 18f, "#333333", scale, dpToPx(8, scale)))
            
            statusText = createTextView("初始化中...", 14f, "#666666", scale, dpToPx(16, scale))
            addView(statusText)

            progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = 0
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dpToPx(8, scale)
                ).apply { bottomMargin = dpToPx(8, scale) }
            }
            addView(progressBar)

            progressText = createTextView("0%", 14f, "#4CAF50", scale, dpToPx(16, scale))
            addView(progressText)

            addView(createTextView("首次使用需要初始化模块\n请耐心等待，不要关闭微信", 12f, "#999999", scale, 0))
        }
    }

    private fun createTextView(text: String, size: Float, color: String, scale: Float, bottomMargin: Int): TextView {
        val context = contextRef.get() ?: return TextView(null)
        return TextView(context).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(Color.parseColor(color))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { this.bottomMargin = bottomMargin }
        }
    }

    fun updateProgress(progress: Int, status: String = "") {
        if (isDismissed) return
        
        mainHandler.post {
            if (isDismissed) return@post
            
            val newTarget = progress.coerceIn(0, 100)
            if (newTarget > targetProgress) {
                targetProgress = newTarget
                if (!isAnimating) {
                    isAnimating = true
                    mainHandler.post(progressRunnable)
                }
            }
            if (status.isNotEmpty()) {
                statusText?.text = status
            }
        }
    }

    fun updateStatus(status: String) {
        if (isDismissed) return
        mainHandler.post { 
            if (!isDismissed) {
                statusText?.text = status 
            }
        }
    }

    fun showComplete(onRestart: () -> Unit) {
        mainHandler.post {
            if (isDismissed) return@post
            
            mainHandler.removeCallbacks(progressRunnable)
            isAnimating = false
            
            dialog?.setContentView(createCompleteView())
            
            var countdown = 3
            countdownRunnable = object : Runnable {
                override fun run() {
                    if (isDismissed) return
                    
                    countdown--
                    if (countdown > 0) {
                        (dialog?.findViewById(android.R.id.message) as? TextView)?.text = "${countdown}秒后自动重启微信"
                        mainHandler.postDelayed(this, 1000)
                    } else {
                        dismiss()
                        onRestart()
                    }
                }
            }
            mainHandler.postDelayed(countdownRunnable!!, 1000)
        }
    }

    private fun createCompleteView(): View {
        val context = contextRef.get() ?: return View(null)
        val scale = context.resources.displayMetrics.density

        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dpToPx(24, scale), dpToPx(24, scale), dpToPx(24, scale), dpToPx(24, scale))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 24f * scale
                setColor(Color.WHITE)
            }
            elevation = 8f * scale

            addView(ImageView(context).apply {
                setImageResource(android.R.drawable.ic_dialog_info)
                setColorFilter(Color.parseColor("#4CAF50"))
                layoutParams = LinearLayout.LayoutParams(dpToPx(48, scale), dpToPx(48, scale)).apply {
                    bottomMargin = dpToPx(16, scale)
                }
            })

            addView(createTextView("加载完成", 18f, "#333333", scale, dpToPx(8, scale)))
            addView(createTextView("模块功能已加载完成", 14f, "#666666", scale, dpToPx(12, scale)))
            
            addView(TextView(context).apply {
                id = android.R.id.message
                text = "3秒后自动重启微信"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTextColor(Color.parseColor("#4CAF50"))
                gravity = Gravity.CENTER
            })
        }
    }

    fun dismiss() {
        isDismissed = true
        
        mainHandler.removeCallbacks(progressRunnable)
        countdownRunnable?.let { mainHandler.removeCallbacks(it) }
        countdownRunnable = null
        
        mainHandler.post {
            try {
                dialog?.dismiss()
            } catch (_: Exception) {}
            dialog = null
            progressBar = null
            progressText = null
            statusText = null
            Log.i(TAG, "✅ 加载弹窗已关闭")
        }
    }

    fun getActivity(): Activity? = contextRef.get() as? Activity

    private fun dpToPx(dp: Int, scale: Float): Int = (dp * scale + 0.5f).toInt()
}
