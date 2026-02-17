package com.iww.module.dexkit

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.iww.module.core.config.ConfigManager
import com.iww.module.core.constants.Constants
import com.iww.module.dexkit.cache.DexCache
import com.iww.module.dexkit.model.DexClassInfo
import com.iww.module.dexkit.search.ClassSearcher
import com.iww.module.dexkit.search.MethodSearcher
import org.luckypray.dexkit.DexKitBridge
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

object DexKit {

    private const val TAG = "Iww-Xposed"

    private var isInitialized = false
    private var isBridgeInitializing = AtomicBoolean(false)
    private lateinit var classLoader: ClassLoader
    private var packageName: String = ""

    private var dexKitBridge: DexKitBridge? = null
    private val pendingCallbacks = mutableListOf<(DexKitBridge?) -> Unit>()
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val classSearcher by lazy { ClassSearcher(classLoader) }
    private val methodSearcher by lazy { MethodSearcher(classLoader) }

    fun init(classLoader: ClassLoader, packageName: String = "") {
        if (isInitialized) {
            Log.w(TAG, "DexKit 已经初始化，跳过")
            return
        }

        this.classLoader = classLoader
        this.packageName = packageName

        Log.i(TAG, "→ 加载 DexKit Native 库...")
        loadDexKitNativeLibrary()

        DexCache.init()

        loadCachedClasses()

        isInitialized = true
        Log.i(TAG, "✅ DexKit 初始化完成 (Bridge 延迟加载)")
    }

    private fun loadDexKitNativeLibrary() {
        try {
            System.loadLibrary("dexkit")
            Log.i(TAG, "✅ DexKit Native 库加载成功")
        } catch (e: UnsatisfiedLinkError) {
            Log.w(TAG, "⚠️ 无法加载 dexkit 库: ${e.message}")
        } catch (e: Throwable) {
            Log.e(TAG, "❌ 加载 DexKit Native 库失败: ${e.message}")
        }
    }

    fun getBridge(): DexKitBridge? {
        checkInitialized()
        
        if (dexKitBridge != null) {
            return dexKitBridge
        }

        if (isBridgeInitializing.get()) {
            Log.d(TAG, "DexKitBridge 正在初始化中...")
            return null
        }

        return recreateBridge()
    }
    
    private fun recreateBridge(): DexKitBridge? {
        if (isBridgeInitializing.getAndSet(true)) {
            return null
        }
        
        return try {
            val apkPath = getApkPath()
            if (apkPath != null) {
                dexKitBridge = DexKitBridge.create(apkPath)
                Log.d(TAG, "♻️ DexKitBridge 已重建")
                dexKitBridge
            } else {
                null
            }
        } catch (e: Throwable) {
            Log.e(TAG, "❌ DexKitBridge 重建失败: ${e.message}")
            null
        } finally {
            isBridgeInitializing.set(false)
        }
    }

    fun initBridgeAsync(callback: ((DexKitBridge?) -> Unit)? = null) {
        if (dexKitBridge != null) {
            callback?.invoke(dexKitBridge)
            return
        }

        if (callback != null) {
            pendingCallbacks.add(callback)
        }

        if (isBridgeInitializing.getAndSet(true)) {
            Log.d(TAG, "DexKitBridge 正在初始化中，回调已加入队列")
            return
        }

        Thread {
            try {
                Log.i(TAG, "→ 后台初始化 DexKitBridge...")
                
                val apkPath = getApkPath()
                if (apkPath == null) {
                    Log.w(TAG, "⚠️ 无法获取 APK 路径")
                    isBridgeInitializing.set(false)
                    notifyCallbacks(null)
                    return@Thread
                }

                val apkFile = File(apkPath)
                if (!apkFile.exists()) {
                    Log.w(TAG, "⚠️ APK 文件不存在: $apkPath")
                    isBridgeInitializing.set(false)
                    notifyCallbacks(null)
                    return@Thread
                }

                Log.i(TAG, "→ 创建 DexKitBridge: $apkPath")
                dexKitBridge = DexKitBridge.create(apkPath)

                if (dexKitBridge != null) {
                    Log.i(TAG, "✅ DexKitBridge 初始化成功")
                } else {
                    Log.w(TAG, "⚠️ DexKitBridge 创建返回 null")
                }

                notifyCallbacks(dexKitBridge)
            } catch (e: Throwable) {
                Log.e(TAG, "❌ DexKitBridge 初始化失败: ${e.message}", e)
                notifyCallbacks(null)
            } finally {
                isBridgeInitializing.set(false)
            }
        }.start()
    }

    private fun notifyCallbacks(bridge: DexKitBridge?) {
        val callbacks = pendingCallbacks.toList()
        pendingCallbacks.clear()
        mainHandler.post {
            callbacks.forEach { callback ->
                try {
                    callback(bridge)
                } catch (e: Throwable) {
                    Log.e(TAG, "回调执行失败: ${e.message}")
                }
            }
        }
    }

    fun initBridgeSync(): DexKitBridge? {
        if (dexKitBridge != null) {
            return dexKitBridge
        }

        try {
            Log.i(TAG, "→ 同步初始化 DexKitBridge...")
            
            val apkPath = getApkPath()
            if (apkPath == null) {
                Log.w(TAG, "⚠️ 无法获取 APK 路径")
                return null
            }

            val apkFile = File(apkPath)
            if (!apkFile.exists()) {
                Log.w(TAG, "⚠️ APK 文件不存在: $apkPath")
                return null
            }

            dexKitBridge = DexKitBridge.create(apkPath)

            if (dexKitBridge != null) {
                Log.i(TAG, "✅ DexKitBridge 初始化成功")
            }

            return dexKitBridge
        } catch (e: Throwable) {
            Log.e(TAG, "❌ DexKitBridge 初始化失败: ${e.message}", e)
            return null
        }
    }

