package com.iww.module.hook.loader

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.iww.module.core.config.ConfigManager
import com.iww.module.core.config.HookDescriptor
import com.iww.module.core.config.HookType
import com.iww.module.core.config.RuntimeConfig
import com.iww.module.dexkit.DexKit
import com.iww.module.hook.HookManager
import com.iww.module.hook.item.HookItem
import org.luckypray.dexkit.DexKitBridge
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

object HookItemLoader {

    private const val TAG = "Iww-Xposed"
    private const val CACHE_VALIDITY_DAYS = 30
    private const val MEMORY_THRESHOLD_MB = 100

    private var currentCacheVersion = ""
    private val isLoading = AtomicBoolean(false)
    private val isInitialized = AtomicBoolean(false)
    private val descriptorCache = ConcurrentHashMap<String, HookDescriptor>()
    private val registeredItems = mutableListOf<HookItem>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var classLoader: ClassLoader? = null
    private var loadingDialog: DexFinderDialog? = null
    private var onLoadingCompleteCallback: (() -> Unit)? = null

    enum class CacheStatus { VALID, EXPIRED, NOT_EXIST }

    fun setOnLoadingCompleteCallback(callback: () -> Unit) {
        onLoadingCompleteCallback = callback
    }

    fun registerHookItem(item: HookItem) = registeredItems.add(item)
    fun registerHookItems(items: List<HookItem>) = registeredItems.addAll(items)
    
    private fun hasEnoughMemory(): Boolean {
        val runtime = Runtime.getRuntime()
        val maxMemory = runtime.maxMemory() / (1024 * 1024)
        val usedMemory = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val freeMemory = maxMemory - usedMemory
        Log.d(TAG, "内存状态: 已用=${usedMemory}MB, 可用=${freeMemory}MB, 最大=${maxMemory}MB")
        return freeMemory >= MEMORY_THRESHOLD_MB
    }

    fun checkCacheStatus(packageName: String, wechatVersion: String): CacheStatus {
        currentCacheVersion = wechatVersion
        Log.i(TAG, "当前微信版本: $currentCacheVersion")

        if (!ConfigManager.hasHookDescriptors()) return CacheStatus.NOT_EXIST

        val cachedVersion = ConfigManager.getCacheVersion()
        if (cachedVersion != currentCacheVersion) return CacheStatus.EXPIRED

        val ageMillis = System.currentTimeMillis() - ConfigManager.getCacheTimestamp()
        if (ageMillis > CACHE_VALIDITY_DAYS * 24 * 60 * 60 * 1000L) return CacheStatus.EXPIRED

        val descriptors = ConfigManager.getHookDescriptors()
        if (descriptors.isEmpty()) return CacheStatus.NOT_EXIST

        Log.i(TAG, "✅ 缓存有效 - 版本: $cachedVersion, ${descriptors.size} 个Hook")
        return CacheStatus.VALID
    }

    fun loadFromCache(classLoader: ClassLoader) {
        if (isInitialized.get()) return
        this.classLoader = classLoader

        RuntimeConfig.setLauncherUIActivityCallback(null)

        try {
            val descriptors = ConfigManager.getHookDescriptors()
            descriptorCache.clear()
            descriptors.forEach { desc -> descriptorCache[desc.id] = desc }
            Log.i(TAG, "📋 从缓存加载了 ${descriptors.size} 个descriptor")
            loadAllEnabledModules()
            isInitialized.set(true)
        } catch (e: Exception) {
            Log.e(TAG, "从缓存加载失败: ${e.message}")
        }
    }

    fun scheduleScanAfterBridgeReady(classLoader: ClassLoader, wechatVersion: String) {
        this.classLoader = classLoader
        currentCacheVersion = wechatVersion
        Log.i(TAG, "缓存无效，等待 DexKitBridge 准备就绪...")

        Thread {
            var retryCount = 0
            while (retryCount < 50) {
                if (DexKit.isBridgeReady()) {
                    Log.i(TAG, "✅ DexKitBridge 已就绪 (重试 $retryCount 次)")
                    waitForActivityAndScan()
                    return@Thread
                }
                Thread.sleep(200)
                retryCount++
            }
            Log.e(TAG, "❌ DexKitBridge 初始化超时")
        }.start()
    }

