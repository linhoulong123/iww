package com.iww.module.hook.loader

import android.content.Context
import android.util.Log
import dalvik.system.DexClassLoader
import dalvik.system.PathClassLoader
import java.io.File
import java.lang.ref.WeakReference

/**
 * 类加载器管理器
 *
 * 功能说明：
 * 1. 管理不同类型的ClassLoader
 * 2. 提供统一的类加载接口
 * 3. 支持动态加载Dex/APK文件
 * 4. 管理ClassLoader缓存
 *
 * 原理说明：
 * Android ClassLoader类型：
 * 1. BootClassLoader: 加载系统框架类，父加载器为null
 * 2. PathClassLoader: 加载已安装应用的类，用于应用主dex
 * 3. DexClassLoader: 加载外部Dex文件，支持插件化
 *
 * 类加载机制：
 * 1. 双亲委托：优先让父加载器加载
 * 2. 缓存机制：已加载的类会被缓存
 * 3. 命名空间：不同ClassLoader的类互相不可见
 *
 * DexClassLoader参数：
 * - dexPath: Dex/APK/JAR文件路径
 * - optimizedDirectory: 优化输出目录（应用私有目录）
 * - librarySearchPath: Native库搜索路径
 * - parent: 父ClassLoader
 *
 * @author Iww Module
 * @version 1.0.0
 */
class ClassLoaderManager private constructor() {

