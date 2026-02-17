package com.iww.module.dexkit.search

import android.util.Log
import com.iww.module.core.constants.Constants
import com.iww.module.dexkit.ClassSearchConfig
import com.iww.module.dexkit.model.DexClassInfo

/**
 * 类搜索器
 *
 * 负责根据配置条件搜索类
 */
class ClassSearcher(private val classLoader: ClassLoader) {

    private val TAG = "Iww-Dexkit"

    /**
     * 执行搜索
     */
    fun search(config: ClassSearchConfig): List<DexClassInfo> {
        val results = mutableListOf<DexClassInfo>()

        Log.i(TAG, "╔══════════════════════════════════════════════════════════╗")
        Log.i(TAG, "║                 开始搜索类                               ║")
        Log.i(TAG, "╚══════════════════════════════════════════════════════════╝")
        Log.i(TAG, "🔍 搜索条件:")
        if (config.packageName.isNotEmpty()) Log.i(TAG, "   包名: ${config.packageName}")
        if (config.exactName.isNotEmpty()) Log.i(TAG, "   精确匹配: ${config.exactName}")
        if (config.nameContains.isNotEmpty()) Log.i(TAG, "   包含: ${config.nameContains}")
        if (config.nameStartsWith.isNotEmpty()) Log.i(TAG, "   开头: ${config.nameStartsWith}")
        if (config.nameEndsWith.isNotEmpty()) Log.i(TAG, "   结尾: ${config.nameEndsWith}")

        try {
            // 获取所有类名
            val allClasses = getAllClasses()
            Log.i(TAG, "📚 候选类总数: ${allClasses.size}")

            var checkedCount = 0
            for (className in allClasses) {
                checkedCount++
                if (matchesConfig(className, config)) {
                    val info = createClassInfo(className)
                    if (info != null) {
                        results.add(info)
                        Log.d(TAG, "✅ 匹配: $className")
                    }
                }
            }

            Log.i(TAG, "📊 检查: $checkedCount, 匹配: ${results.size}")
            Log.i(TAG, "✅ 类搜索完成")
        } catch (e: Exception) {
            Log.e(TAG, "❌ 搜索失败", e)
        }

        return results
    }

    /**
     * 检查类名是否匹配配置
     */
    private fun matchesConfig(className: String, config: ClassSearchConfig): Boolean {
        // 检查包名
        if (config.packageName.isNotEmpty()) {
            if (!className.contains(config.packageName)) {
                return false
            }
        }

        // 检查精确匹配
        if (config.exactName.isNotEmpty()) {
            return className == config.exactName ||
                   className.substringAfterLast('.') == config.exactName
        }

        // 检查包含
        if (config.nameContains.isNotEmpty()) {
            if (!className.contains(config.nameContains)) {
                return false
            }
        }

        // 检查前缀
        if (config.nameStartsWith.isNotEmpty()) {
            if (!className.startsWith(config.nameStartsWith) &&
                !className.substringAfterLast('.').startsWith(config.nameStartsWith)) {
                return false
            }
        }

        // 检查后缀
        if (config.nameEndsWith.isNotEmpty()) {
            if (!className.endsWith(config.nameEndsWith)) {
                return false
            }
        }

        return true
    }

    /**
     * 创建类信息
     */
    private fun createClassInfo(className: String): DexClassInfo? {
        return try {
            val clazz = classLoader.loadClass(className)

            DexClassInfo(
                name = className,
                isInterface = clazz.isInterface,
                isAbstract = java.lang.reflect.Modifier.isAbstract(clazz.modifiers),
                superClass = clazz.superclass?.name ?: "",
                interfaces = clazz.interfaces.map { it.name }
            )
        } catch (e: Exception) {
            Log.w(TAG, "❌ 无法加载类: $className")
            null
        }
    }

    /**
     * 获取所有类名
     *
     * 使用 Constants 中的常量作为基础，
     * 并添加其他常用的微信类
     */
    private fun getAllClasses(): List<String> {
        Log.d(TAG, "📖 获取候选类列表...")

        // 使用 Constants 中的常量 + 其他常用类
        val classes = mutableListOf(
            // Constants 中的核心类
            Constants.CLAZZ_WECHAT_LAUNCHER_UI,
            Constants.CLAZZ_MMActivity,
            Constants.CLAZZ_BASE_APPLICATION,
            Constants.CLAZZ_MM_APPLICATION_LIKE,
            Constants.CLAZZ_SETTINGS_UI,
            Constants.CLAZZ_MAIN_SETTINGS_UI,
            Constants.CLAZZ_ICON_PREFERENCE,
            Constants.CLAZZ_I_PREFERENCE_SCREEN,
            Constants.CLAZZ_PREFERENCE,

            // 其他常用类
            "com.tencent.mm.ui.MMFragmentActivity",
            "com.tencent.mm.ui.MMBaseActivity",
            "com.tencent.mm.ui.BaseActivity",
            "com.tencent.mm.ui.base.preference.MMPreference",

            // 应用相关
            "com.tencent.mm.app.ToolsProfile",
            "com.tencent.mm.app.ExDeviceProfile",
            "com.tencent.mm.app.PatchProfile",
            "com.tencent.mm.app.SandBoxProfile",

            // 设置相关
            "com.tencent.mm.plugin.setting.ui.setting.SettingsPersonalInfoUI",
            "com.tencent.mm.plugin.setting.ui.setting.SettingsAccountInfoUI",
            "com.tencent.mm.plugin.setting.ui.setting.SettingsNotificationUI",
            "com.tencent.mm.plugin.setting.ui.setting.SettingsPluginsUI",
            "com.tencent.mm.plugin.setting.ui.setting.SettingsPrivacyUI",
            "com.tencent.mm.plugin.setting.ui.setting.SettingsAboutMicroMsgUI",
            "com.tencent.mm.plugin.setting.ui.setting.SettingsChattingUI",
            "com.tencent.mm.plugin.setting.ui.setting.SettingsSafeUI",
            "com.tencent.mm.plugin.setting.ui.setting.SettingsManageUI",
            "com.tencent.mm.plugin.setting.ui.setting.NewSettingUI",

            // 联系人相关
            "com.tencent.mm.plugin.profile.ui.ContactInfoUI",
            "com.tencent.mm.ui.contact.AddressUI",
            "com.tencent.mm.ui.contact.ContactListUI",

            // 聊天相关
            "com.tencent.mm.ui.chatting.ChattingUI",
            "com.tencent.mm.ui.conversation.ConversationListView",
            "com.tencent.mm.ui.conversation.ConversationListUI",

            // 其他常用类
            "com.tencent.mm.ui.MainTabUI",
            "com.tencent.mm.ui.MainTabActivity",
            "com.tencent.mm.ui.HomeUI",
            "com.tencent.mm.ui.MMAppMgr",
            "com.tencent.mm.ui.MMFragment"
        )

        // 去重
        val uniqueClasses = classes.distinct()
        Log.d(TAG, "📚 候选类数量: ${uniqueClasses.size}")
        return uniqueClasses
    }
}