    private fun waitForActivityAndScan() {
        mainHandler.postDelayed({
            RuntimeConfig.getLauncherUIActivity()?.let { activity ->
                if (!activity.isFinishing && !activity.isDestroyed) {
                    Log.i(TAG, "✅ LauncherUI Activity 已存在，延迟扫描")
                    showLoadingDialogAndScan(activity)
                    return@postDelayed
                }
            }
            
            RuntimeConfig.setLauncherUIActivityCallback { activity ->
                Log.i(TAG, "✅ LauncherUI Activity 创建回调触发")
                showLoadingDialogAndScan(activity)
            }
        }, 3000)
    }

    private fun showLoadingDialogAndScan(activity: Activity) {
        RuntimeConfig.setLauncherUIActivityCallback(null)

        if (activity.isFinishing || activity.isDestroyed) {
            Log.w(TAG, "⚠️ Activity 已结束，后台静默扫描")
            performBackgroundScan()
            return
        }

        if (!hasEnoughMemory()) {
            Log.w(TAG, "⚠️ 内存不足，延迟扫描")
            mainHandler.postDelayed({
                if (hasEnoughMemory()) {
                    showLoadingDialogAndScan(activity)
                } else {
                    Log.w(TAG, "⚠️ 内存持续不足，使用缓存模式")
                    loadFromCacheWithFallback(activity.classLoader)
                }
            }, 5000)
            return
        }

        mainHandler.post {
            try {
                cleanupDialog()
                loadingDialog = DexFinderDialog(activity).apply {
                    show()
                    updateStatus("准备加载...")
                }
                Log.i(TAG, "✅ 加载弹窗已显示")
                Thread { performDexScanWithProgress() }.start()
            } catch (e: Exception) {
                Log.e(TAG, "❌ 显示加载弹窗失败: ${e.message}")
                performBackgroundScan()
            }
        }
    }
    
