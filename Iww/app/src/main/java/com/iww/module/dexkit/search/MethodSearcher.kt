package com.iww.module.dexkit.search

import android.util.Log
import com.iww.module.dexkit.MethodSearchConfig
import com.iww.module.dexkit.model.DexMethodInfo
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * 方法搜索器
 *
 * 负责根据配置条件搜索方法
 */
class MethodSearcher(private val classLoader: ClassLoader) {

    private val TAG = "Iww-Xposed"

    /**
     * 执行搜索
     */
    fun search(config: MethodSearchConfig): List<DexMethodInfo> {
        val results = mutableListOf<DexMethodInfo>()

        Log.i(TAG, "╔══════════════════════════════════════════════════════════╗")
        Log.i(TAG, "║                 开始搜索方法                             ║")
        Log.i(TAG, "╚══════════════════════════════════════════════════════════╝")
        Log.i(TAG, "🔍 搜索条件:")
        if (config.className.isNotEmpty()) Log.i(TAG, "   类名: ${config.className}")
        if (config.exactName.isNotEmpty()) Log.i(TAG, "   精确方法名: ${config.exactName}")
        if (config.nameContains.isNotEmpty()) Log.i(TAG, "   包含: ${config.nameContains}")
        if (config.returnType.isNotEmpty()) Log.i(TAG, "   返回类型: ${config.returnType}")
        if (config.paramTypes.isNotEmpty()) Log.i(TAG, "   参数类型: ${config.paramTypes}")

        try {
            // 如果指定了类名，只在指定类中搜索
            if (config.className.isNotEmpty()) {
                Log.i(TAG, "📚 在类 ${config.className} 中搜索方法...")
                val clazz = classLoader.loadClass(config.className)
                results.addAll(searchInClass(clazz, config))
            } else {
                // 否则搜索所有类（性能较低，不推荐）
                Log.w(TAG, "⚠️ 未指定类名，搜索所有类可能性能较低")
            }

            Log.i(TAG, "📊 找到 ${results.size} 个匹配方法")
            Log.i(TAG, "✅ 方法搜索完成")
        } catch (e: Exception) {
            Log.e(TAG, "❌ 搜索失败", e)
        }

        return results
    }

    /**
     * 在指定类中搜索方法
     */
    private fun searchInClass(clazz: Class<*>, config: MethodSearchConfig): List<DexMethodInfo> {
        val results = mutableListOf<DexMethodInfo>()

        val declaredMethods = clazz.declaredMethods
        val publicMethods = clazz.methods
        val allMethods = (declaredMethods + publicMethods).distinctBy { it.name + it.parameterTypes.contentToString() }

        Log.d(TAG, "📖 类 ${clazz.simpleName} 共有 ${allMethods.size} 个方法")

        for (method in allMethods) {
            if (matchesConfig(method, config)) {
                results.add(createMethodInfo(method, clazz.name))
                Log.d(TAG, "✅ 匹配方法: ${method.name}")
            }
        }

        return results
    }

    /**
     * 检查方法是否匹配配置
     */
    private fun matchesConfig(method: Method, config: MethodSearchConfig): Boolean {
        // 检查方法名包含
        if (config.nameContains.isNotEmpty()) {
            if (!method.name.contains(config.nameContains)) {
                return false
            }
        }

        // 检查精确方法名
        if (config.exactName.isNotEmpty()) {
            if (method.name != config.exactName) {
                return false
            }
        }

        // 检查返回类型
        if (config.returnType.isNotEmpty()) {
            if (method.returnType.name != config.returnType &&
                method.returnType.simpleName != config.returnType) {
                return false
            }
        }

        // 检查参数类型
        if (config.paramTypes.isNotEmpty()) {
            val actualParams = method.parameterTypes.map { it.name }
            if (actualParams != config.paramTypes) {
                return false
            }
        }

        // 检查修饰符
        if (config.modifiers != 0) {
            if (method.modifiers and config.modifiers != config.modifiers) {
                return false
            }
        }

        return true
    }

    /**
     * 创建方法信息
     */
    private fun createMethodInfo(method: Method, className: String): DexMethodInfo {
        return DexMethodInfo(
            name = method.name,
            className = className,
            returnType = method.returnType.name,
            paramTypes = method.parameterTypes.map { it.name },
            modifiers = method.modifiers,
            annotations = method.annotations.map { it.annotationClass.java.name }
        )
    }
}
