                             package com.iww.module.dexkit.cache

import android.util.Log
import com.iww.module.dexkit.model.DexClassInfo
import com.iww.module.dexkit.model.DexMethodInfo
import com.iww.module.dexkit.model.DexFieldInfo

/**
 * DexKit 统一缓存管理器
 *
 * 使用 LruCache 实现内存缓存，自动管理缓存大小
 */
object DexCache {

    private const val TAG = "Iww-Xposed"
    private const val DEFAULT_MAX_SIZE = 100

    private var isInitialized = false

    // 类缓存: 类名 -> Class
    private val classCache = object : LinkedHashMap<String, Class<*>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Class<*>>?): Boolean {
            return size > DEFAULT_MAX_SIZE
        }
    }

    // 类信息缓存: 类名 -> DexClassInfo
    private val classInfoCache = object : LinkedHashMap<String, DexClassInfo>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DexClassInfo>?): Boolean {
            return size > DEFAULT_MAX_SIZE
        }
    }

    // 方法信息缓存: 签名 -> DexMethodInfo
    private val methodCache = object : LinkedHashMap<String, DexMethodInfo>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DexMethodInfo>?): Boolean {
            return size > DEFAULT_MAX_SIZE * 2
        }
    }

    // 字段信息缓存: 签名 -> DexFieldInfo
    private val fieldCache = object : LinkedHashMap<String, DexFieldInfo>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DexFieldInfo>?): Boolean {
            return size > DEFAULT_MAX_SIZE
        }
    }

    /**
     * 初始化缓存
     */
    fun init() {
        if (isInitialized) {
            Log.d(TAG, "DexCache 已经初始化，跳过")
            return
        }
        isInitialized = true
        // 日志简化，只在调试模式下输出
        Log.d(TAG, "DexCache 初始化完成 (类:$DEFAULT_MAX_SIZE, 方法:${DEFAULT_MAX_SIZE * 2})")
    }

    /**
     * 获取缓存的 Class
     */
    fun getClass(className: String): Class<*>? {
        val clazz = classCache[className]
        if (clazz != null) {
            Log.d(TAG, "💾 缓存命中: $className")
        }
        return clazz
    }

    /**
     * 缓存 Class
     */
    fun putClass(className: String, clazz: Class<*>) {
        classCache[className] = clazz
        Log.d(TAG, "💾 缓存类: $className")
    }

    /**
     * 获取类信息
     */
    fun getClassInfo(className: String): DexClassInfo? {
        return classInfoCache[className]
    }

    /**
     * 缓存类信息
     */
    fun putClassInfo(className: String, info: DexClassInfo) {
        classInfoCache[className] = info
        Log.d(TAG, "💾 缓存类信息: $className")
    }

    /**
     * 获取方法信息
     */
    fun getMethodInfo(signature: String): DexMethodInfo? {
        return methodCache[signature]
    }

    /**
     * 缓存方法信息
     */
    fun putMethodInfo(signature: String, info: DexMethodInfo) {
        methodCache[signature] = info
        Log.d(TAG, "💾 缓存方法: $signature")
    }

    /**
     * 获取字段信息
     */
    fun getFieldInfo(signature: String): DexFieldInfo? {
        return fieldCache[signature]
    }

    /**
     * 缓存字段信息
     */
    fun putFieldInfo(signature: String, info: DexFieldInfo) {
        fieldCache[signature] = info
        Log.d(TAG, "💾 缓存字段: $signature")
    }

    /**
     * 清除所有缓存
     */
    fun clear() {
        val beforeStats = getStats()
        classCache.clear()
        classInfoCache.clear()
        methodCache.clear()
        fieldCache.clear()
        Log.i(TAG, "╔══════════════════════════════════════════════════════════╗")
        Log.i(TAG, "║              缓存已清除                                  ║")
        Log.i(TAG, "╚══════════════════════════════════════════════════════════╝")
        Log.i(TAG, "📊 清除前: $beforeStats")
    }

    /**
     * 获取缓存统计信息
     */
    fun getStats(): CacheStats {
        return CacheStats(
            classCount = classCache.size,
            classInfoCount = classInfoCache.size,
            methodCount = methodCache.size,
            fieldCount = fieldCache.size
        )
    }

    /**
     * 打印缓存统计
     */
    fun printStats() {
        val stats = getStats()
        Log.i(TAG, "╔══════════════════════════════════════════════════════════╗")
        Log.i(TAG, "║              缓存统计信息                                ║")
        Log.i(TAG, "╚══════════════════════════════════════════════════════════╝")
        Log.i(TAG, "📊 当前缓存:")
        Log.i(TAG, "   类: ${stats.classCount}")
        Log.i(TAG, "   类信息: ${stats.classInfoCount}")
        Log.i(TAG, "   方法: ${stats.methodCount}")
        Log.i(TAG, "   字段: ${stats.fieldCount}")
    }

    /**
     * 缓存统计信息
     */
    data class CacheStats(
        val classCount: Int,
        val classInfoCount: Int,
        val methodCount: Int,
        val fieldCount: Int
    ) {
        override fun toString(): String {
            return "CacheStats(classes=$classCount, classInfo=$classInfoCount, methods=$methodCount, fields=$fieldCount)"
        }
    }
}