    private fun loadFromCacheWithFallback(classLoader: ClassLoader) {
        try {
            val descriptors = ConfigManager.getHookDescriptors()
            if (descriptors.isNotEmpty()) {
                descriptorCache.clear()
                descriptors.forEach { desc -> descriptorCache[desc.id] = desc }
                Log.i(TAG, "📋 从缓存加载了 ${descriptors.size} 个descriptor")
                loadAllEnabledModules()
                isInitialized.set(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "缓存加载失败: ${e.message}")
        }
    }

    private fun performDexScanWithProgress() {
        Log.i(TAG, "🔍 开始扫描Dex...")

        if (registeredItems.isEmpty()) {
            Log.w(TAG, "⚠️ 没有注册的Hook项")
            updateProgress(100, "加载完成")
            finishLoading()
            return
        }

        try {
            updateProgress(5, "初始化加载器...")
            
            System.gc()
            Thread.sleep(500)

            val scanResults = HashMap<String, HookDescriptor>()
            val totalTasks = registeredItems.size
            var completed = 0
            val startTime = System.currentTimeMillis()
            
            var bridge = DexKit.getBridge()
            if (bridge == null) {
                Log.e(TAG, "❌ DexKitBridge 未初始化")
                updateProgress(100, "加载失败")
                finishLoading()
                return
            }

            registeredItems.forEach { item ->
                try {
                    if (completed % 5 == 0 && completed > 0) {
                        try {
                            bridge.close()
                        } catch (_: Exception) {}
                        System.gc()
                        Thread.sleep(300)
                        bridge = DexKit.getBridge()
                        if (bridge == null) {
                            Log.e(TAG, "❌ Bridge 重建失败")
                            return@forEach
                        }
                        Log.d(TAG, "♻️ Bridge 已重建释放内存")
                    }
                    
                    scanHookItemWithBridge(item, bridge)?.let { scanResults[item.id] = it }
                    
                } catch (e: OutOfMemoryError) {
                    Log.e(TAG, "❌ 内存不足: ${item.id}")
                    try {
                        bridge.close()
                    } catch (_: Exception) {}
                    bridge = null
                    System.gc()
                    Thread.sleep(3000)
                    bridge = DexKit.getBridge()
                    if (bridge != null) {
                        try {
                            scanHookItemWithBridge(item, bridge)?.let { scanResults[item.id] = it }
                        } catch (e2: OutOfMemoryError) {
                            Log.e(TAG, "❌ 重试失败: ${item.id}")
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "❌ 扫描失败: ${item.id} - ${e.message}")
                } finally {
                    completed++
                    val progress = 10 + (completed * 70 / totalTasks)
                    updateProgress(progress, "正在加载... ($completed/$totalTasks)")
                }
            }
            
            try {
                bridge.close()
            } catch (_: Exception) {}

            val scanTime = System.currentTimeMillis() - startTime
            Log.i(TAG, "✅ 扫描完成，耗时 ${scanTime}ms，找到 ${scanResults.size} 个descriptor")

            updateProgress(85, "保存加载结果...")
            descriptorCache.clear()
            descriptorCache.putAll(scanResults)
            scanResults.clear()
            
            DexKit.cleanup()
            System.gc()

            updateProgress(90, "写入缓存文件...")
            saveCache()

            updateProgress(95, "加载功能模块...")
            loadAllEnabledModules()
            isInitialized.set(true)

            updateProgress(100, "加载完成")
            Thread.sleep(200)

            mainHandler.post {
                loadingDialog?.showComplete {
                    restartWeChat()
                    onLoadingCompleteCallback?.invoke()
                    onLoadingCompleteCallback = null
                }
            }
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "❌ 内存不足，使用缓存模式: ${e.message}")
            mainHandler.post {
                loadingDialog?.dismiss()
                loadingDialog = null
            }
            classLoader?.let { loadFromCacheWithFallback(it) }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Dex扫描过程崩溃: ${e.message}", e)
            finishLoading()
        }
    }
    
    private fun scanHookItemWithBridge(item: HookItem, bridge: DexKitBridge): HookDescriptor? {
        val loader = classLoader ?: return null
        return try {
            when (item.type) {
                HookType.METHOD -> scanMethodWithBridge(item, bridge, loader)
                HookType.CLASS -> scanClassWithFallback(item, loader)
                HookType.FIELD -> scanFieldWithFallback(item, loader)
            }
        } catch (e: Exception) {
            Log.e(TAG, "扫描Hook项失败: ${item.id}", e)
            null
        }
    }
    
    private fun scanMethodWithBridge(item: HookItem, bridge: DexKitBridge, loader: ClassLoader): HookDescriptor? {
        if (item.className.isNotEmpty() && item.methodName.isNotEmpty()) {
            try {
                val clazz = Class.forName(item.className, false, loader)
                clazz.declaredMethods.find { it.name == item.methodName }?.let { method ->
                    Log.d(TAG, "✅ 硬编码找到方法: ${item.className}.${item.methodName}")
                    return HookDescriptor(
                        id = item.id, type = HookType.METHOD,
                        className = item.className, methodName = item.methodName,
                        signature = method.toString(), timestamp = System.currentTimeMillis()
                    )
                }
            } catch (_: ClassNotFoundException) {}
        }
        
        item.dexKitMatcher?.let { matcher ->
            val results = bridge.findMethod {
                if (matcher.searchPackages.isNotEmpty()) searchPackages(matcher.searchPackages)
                matcher {
                    if (matcher.declaredClass.isNotEmpty()) declaredClass(matcher.declaredClass)
                    if (matcher.methodName.isNotEmpty()) name(matcher.methodName)
                    if (matcher.returnType.isNotEmpty()) returnType(matcher.returnType)
                    matcher.paramTypes.forEach { paramTypes(it) }
                    matcher.usingStrings.forEach { usingStrings(it) }
                }
            }
            if (results.isNotEmpty()) {
                val info = results.first()
                Log.d(TAG, "✅ DexKitMatcher 找到方法: ${info.className}.${info.name}")
                return HookDescriptor(
                    id = item.id, type = HookType.METHOD,
                    className = info.className, methodName = info.name,
                    signature = info.toString(), timestamp = System.currentTimeMillis()
                )
            }
        }

        val results = bridge.findMethod {
            matcher {
                if (item.classNamePattern.isNotEmpty()) declaredClass(item.classNamePattern)
                if (item.methodNamePattern.isNotEmpty()) name(item.methodNamePattern)
                if (item.returnTypePattern.isNotEmpty()) returnType(item.returnTypePattern)
                item.paramTypesPattern.forEach { paramTypes(it) }
            }
        }

        return results.firstOrNull()?.let { info ->
            Log.d(TAG, "✅ Pattern 找到方法: ${info.className}.${info.name}")
            HookDescriptor(
                id = item.id, type = HookType.METHOD,
                className = info.className, methodName = info.name,
                signature = info.toString(), timestamp = System.currentTimeMillis()
            )
        }
    }

    private fun performBackgroundScan() {
        if (isLoading.get()) return
        isLoading.set(true)

        Thread {
            try {
                Log.i(TAG, "🔍 开始后台Dex扫描...")
                
                val scanResults = HashMap<String, HookDescriptor>()

                registeredItems.forEach { item ->
                    try {
                        scanHookItem(item)?.let { scanResults[item.id] = it }
                    } catch (e: Exception) {
                        Log.e(TAG, "❌ 扫描失败: ${item.id} - ${e.message}")
                    }
                }

                descriptorCache.clear()
                descriptorCache.putAll(scanResults)
                scanResults.clear()
                saveCache()

                loadAllEnabledModules()
                isInitialized.set(true)
                Log.i(TAG, "✅ 后台扫描完成")
            } catch (e: Exception) {
                Log.e(TAG, "后台扫描失败: ${e.message}")
            } finally {
                isLoading.set(false)
                mainHandler.post { cleanupDialog() }
            }
        }.start()
    }

    private fun restartWeChat() {
        try {
            Log.i(TAG, "→ 准备重启微信...")
            
            DexKit.cleanup()
            
            loadingDialog?.getActivity()?.let { activity ->
                val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName)
                intent?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                
                activity.startActivity(intent)
                
                mainHandler.postDelayed({
                    Log.i(TAG, "→ 终止进程...")
                    android.os.Process.killProcess(android.os.Process.myPid())
                }, 500)
            }
        } catch (e: Exception) {
            Log.e(TAG, "重启微信失败: ${e.message}")
        }
    }

