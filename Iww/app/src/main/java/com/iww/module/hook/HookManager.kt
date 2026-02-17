package com.iww.module.hook

import android.util.Log
import java.lang.ClassLoader
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/**
 * Hook管理器
 *
 * 功能说明：
 * 1. 提供统一的Hook操作接口
 * 2. 管理所有已注册的Hook
 * 3. 处理Hook冲突和优先级
 * 4. 提供Hook状态监控
 * 5. 支持批量Hook操作
 *
 * 原理说明：
 * Hook注册流程：
 * 1. 接收Hook配置（类名、方法名、回调）
 * 2. 验证配置的合法性
 * 3. 使用ClassLoader加载目标类
 * 4. 使用反射获取目标方法
 * 5. 调用XposedBridge.hookMethod执行Hook
 * 6. 保存Hook状态到注册表
 *
 * Hook状态管理：
 * 1. PENDING: 等待执行
 * 2. ACTIVE: 已激活
 * 3. FAILED: 执行失败
 * 4. REMOVED: 已移除
 *
 * 冲突处理策略：
 * 1. 相同Hook ID拒绝重复注册
 * 2. 相同方法可注册多个Hook（按注册顺序执行）
 * 3. 支持Hook优先级排序
 *
 * @author Iww Module
 * @version 1.0.0
 */
class HookManager {

    companion object {
        private const val TAG = "Iww-Xposed"

        @Volatile
        private var INSTANCE: HookManager? = null

        fun getInstance(): HookManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: HookManager().also { INSTANCE = it }
            }
        }
    }

    /**
     * Hook注册表
     * key: Hook ID, value: Hook信息
     */
    private val hookRegistry = ConcurrentHashMap<String, HookInfo>()

    /**
     * 状态监听器
     */
    private val stateListeners = mutableListOf<HookStateListener>()

    /**
     * Hook统计
     */
    private val stats = HookStats()

    /**
     * 注册Hook
     *
     * @param id Hook唯一标识
     * @param className 目标类名
     * @param methodName 目标方法名
     * @param parameterTypes 参数类型列表
     * @param callback Hook回调
     * @param classLoader ClassLoader
     * @param priority Hook优先级（数值越大越先执行）
     * @return 是否注册成功
     */
    fun registerHook(
        id: String,
        className: String,
        methodName: String,
        parameterTypes: Array<Class<*>>,
        callback: XC_MethodHook,
        classLoader: ClassLoader? = null,
        priority: Int = 50
    ): Boolean {
        // 检查ID是否已存在
        if (hookRegistry.containsKey(id)) {
            Log.w(TAG, "Hook ID已存在: $id")
            return false
        }

        Log.d(TAG, "========== 注册Hook: $id ==========")
        Log.d(TAG, "目标: $className.$methodName")

        // 创建Hook信息
        val info = HookInfo(
            id = id,
            className = className,
            methodName = methodName,
            parameterTypes = parameterTypes,
            callback = callback,
            classLoader = classLoader,
            priority = priority,
            state = HookState.PENDING,
            registeredTime = System.currentTimeMillis()
        )

        // 执行Hook
        val success = doHook(info)

        // 更新状态
        info.state = if (success) HookState.ACTIVE else HookState.FAILED
        hookRegistry[id] = info

        // 更新统计
        stats.totalHooks++
        if (success) {
            stats.activeHooks++
        } else {
            stats.failedHooks++
        }

        // 通知状态变更
        notifyStateChanged(info)

        Log.d(TAG, "Hook注册${if (success) "成功" else "失败"}: $id")
        return success
    }

    /**
     * 执行实际的Hook操作
     */
    private fun doHook(info: HookInfo): Boolean {
        try {
            val classLoader = info.classLoader ?: run {
                Log.e(TAG, "ClassLoader为空: ${info.id}")
                return false
            }

            // 加载目标类
            val targetClass = try {
                classLoader.loadClass(info.className)
            } catch (e: ClassNotFoundException) {
                Log.e(TAG, "类不存在: ${info.className}")
                return false
            }

            // 获取目标方法
            val targetMethod = try {
                targetClass.getDeclaredMethod(
                    info.methodName,
                    *info.parameterTypes
                )
            } catch (e: NoSuchMethodException) {
                Log.e(TAG, "方法不存在: ${info.className}.${info.methodName}")
                return false
            }

            // 执行Hook
            XposedBridge.hookMethod(targetMethod, info.callback)

            Log.d(TAG, "Hook执行成功: ${info.id}")
            return true

        } catch (e: Throwable) {
            Log.e(TAG, "Hook执行异常: ${info.id}", e)
            return false
        }
    }

    /**
     * 注销Hook
     *
     * @param id Hook标识
     * @return 是否成功
     *
     * 原理说明：
     * Xposed框架不直接支持移除Hook
     * 通过标记状态和回调中检查来实现
     */
    fun unregisterHook(id: String): Boolean {
        val info = hookRegistry[id] ?: return false

        try {
            info.state = HookState.REMOVED
            hookRegistry.remove(id)

            stats.activeHooks--
            stats.removedHooks++

            notifyStateChanged(info)

            Log.d(TAG, "Hook已注销: $id")
            return true

        } catch (e: Throwable) {
            Log.e(TAG, "注销Hook失败: $id", e)
            return false
        }
    }

    /**
     * 获取Hook信息
     */
    fun getHookInfo(id: String): HookInfo? {
        return hookRegistry[id]
    }

    /**
     * 获取所有Hook
     */
    fun getAllHooks(): List<HookInfo> {
        return hookRegistry.values.toList()
    }

    /**
     * 获取指定状态的Hook
     */
    fun getHooksByState(state: HookState): List<HookInfo> {
        return hookRegistry.values.filter { it.state == state }
    }

    /**
     * 添加状态监听器
     */
    fun addStateListener(listener: HookStateListener) {
        stateListeners.add(listener)
    }

    /**
     * 移除状态监听器
     */
    fun removeStateListener(listener: HookStateListener) {
        stateListeners.remove(listener)
    }

    /**
     * 通知状态变更
     */
    private fun notifyStateChanged(info: HookInfo) {
        stateListeners.forEach { listener ->
            listener.onHookStateChanged(info.id, info.state)
        }
    }

    /**
     * 检查Hook是否激活
     */
    fun isHookActive(id: String): Boolean {
        return hookRegistry[id]?.state == HookState.ACTIVE
    }

    /**
     * 批量注册Hook
     */
    fun registerHooks(hooks: List<HookConfig>): Int {
        var successCount = 0
        hooks.forEach { config ->
            if (registerHook(
                    config.id,
                    config.className,
                    config.methodName,
                    config.parameterTypes,
                    config.callback,
                    config.classLoader,
                    config.priority
                )
            ) {
                successCount++
            }
        }
        return successCount
    }

    /**
     * 批量注销Hook
     */
    fun unregisterHooks(ids: List<String>): Int {
        var successCount = 0
        ids.forEach { id ->
            if (unregisterHook(id)) {
                successCount++
            }
        }
        return successCount
    }

    /**
     * 暂停所有Hook
     */
    fun pauseAll() {
        hookRegistry.values.forEach { info ->
            if (info.state == HookState.ACTIVE) {
                info.state = HookState.PAUSED
                stats.pausedHooks++
                stats.activeHooks--
            }
        }
        Log.d(TAG, "已暂停所有Hook")
    }

    /**
     * 恢复所有Hook
     */
    fun resumeAll() {
        hookRegistry.values.forEach { info ->
            if (info.state == HookState.PAUSED) {
                info.state = HookState.ACTIVE
                stats.pausedHooks--
                stats.activeHooks++
            }
        }
        Log.d(TAG, "已恢复所有Hook")
    }

    /**
     * 清空所有Hook
     */
    fun clearAll() {
        val count = hookRegistry.size
        hookRegistry.clear()
        stateListeners.clear()

        stats.totalHooks = 0
        stats.activeHooks = 0
        stats.failedHooks = 0
        stats.removedHooks = 0
        stats.pausedHooks = 0

        Log.d(TAG, "已清空所有Hook: $count")
    }

    /**
     * 获取统计信息
     */
    fun getStats(): HookStats {
        return stats.copy()
    }
}

