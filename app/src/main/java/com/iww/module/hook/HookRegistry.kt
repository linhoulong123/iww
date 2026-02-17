package com.iww.module.hook

import android.util.Log
import com.iww.module.core.config.HookType
import com.iww.module.core.constants.Constants
import com.iww.module.hook.item.DexKitMatcher
import com.iww.module.hook.item.HookItem
import com.iww.module.hook.loader.HookItemLoader
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers

/**
 * Hook 注册中心
 *
 * 功能说明：
 * 1. 集中管理所有 Hook 项的注册
 * 2. 提供预定义的 Hook 配置
 * 3. 支持动态添加和移除 Hook
 * 4. 与 HookItemLoader 集成实现缓存和扫描
 *
 * @author Iww Module
 * @version 1.0.0
 */
object HookRegistry {

    private const val TAG = "Iww-Xposed"

    // 预定义的 Hook 项列表
    private val predefinedHooks = mutableListOf<HookItem>()

    // 是否已初始化
    private var isInitialized = false

    /**
     * 初始化注册中心
     */
    fun init() {
        if (isInitialized) {
            Log.d(TAG, "HookRegistry 已经初始化")
            return
        }

        Log.i(TAG, "╔══════════════════════════════════════════════════════════╗")
        Log.i(TAG, "║              HookRegistry 初始化                         ║")
        Log.i(TAG, "╚══════════════════════════════════════════════════════════╝")

        // 注册所有预定义的 Hook 项
        registerPredefinedHooks()

        isInitialized = true
        Log.i(TAG, "✅ HookRegistry 初始化完成，共注册 ${predefinedHooks.size} 个 Hook 项")
    }