    private fun getApkPath(): String? {
        var apkPath = getApkPathFromClassLoader()
        if (apkPath == null) {
            apkPath = getApkPathFromPackage()
        }
        return apkPath
    }

    private fun getApkPathFromClassLoader(): String? {
        return try {
            val activityThreadClass = classLoader.loadClass("android.app.ActivityThread")
            val currentActivityThread = activityThreadClass
                .getMethod("currentActivityThread")
                .invoke(null)

            val packagesField = activityThreadClass.getDeclaredField("mPackages")
            packagesField.isAccessible = true
            val packages = packagesField.get(currentActivityThread) as? Map<*, *>

            val targetEntry = packages?.entries?.firstOrNull { entry ->
                entry.key.toString() == packageName
            }

            if (targetEntry != null) {
                val weakRef = targetEntry.value
                val loadedApk = weakRef?.javaClass?.getMethod("get")?.invoke(weakRef)

                if (loadedApk != null) {
                    val resDirField = loadedApk.javaClass.getDeclaredField("mResDir")
                    resDirField.isAccessible = true
                    resDirField.get(loadedApk) as? String
                } else {
                    null
                }
            } else {
                null
            }
        } catch (e: Throwable) {
            Log.w(TAG, "⚠️ 从 ClassLoader 获取 APK 路径失败: ${e.message}")
            null
        }
    }

    private fun getApkPathFromPackage(): String? {
        return try {
            val possiblePaths = listOf(
                "/data/app/${packageName}-1/base.apk",
                "/data/app/${packageName}-2/base.apk",
                "/data/app/${packageName}-3/base.apk",
                "/data/app/${packageName}-4/base.apk",
                "/data/app/${packageName}-5/base.apk"
            )

            for (path in possiblePaths) {
                val file = File(path)
                if (file.exists()) {
                    return path
                }
            }

            val appDir = File("/data/app")
            if (appDir.exists() && appDir.isDirectory) {
                val dirs = appDir.listFiles()?.filter { file ->
                    file.isDirectory && file.name.startsWith(packageName)
                }

                dirs?.forEach { dir ->
                    val baseApk = File(dir, "base.apk")
                    if (baseApk.exists()) {
                        return baseApk.absolutePath
                    }
                }
            }

            null
        } catch (e: Throwable) {
            Log.w(TAG, "⚠️ 从包信息获取 APK 路径失败: ${e.message}")
            null
        }
    }

    private fun loadCachedClasses() {
        val cachedClasses = ConfigManager.getAllClasses()
        if (cachedClasses.isEmpty()) {
            return
        }

        Log.i(TAG, "→ 加载 ${cachedClasses.size} 个缓存类...")

        var loadedCount = 0
        cachedClasses.forEach { (key, className) ->
            try {
                val clazz = classLoader.loadClass(className)
                DexCache.putClass(className, clazz)
                loadedCount++
            } catch (_: ClassNotFoundException) {}
        }

        Log.i(TAG, "→ 成功加载 $loadedCount/${cachedClasses.size} 个类")
    }

    fun findClass(className: String, key: String = className): Class<*>? {
        checkInitialized()

        DexCache.getClass(className)?.let { return it }

        ConfigManager.getClass(key)?.let { cachedClassName ->
            if (cachedClassName == className) {
                try {
                    val clazz = classLoader.loadClass(cachedClassName)
                    DexCache.putClass(className, clazz)
                    return clazz
                } catch (_: ClassNotFoundException) {}
            }
        }

        return try {
            classLoader.loadClass(className).also {
                DexCache.putClass(className, it)
                ConfigManager.saveClass(key, className)
            }
        } catch (e: ClassNotFoundException) {
            null
        }
    }

    fun searchClasses(config: ClassSearchConfig.() -> Unit): List<DexClassInfo> {
        checkInitialized()
        val searchConfig = ClassSearchConfig().apply(config)
        return classSearcher.search(searchConfig)
    }

    private fun checkInitialized() {
        if (!isInitialized) {
            throw IllegalStateException("DexKit 未初始化，请先调用 DexKit.init()")
        }
    }

    fun isBridgeReady(): Boolean = dexKitBridge != null

    fun cleanup() {
        dexKitBridge?.let {
            try {
                it.close()
            } catch (_: Throwable) {}
            dexKitBridge = null
        }
        DexCache.clear()
        isInitialized = false
    }
}

class ClassSearchConfig {
    var packageName: String = ""
    var exactName: String = ""
    var nameContains: String = ""
    var nameStartsWith: String = ""
    var nameEndsWith: String = ""
    var superClass: String = ""
    var interfaces: List<String> = emptyList()
    var annotations: List<String> = emptyList()
}

class MethodSearchConfig {
    var className: String = ""
    var methodName: String = ""
    var exactName: String = ""
    var nameContains: String = ""
    var returnType: String = ""
    var paramTypes: List<String> = emptyList()
    var isStatic: Boolean? = null
    var isPublic: Boolean? = null
    var isPrivate: Boolean? = null
    var modifiers: Int = 0
    var annotations: List<String> = emptyList()
}