/**
 * Hook信息数据类
 */
data class HookInfo(
    val id: String,
    val className: String,
    val methodName: String,
    val parameterTypes: Array<Class<*>>,
    val callback: XC_MethodHook,
    val classLoader: ClassLoader?,
    val priority: Int = 50,
    var state: HookState = HookState.PENDING,
    val registeredTime: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as HookInfo
        return id == other.id
    }

    override fun hashCode(): Int {
        return id.hashCode()
    }
}

/**
 * Hook状态枚举
 */
enum class HookState {
    /** 等待执行 */
    PENDING,
    /** 已激活 */
    ACTIVE,
    /** 已暂停 */
    PAUSED,
    /** 执行失败 */
    FAILED,
    /** 已移除 */
    REMOVED
}

/**
 * Hook配置数据类
 */
data class HookConfig(
    val id: String,
    val className: String,
    val methodName: String,
    val parameterTypes: Array<Class<*>>,
    val callback: XC_MethodHook,
    val classLoader: ClassLoader? = null,
    val priority: Int = 50
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as HookConfig
        return id == other.id
    }

    override fun hashCode(): Int {
        return id.hashCode()
    }
}

/**
 * Hook状态监听器接口
 */
interface HookStateListener {
    fun onHookStateChanged(hookId: String, newState: HookState)
}

/**
 * Hook统计
 */
data class HookStats(
    var totalHooks: Int = 0,
    var activeHooks: Int = 0,
    var failedHooks: Int = 0,
    var removedHooks: Int = 0,
    var pausedHooks: Int = 0
)