    private fun updateProgress(progress: Int, status: String) {
        mainHandler.post { loadingDialog?.updateProgress(progress, status) }
    }

    private fun finishLoading() {
        isLoading.set(false)
        mainHandler.post { cleanupDialog() }
    }

    private fun cleanupDialog() {
        loadingDialog?.dismiss()
        loadingDialog = null
    }

    private fun scanHookItem(item: HookItem): HookDescriptor? {
        val loader = classLoader ?: return null
        return try {
            when (item.type) {
                HookType.METHOD -> scanMethodWithFallback(item, loader)
                HookType.CLASS -> scanClassWithFallback(item, loader)
                HookType.FIELD -> scanFieldWithFallback(item, loader)
            }
        } catch (e: Exception) {
            Log.e(TAG, "扫描Hook项失败: ${item.id}", e)
            null
        }
    }

    private fun scanMethodWithFallback(item: HookItem, loader: ClassLoader): HookDescriptor? {
        if (item.className.isNotEmpty() && item.methodName.isNotEmpty()) {
            try {
                val clazz = Class.forName(item.className, false, loader)
                clazz.declaredMethods.find { it.name == item.methodName }?.let { method ->
                    Log.d(TAG, "✅ 硬编码找到方法: ${item.className}.${item.methodName}")
                    return HookDescriptor(
                        id = item.id, type = HookType.METHOD,
                        className = item.className, methodName = item.methodName,
                        signature = method.toString(), timestamp = System.currentTimeMillis()
                    )
                }
            } catch (_: ClassNotFoundException) {}
        }
        return scanMethodWithDexKit(item, loader)
    }

    private fun scanMethodWithDexKit(item: HookItem, loader: ClassLoader): HookDescriptor? {
        val bridge = DexKit.getBridge() ?: return null

        item.dexKitMatcher?.let { matcher ->
            val results = bridge.findMethod {
                if (matcher.searchPackages.isNotEmpty()) searchPackages(matcher.searchPackages)
                matcher {
                    if (matcher.declaredClass.isNotEmpty()) declaredClass(matcher.declaredClass)
                    if (matcher.methodName.isNotEmpty()) name(matcher.methodName)
                    if (matcher.returnType.isNotEmpty()) returnType(matcher.returnType)
                    matcher.paramTypes.forEach { paramTypes(it) }
                    matcher.usingStrings.forEach { usingStrings(it) }
                }
            }
            if (results.isNotEmpty()) {
                val info = results.first()
                Log.d(TAG, "✅ DexKitMatcher 找到方法: ${info.className}.${info.name}")
                return HookDescriptor(
                    id = item.id, type = HookType.METHOD,
                    className = info.className, methodName = info.name,
                    signature = info.toString(), timestamp = System.currentTimeMillis()
                )
            }
        }

        val results = bridge.findMethod {
            matcher {
                if (item.classNamePattern.isNotEmpty()) declaredClass(item.classNamePattern)
                if (item.methodNamePattern.isNotEmpty()) name(item.methodNamePattern)
                if (item.returnTypePattern.isNotEmpty()) returnType(item.returnTypePattern)
                item.paramTypesPattern.forEach { paramTypes(it) }
            }
        }

        return results.firstOrNull()?.let { info ->
            Log.d(TAG, "✅ Pattern 找到方法: ${info.className}.${info.name}")
            HookDescriptor(
                id = item.id, type = HookType.METHOD,
                className = info.className, methodName = info.name,
                signature = info.toString(), timestamp = System.currentTimeMillis()
            )
        }
    }

