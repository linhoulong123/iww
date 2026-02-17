package com.iww.module.xposed

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.iww.module.core.config.ConfigManager
import com.iww.module.core.config.RuntimeConfig
import com.iww.module.core.constants.Constants
import com.iww.module.core.util.LogUtil
import com.iww.module.dexkit.DexKit
import com.iww.module.feature.redpacket.RedPacketManager
import com.iww.module.hook.HookRegistry
import com.iww.module.hook.loader.HookItemLoader
import com.iww.module.util.SettingsInjector
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class XposedEntry : IXposedHookLoadPackage, IXposedHookZygoteInit {

    companion object {
        private const val TAG = "Iww-Xposed"
        private const val MODULE_NAME = "Iww"
        private const val MODULE_VERSION = "1.0.0"
    }

    private var isInitialized = false
    private var classLoaderRef: ClassLoader? = null
    private val initSteps = mutableMapOf<String, InitStep>()
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    data class InitStep(
        val name: String,
        var status: StepStatus = StepStatus.PENDING,
        var message: String = "",
        var duration: Long = 0
    )

    enum class StepStatus {
        PENDING, RUNNING, SUCCESS, FAILED, SKIPPED
    }

    override fun initZygote(sparam: IXposedHookZygoteInit.StartupParam?) {
        Log.i(TAG, "[$MODULE_NAME v$MODULE_VERSION] Zygote 初始化")
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam?) {
        if (lpparam == null) return

        val packageName = lpparam.packageName
        val processName = lpparam.processName
        val classLoader = lpparam.classLoader

        if (packageName != Constants.PACKAGE_NAME_WECHAT) {
            return
        }

        if (processName != Constants.PACKAGE_NAME_WECHAT) {
            Log.d(TAG, "跳过非主进程: $processName")
            return
        }

        if (isInitialized) {
            Log.w(TAG, "模块已初始化，跳过重复加载")
            return
        }

        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "  $MODULE_NAME v$MODULE_VERSION 开始加载")
        Log.i(TAG, "  微信: $packageName | 进程: $processName")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")

        classLoaderRef = classLoader

        val startTime = System.currentTimeMillis()

        runCatching {
            initBaseConfig(packageName)
            initHookRegistry()
            hookLauncherUIEarly(classLoader)
            initDexKit(classLoader, packageName)
            initHookItemLoader(classLoader, packageName)
            initApplicationHook(classLoader)
        }.onFailure { e ->
            Log.e(TAG, "模块初始化失败: ${e.message}", e)
        }

        val totalTime = System.currentTimeMillis() - startTime
        printInitSummary(totalTime)

        isInitialized = true
    }

    private fun initBaseConfig(packageName: String) {
        val step = startStep("基础配置初始化")
        
        try {
            Log.i(TAG, "  → LogUtil 初始化...")
            LogUtil.init(packageName)
            
            Log.i(TAG, "  → ConfigManager 初始化...")
            ConfigManager.init(packageName)
            
            Log.i(TAG, "  → RuntimeConfig 初始化...")
            RuntimeConfig.reset()
            
            completeStep(step, true)
        } catch (e: Exception) {
            completeStep(step, false, e.message ?: "未知错误")
            throw e
        }
    }

    private fun initHookRegistry() {
        val step = startStep("Hook 注册中心初始化")
        
        try {
            Log.i(TAG, "  → HookRegistry 初始化...")
            HookRegistry.init()
            
            Log.i(TAG, "  → 注册预定义 Hook 项...")
            HookRegistry.registerAllToLoader()
            
            val stats = HookRegistry.getStats()
            Log.i(TAG, "  → 已注册 ${stats.totalHooks} 个 Hook 项")
            completeStep(step, true)
        } catch (e: Exception) {
            completeStep(step, false, e.message ?: "未知错误")
            throw e
        }
    }

    private fun hookLauncherUIEarly(classLoader: ClassLoader) {
        val step = startStep("LauncherUI Hook 设置")
        
        XposedHelpers.findAndHookMethod(
            "android.app.Activity",
            classLoader,
            "onCreate",
            Bundle::class.java,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as Activity
                    val activityName = activity.javaClass.name
                    if (activityName.contains("LauncherUI") || activityName.contains("Welcome") || activityName.contains("Splash")) {
                        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                        Log.i(TAG, "  Activity.onCreate: $activityName")
                        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    }
                    if (activityName.contains("LauncherUI")) {
                        RuntimeConfig.setLauncherUIActivity(activity)
                    }
                }
            }
        )
        
        try {
            XposedHelpers.findAndHookMethod(
                "com.tencent.mm.ui.LauncherUI",
                classLoader,
                "onCreate",
                Bundle::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as Activity
                        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                        Log.i(TAG, "  LauncherUI.onCreate 触发")
                        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                        RuntimeConfig.setLauncherUIActivity(activity)
                    }
                }
            )
            
            XposedHelpers.findAndHookMethod(
                "com.tencent.mm.ui.LauncherUI",
                classLoader,
                "onDestroy",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        RuntimeConfig.setLauncherUIActivity(null)
                        Log.d(TAG, "LauncherUI Activity 已清除")
                    }
                }
            )
            
            Log.i(TAG, "  ✅ LauncherUI Hook 设置完成")
            completeStep(step, true)
        } catch (e: Throwable) {
            Log.e(TAG, "LauncherUI Hook 失败: ${e.message}")
            completeStep(step, false, e.message ?: "未知错误")
        }
    }

    private fun initDexKit(classLoader: ClassLoader, packageName: String) {
        val step = startStep("DexKit 初始化")
        
        try {
            Log.i(TAG, "  → 加载 DexKit Native 库...")
            DexKit.init(classLoader, packageName)
            
            Log.i(TAG, "  → 后台初始化 DexKitBridge...")
            DexKit.initBridgeAsync { bridge ->
                if (bridge != null) {
                    Log.i(TAG, "  ✅ DexKitBridge 后台初始化完成")
                    onDexKitBridgeReady(classLoader)
                } else {
                    Log.w(TAG, "  ⚠️ DexKitBridge 初始化失败")
                }
            }
            
            completeStep(step, true, "Bridge 后台加载中")
        } catch (e: Exception) {
            completeStep(step, false, e.message ?: "未知错误")
            Log.w(TAG, "DexKit 初始化失败，部分功能可能不可用")
        }
    }

    private fun onDexKitBridgeReady(classLoader: ClassLoader) {
        Log.i(TAG, "")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "  DexKitBridge 准备就绪")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        
        try {
            Log.i(TAG, "→ 初始化功能模块...")
            RedPacketManager.getInstance().init(classLoader)
            Log.i(TAG, "✅ 功能模块初始化完成")
        } catch (e: Exception) {
            Log.e(TAG, "功能模块初始化失败: ${e.message}")
        }
    }

    private fun initHookItemLoader(classLoader: ClassLoader, packageName: String) {
        val step = startStep("Hook 扫描与加载")
        
        try {
            val wechatVersion = getWeChatVersion(packageName)
            Log.i(TAG, "  → 微信版本: $wechatVersion")

            Log.i(TAG, "  → 检查缓存状态...")
            val cacheStatus = HookItemLoader.checkCacheStatus(packageName, wechatVersion)
            
            HookItemLoader.setOnLoadingCompleteCallback {
                initSettingsInjector(classLoader)
            }
            
            when (cacheStatus) {
                HookItemLoader.CacheStatus.VALID -> {
                    Log.i(TAG, "  → 缓存有效，直接加载...")
                    HookItemLoader.loadFromCache(classLoader)
                    initSettingsInjector(classLoader)
                    completeStep(step, true, "从缓存加载")
                }
                HookItemLoader.CacheStatus.EXPIRED, HookItemLoader.CacheStatus.NOT_EXIST -> {
                    Log.i(TAG, "  → 缓存无效，等待 Bridge 后扫描...")
                    HookItemLoader.scheduleScanAfterBridgeReady(classLoader, wechatVersion)
                    completeStep(step, true, "等待 Bridge")
                }
            }
        } catch (e: Exception) {
            completeStep(step, false, e.message ?: "未知错误")
            Log.w(TAG, "Hook 扫描失败: ${e.message}")
        }
    }

    private fun initSettingsInjector(classLoader: ClassLoader) {
        Log.i(TAG, "")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "  初始化设置注入器")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        
        try {
            SettingsInjector.init(classLoader)
            
            if (DexKit.isBridgeReady()) {
                val bridge = DexKit.getBridge()
                if (bridge != null) {
                    SettingsInjector.findMethodsWithDexKit(bridge, classLoader)
                    Log.i(TAG, "✅ 设置注入器初始化完成 (同步)")
                }
            } else {
                DexKit.initBridgeAsync { bridge ->
                    if (bridge != null) {
                        SettingsInjector.findMethodsWithDexKit(bridge, classLoader)
                        Log.i(TAG, "✅ 设置注入器初始化完成 (异步)")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "设置注入器初始化失败: ${e.message}")
        }
    }

    private fun initApplicationHook(classLoader: ClassLoader) {
        val step = startStep("Application Hook 设置")
        
        try {
            Log.i(TAG, "  → Hook Application.onCreate...")
            
            XposedHelpers.findAndHookMethod(
                Application::class.java,
                "onCreate",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        onApplicationCreated(param.thisObject as Application, classLoader)
                    }
                }
            )
            
            completeStep(step, true)
        } catch (e: Exception) {
            completeStep(step, false, e.message ?: "未知错误")
            throw e
        }
    }

    private fun onApplicationCreated(application: Application, classLoader: ClassLoader) {
        val context = application.applicationContext
        
        Log.i(TAG, "")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "  Application.onCreate 触发")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        
        RuntimeConfig.setApplicationContext(context)
        
        LogUtil.ensureCrashHandler()
        Log.i(TAG, "  → 崩溃处理器状态: ${Thread.getDefaultUncaughtExceptionHandler()?.javaClass?.name}")
    }

    private fun findLauncherUIClass(classLoader: ClassLoader): Class<*>? {
        try {
            return XposedHelpers.findClass("com.tencent.mm.ui.LauncherUI", classLoader)
        } catch (e: Exception) {
            Log.d(TAG, "直接查找失败: ${e.message}")
        }
        return null
    }

    private fun getWeChatVersion(packageName: String): String {
        return try {
            val app = XposedHelpers.callStaticMethod(
                Class.forName("android.app.ActivityThread"),
                "currentApplication"
            ) as? android.content.Context
            val pm = app?.packageManager
            val pi = pm?.getPackageInfo(packageName, 0)
            "${pi?.versionName ?: "unknown"}_${pi?.versionCode ?: 0}"
        } catch (e: Exception) {
            "unknown"
        }
    }

    private fun startStep(name: String): InitStep {
        val step = InitStep(name, StepStatus.RUNNING)
        initSteps[name] = step
        
        Log.i(TAG, "")
        Log.i(TAG, "[$name]")
        
        return step
    }

    private fun completeStep(step: InitStep, success: Boolean, message: String = "") {
        step.status = if (success) StepStatus.SUCCESS else StepStatus.FAILED
        step.message = message
        
        val icon = if (success) "✅" else "❌"
        val msg = if (message.isNotEmpty()) " - $message" else ""
        Log.i(TAG, "  $icon ${step.name}$msg")
    }

    private fun printInitSummary(totalTime: Long) {
        Log.i(TAG, "")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "  初始化完成摘要")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        
        val successCount = initSteps.values.count { it.status == StepStatus.SUCCESS }
        val failedCount = initSteps.values.count { it.status == StepStatus.FAILED }
        val skippedCount = initSteps.values.count { it.status == StepStatus.SKIPPED }
        
        initSteps.values.forEach { step ->
            val statusIcon = when (step.status) {
                StepStatus.SUCCESS -> "✅"
                StepStatus.FAILED -> "❌"
                StepStatus.SKIPPED -> "⏭️"
                else -> "⏳"
            }
            val msg = if (step.message.isNotEmpty()) " (${step.message})" else ""
            Log.i(TAG, "  $statusIcon ${step.name}$msg")
        }
        
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "  成功: $successCount | 失败: $failedCount | 跳过: $skippedCount | 耗时: ${totalTime}ms")
        Log.i(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.i(TAG, "")
    }
}