    /**
     * 注册所有预定义的 Hook 项
     */
    private fun registerPredefinedHooks() {
        predefinedHooks.clear()

        // ========== 1. 微信启动页面 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "wechat_launcher_oncreate",
                type = HookType.METHOD,
                isEnabled = true,
                priority = 100,
                // 硬编码类名（优先）
                className = "com.tencent.mm.ui.LauncherUI",
                methodName = "onCreate",
                // DexKit 特征（备用）
                dexKitMatcher = DexKitMatcher(
                    searchPackages = listOf("com.tencent.mm.ui"),
                    declaredClass = "com.tencent.mm.ui.LauncherUI",
                    methodName = "onCreate",
                    returnType = "void",
                    paramTypes = listOf("android.os.Bundle")
                ),
                callback = object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam?) {
                        Log.d(TAG, "微信 LauncherUI onCreate 被调用")
                    }
                },
                paramTypes = arrayOf(android.os.Bundle::class.java)
            )
        )

        // ========== 2. 消息接收 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "msg_storage_insert",
                type = HookType.METHOD,
                isEnabled = true,
                priority = 90,
                // 硬编码类名（优先）
                className = "com.tencent.mm.storage.MsgInfoStorage",
                methodName = "insert",
                // DexKit 特征（备用）
                dexKitMatcher = DexKitMatcher(
                    searchPackages = listOf("com.tencent.mm.storage"),
                    declaredClass = "com.tencent.mm.storage.*MsgInfoStorage",
                    methodName = "insert",
                    usingStrings = listOf("msg", "MsgInfo")
                ),
                callback = object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam?) {
                        param?.args?.forEach { arg ->
                            if (arg != null) {
                                Log.d(TAG, "消息存储插入: ${arg.javaClass.name}")
                            }
                        }
                    }
                }
            )
        )

        // ========== 3. 设置页面 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "settings_ui_oncreate",
                type = HookType.METHOD,
                isEnabled = true,
                priority = 80,
                classNamePattern = "com.tencent.mm.plugin.setting.ui.setting.SettingsUI",
                methodNamePattern = "onCreate",
                callback = object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam?) {
                        Log.d(TAG, "设置页面 onCreate 被调用")
                    }
                },
                paramTypes = arrayOf(android.os.Bundle::class.java)
            )
        )

        // ========== 4. 新设置页面 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "main_settings_ui_oncreate",
                type = HookType.METHOD,
                isEnabled = true,
                priority = 80,
                classNamePattern = "com.tencent.mm.plugin.setting.ui.setting.MainSettingsUI",
                methodNamePattern = "onCreate",
                callback = object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam?) {
                        Log.d(TAG, "新设置页面 onCreate 被调用")
                    }
                },
                paramTypes = arrayOf(android.os.Bundle::class.java)
            )
        )

        // ========== 5. 红包相关类 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "luckymoney_receiver",
                type = HookType.CLASS,
                isEnabled = true,
                priority = 70,
                classNamePattern = "com.tencent.mm.plugin.luckymoney.*",
                callback = object : XC_MethodHook() {}
            )
        )

        // ========== 6. 数据库操作 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "database_insert",
                type = HookType.METHOD,
                isEnabled = false, // 默认禁用，性能考虑
                priority = 60,
                classNamePattern = "com.tencent.mm.storage.*",
                methodNamePattern = "insert",
                callback = object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam?) {
                        Log.v(TAG, "数据库插入操作")
                    }
                }
            )
        )

        // ========== 7. 网络请求 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "http_request",
                type = HookType.METHOD,
                isEnabled = false, // 默认禁用
                priority = 50,
                classNamePattern = "com.tencent.mm.network.*",
                methodNamePattern = "request",
                callback = object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam?) {
                        Log.v(TAG, "网络请求")
                    }
                }
            )
        )

        // ========== 8. 消息通知 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "notification_show",
                type = HookType.METHOD,
                isEnabled = true,
                priority = 85,
                classNamePattern = "com.tencent.mm.booter.notification.*",
                methodNamePattern = "notify",
                callback = object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam?) {
                        Log.d(TAG, "消息通知显示")
                    }
                }
            )
        )

        // ========== 9. 聊天界面 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "chatting_ui_oncreate",
                type = HookType.METHOD,
                isEnabled = true,
                priority = 75,
                classNamePattern = "com.tencent.mm.ui.chatting.ChattingUI",
                methodNamePattern = "onCreate",
                callback = object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam?) {
                        Log.d(TAG, "聊天界面 onCreate 被调用")
                    }
                },
                paramTypes = arrayOf(android.os.Bundle::class.java)
            )
        )

        // ========== 10. 联系人相关 Hook ==========
        predefinedHooks.add(
            HookItem(
                id = "contact_info",
                type = HookType.CLASS,
                isEnabled = true,
                priority = 65,
                classNamePattern = "com.tencent.mm.storage.ContactInfo",
                callback = object : XC_MethodHook() {}
            )
        )

        Log.i(TAG, "📋 预定义 Hook 项已加载: ${predefinedHooks.size} 个")
    }

    /**
     * 将所有预定义的 Hook 项注册到 HookItemLoader
     */
    fun registerAllToLoader() {
        Log.i(TAG, "📝 开始注册 Hook 项到 HookItemLoader...")

        var registeredCount = 0
        predefinedHooks.forEach { item ->
            try {
                HookItemLoader.registerHookItem(item)
                registeredCount++
            } catch (e: Exception) {
                Log.e(TAG, "❌ 注册 Hook 项失败: ${item.id}", e)
            }
        }

        Log.i(TAG, "✅ 已注册 $registeredCount/${predefinedHooks.size} 个 Hook 项到 Loader")
    }

    /**
     * 添加自定义 Hook 项
     */
    fun addCustomHook(item: HookItem) {
        predefinedHooks.add(item)
        HookItemLoader.registerHookItem(item)
        Log.d(TAG, "➕ 添加自定义 Hook: ${item.id}")
    }

    /**
     * 移除 Hook 项
     */
    fun removeHook(id: String) {
        predefinedHooks.removeAll { it.id == id }
        Log.d(TAG, "➖ 移除 Hook: $id")
    }

    /**
     * 启用 Hook 项
     */
    fun enableHook(id: String) {
        val item = predefinedHooks.find { it.id == id }
        if (item != null) {
            val newItem = item.copy(isEnabled = true)
            predefinedHooks[predefinedHooks.indexOf(item)] = newItem
            Log.d(TAG, "✅ 启用 Hook: $id")
        }
    }

    /**
     * 禁用 Hook 项
     */
    fun disableHook(id: String) {
        val item = predefinedHooks.find { it.id == id }
        if (item != null) {
            val newItem = item.copy(isEnabled = false)
            predefinedHooks[predefinedHooks.indexOf(item)] = newItem
            Log.d(TAG, "❌ 禁用 Hook: $id")
        }
    }

    /**
     * 获取所有 Hook 项
     */
    fun getAllHooks(): List<HookItem> {
        return predefinedHooks.toList()
    }

    /**
     * 获取已启用的 Hook 项
     */
    fun getEnabledHooks(): List<HookItem> {
        return predefinedHooks.filter { it.isEnabled }
    }

    /**
     * 获取 Hook 项数量
     */
    fun getHookCount(): Int = predefinedHooks.size

    /**
     * 获取已启用的 Hook 项数量
     */
    fun getEnabledHookCount(): Int = predefinedHooks.count { it.isEnabled }

    /**
     * 获取统计信息
     */
    data class HookStats(
        val totalHooks: Int,
        val enabledHooks: Int,
        val disabledHooks: Int,
        val byType: Map<HookType, Int>
    )

    fun getStats(): HookStats {
        return HookStats(
            totalHooks = getHookCount(),
            enabledHooks = getEnabledHookCount(),
            disabledHooks = getHookCount() - getEnabledHookCount(),
            byType = predefinedHooks.groupingBy { it.type }.eachCount()
        )
    }

    /**
     * 打印统计信息
     */
    fun printStats() {
        val stats = getStats()
        Log.i(TAG, "╔══════════════════════════════════════════════════════════╗")
        Log.i(TAG, "║              HookRegistry 统计信息                       ║")
        Log.i(TAG, "╚══════════════════════════════════════════════════════════╝")
        Log.i(TAG, "📊 总 Hook 项: ${stats.totalHooks}")
        Log.i(TAG, "📊 已启用: ${stats.enabledHooks}")
        Log.i(TAG, "📊 已禁用: ${stats.disabledHooks}")

        stats.byType.forEach { (type, count) ->
            val enabled = predefinedHooks.count { it.type == type && it.isEnabled }
            Log.i(TAG, "   $type: $count (启用: $enabled)")
        }
    }
}