    companion object {
        private const val TAG = "Iww-Xposed"
        private const val DEX_OPT_DIR = "dex_opt"

        @Volatile
        private var INSTANCE: ClassLoaderManager? = null

        fun getInstance(): ClassLoaderManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ClassLoaderManager().also { INSTANCE = it }
            }
        }
    }

    private var contextRef: WeakReference<Context>? = null
    private var classLoaderRef: WeakReference<ClassLoader>? = null

    /**
     * ClassLoader缓存
     * key: 包名, value: ClassLoader
     */
    private val classLoaderCache = mutableMapOf<String, ClassLoader>()

    /**
     * DexClassLoader缓存
     * key: 缓存键, value: DexClassLoader
     */
    private val dexClassLoaderCache = mutableMapOf<String, DexClassLoader>()

    /**
     * 初始化
     */
    fun init(context: Context) {
        this.contextRef = WeakReference(context.applicationContext)

        // 创建Dex优化目录
        createDexOptDir()

        Log.d(TAG, "ClassLoaderManager初始化完成")
    }

    /**
     * 使用 ClassLoader 初始化（Xposed环境专用）
     *
     * @param classLoader 目标应用的 ClassLoader
     */
    fun init(classLoader: ClassLoader) {
        this.classLoaderRef = WeakReference(classLoader)
        val packageName = extractPackageNameFromClassLoader(classLoader)
        Log.d(TAG, "ClassLoaderManager初始化 - 包名: $packageName")
        if (packageName.isNotEmpty()) {
            classLoaderCache[packageName] = classLoader
        }
    }

    /**
     * 从ClassLoader提取包名
     */
    private fun extractPackageNameFromClassLoader(classLoader: ClassLoader): String {
        return try {
            // 尝试加载已知的微信类来推断包名
            val knownClasses = listOf(
                "com.tencent.mm.ui.LauncherUI",
                "com.tencent.mm.sdk.platformtools.BizLogic"
            )

            for (className in knownClasses) {
                try {
                    classLoader.loadClass(className)
                    val dotIndex = className.lastIndexOf('.')
                    if (dotIndex > 0) {
                        return className.substring(0, dotIndex)
                    }
                } catch (e: ClassNotFoundException) {
                    // 跳过，继续尝试下一个类
                }
            }
            ""
        } catch (e: Throwable) {
            ""
        }
    }

    /**
     * 创建Dex优化目录
     */
    private fun createDexOptDir() {
        val context = contextRef?.get() ?: return

        val optDir = File(context.filesDir, DEX_OPT_DIR)
        if (!optDir.exists()) {
            optDir.mkdirs()
            Log.d(TAG, "创建Dex优化目录: ${optDir.absolutePath}")
        }
    }

    /**
     * 获取应用的ClassLoader
     *
     * @param packageName 应用包名
     * @return ClassLoader
     *
     * 实现步骤：
     * 1. 检查缓存
     * 2. 未命中时创建PackageContext
     * 3. 从PackageContext获取ClassLoader
     * 4. 存入缓存
     */
    fun getAppClassLoader(packageName: String): ClassLoader? {
        // 检查缓存
        classLoaderCache[packageName]?.let { return it }

        val context = contextRef?.get() ?: return null

        try {
            // 创建指定包的Context
            val packageContext = context.createPackageContext(
                packageName,
                Context.CONTEXT_IGNORE_SECURITY or Context.CONTEXT_INCLUDE_CODE
            )

            val classLoader = packageContext.classLoader
            classLoaderCache[packageName] = classLoader

            Log.d(TAG, "获取ClassLoader: $packageName")
            return classLoader

        } catch (e: Throwable) {
            Log.e(TAG, "获取ClassLoader失败: $packageName", e)
            return null
        }
    }

    /**
     * 获取系统ClassLoader
     */
    fun getSystemClassLoader(): ClassLoader {
        return ClassLoader.getSystemClassLoader()
    }

    /**
     * 获取BootClassLoader
     */
    fun getBootClassLoader(): ClassLoader? {
        return ClassLoader.getSystemClassLoader().parent
    }

    /**
     * 加载类
     *
     * @param classLoader ClassLoader
     * @param className 类名
     * @return 类对象
     */
    fun loadClass(classLoader: ClassLoader, className: String): Class<*>? {
        return try {
            classLoader.loadClass(className)
        } catch (e: Throwable) {
            Log.e(TAG, "加载类失败: $className", e)
            null
        }
    }

    /**
     * 加载Dex文件
     *
     * @param dexPath Dex文件路径
     * @param cacheKey 缓存键
     * @return DexClassLoader
     *
     * 使用场景：
     * 1. 加载插件APK
     * 2. 加载热修复Dex
     * 3. 加载动态模块
     */
    fun loadDex(dexPath: String, cacheKey: String = dexPath.hashCode().toString()): DexClassLoader? {
        // 检查缓存
        dexClassLoaderCache[cacheKey]?.let { return it }

        val context = contextRef?.get() ?: return null

        try {
            val optDir = File(context.filesDir, DEX_OPT_DIR)
            if (!optDir.exists()) {
                optDir.mkdirs()
            }

            val dexClassLoader = DexClassLoader(
                dexPath,
                optDir.absolutePath,
                null,
                context.classLoader
            )

            dexClassLoaderCache[cacheKey] = dexClassLoader

            Log.d(TAG, "加载Dex: $dexPath")
            return dexClassLoader

        } catch (e: Throwable) {
            Log.e(TAG, "加载Dex失败: $dexPath", e)
            return null
        }
    }

    /**
     * 加载APK文件
     *
     * @param apkPath APK文件路径
     * @param cacheKey 缓存键
     * @return DexClassLoader
     */
    fun loadApk(apkPath: String, cacheKey: String = apkPath.hashCode().toString()): DexClassLoader? {
        return loadDex(apkPath, cacheKey)
    }

    /**
     * 加载多个Dex文件
     *
     * @param dexPaths Dex文件路径列表
     * @return DexClassLoader
     */
    fun loadDexList(dexPaths: List<String>): DexClassLoader? {
        if (dexPaths.isEmpty()) return null

        val context = contextRef?.get() ?: return null

        try {
            val dexPath = dexPaths.joinToString(":")
            val optDir = File(context.filesDir, DEX_OPT_DIR)

            return DexClassLoader(
                dexPath,
                optDir.absolutePath,
                null,
                context.classLoader
            )
        } catch (e: Throwable) {
            Log.e(TAG, "加载Dex列表失败", e)
            return null
        }
    }

    /**
     * 检查类是否存在
     */
    fun isClassExists(classLoader: ClassLoader, className: String): Boolean {
        return try {
            classLoader.loadClass(className)
            true
        } catch (e: ClassNotFoundException) {
            false
        }
    }

    /**
     * 获取所有已缓存的ClassLoader
     */
    fun getAllCachedClassLoaders(): Map<String, ClassLoader> {
        return classLoaderCache.toMap()
    }

    /**
     * 清除ClassLoader缓存
     */
    fun clearClassLoaderCache() {
        classLoaderCache.clear()
        Log.d(TAG, "ClassLoader缓存已清除")
    }

    /**
     * 清除所有缓存
     */
    fun clearAll() {
        classLoaderCache.clear()
        dexClassLoaderCache.clear()
        Log.d(TAG, "所有ClassLoader缓存已清除")
    }

    /**
     * 获取缓存状态
     */
    fun getCacheStatus(): ClassLoaderCacheStatus {
        return ClassLoaderCacheStatus(
            appClassLoaderCount = classLoaderCache.size,
            dexClassLoaderCount = dexClassLoaderCache.size
        )
    }
}

/**
 * ClassLoader缓存状态
 */
data class ClassLoaderCacheStatus(
    val appClassLoaderCount: Int,
    val dexClassLoaderCount: Int
)