    private fun scanClassWithFallback(item: HookItem, loader: ClassLoader): HookDescriptor? {
        if (item.className.isNotEmpty()) {
            try {
                Class.forName(item.className, false, loader)
                Log.d(TAG, "✅ 硬编码找到类: ${item.className}")
                return HookDescriptor(
                    id = item.id, type = HookType.CLASS,
                    className = item.className, signature = item.className,
                    timestamp = System.currentTimeMillis()
                )
            } catch (_: ClassNotFoundException) {}
        }
        return scanClassWithDexKit(item, loader)
    }

    private fun scanClassWithDexKit(item: HookItem, loader: ClassLoader): HookDescriptor? {
        val bridge = DexKit.getBridge() ?: return null
        val results = bridge.findClass {
            if (item.classNamePattern.isNotEmpty()) {
                matcher { className(item.classNamePattern) }
            }
        }
        return results.firstOrNull()?.let { info ->
            Log.d(TAG, "✅ DexKit 找到类: ${info.name}")
            HookDescriptor(
                id = item.id, type = HookType.CLASS,
                className = info.name, signature = info.name,
                timestamp = System.currentTimeMillis()
            )
        }
    }

    private fun scanFieldWithFallback(item: HookItem, loader: ClassLoader): HookDescriptor? {
        if (item.className.isNotEmpty() && item.fieldName.isNotEmpty()) {
            try {
                val clazz = Class.forName(item.className, false, loader)
                clazz.declaredFields.find { it.name == item.fieldName }?.let { field ->
                    Log.d(TAG, "✅ 硬编码找到字段: ${item.className}.${item.fieldName}")
                    return HookDescriptor(
                        id = item.id, type = HookType.FIELD,
                        className = item.className, fieldName = item.fieldName,
                        signature = field.toString(), timestamp = System.currentTimeMillis()
                    )
                }
            } catch (_: ClassNotFoundException) {}
        }
        return null
    }

    private fun loadAllEnabledModules() {
        Log.i(TAG, "→ 加载所有启用的模块...")
        descriptorCache.forEach { (id, desc) ->
            try {
                val item = registeredItems.find { it.id == id } ?: return@forEach
                if (!item.isEnabled) return@forEach

                val loader = classLoader ?: return@forEach
                when (desc.type) {
                    HookType.METHOD -> {
                        val clazz = Class.forName(desc.className, false, loader)
                        val method = clazz.declaredMethods.find { it.name == desc.methodName }
                        if (method != null) {
                            HookManager.getInstance().registerHook(
                                id = item.id,
                                className = desc.className,
                                methodName = desc.methodName ?: "",
                                parameterTypes = emptyArray(),
                                callback = item.callback,
                                classLoader = loader
                            )
                            Log.d(TAG, "✅ Hook 方法: ${desc.className}.${desc.methodName}")
                        }
                    }
                    HookType.CLASS -> {
                        Log.d(TAG, "✅ Hook 类: ${desc.className}")
                    }
                    HookType.FIELD -> {
                        val clazz = Class.forName(desc.className, false, loader)
                        val field = clazz.declaredFields.find { it.name == desc.fieldName }
                        if (field != null) {
                            Log.d(TAG, "✅ Hook 字段: ${desc.className}.${desc.fieldName}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "加载模块失败: $id - ${e.message}")
            }
        }
        Log.i(TAG, "✅ 模块加载完成")
    }

    private fun saveCache() {
        ConfigManager.saveHookDescriptors(descriptorCache.values.toList())
        ConfigManager.saveCacheVersion(currentCacheVersion)
        ConfigManager.saveCacheTimestamp(System.currentTimeMillis())
        Log.i(TAG, "💾 缓存已保存 - 版本: $currentCacheVersion")
    }

    fun cleanup() {
        cleanupDialog()
        onLoadingCompleteCallback = null
        descriptorCache.clear()
        registeredItems.clear()
        isInitialized.set(false)
        isLoading.set(false)
    }

    fun getDescriptor(id: String): HookDescriptor? = descriptorCache[id]
    fun getAllDescriptors(): Map<String, HookDescriptor> = descriptorCache.toMap()
}
