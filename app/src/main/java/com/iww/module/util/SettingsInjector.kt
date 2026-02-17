package com.iww.module.util

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import com.iww.module.core.config.ConfigManager
import com.iww.module.core.constants.Constants
import com.iww.module.dexkit.DexKit
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import org.luckypray.dexkit.DexKitBridge
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * 微信设置页面注入器
 *
 * 参考 WeKit 实现，使用 DexKit 动态查找方法，实现多版本兼容
 */
object SettingsInjector {

    private const val TAG = "Iww-Xposed"
    private const val KEY_IWW_ENTRY = "iww_settings_entry"
    private const val TITLE_IWW_ENTRY = "Iww 模块"
    private const val MENU_ID_IWW = 11451419

    // 缓存找到的方法
    private var setKeyMethod: Method? = null
    private var setTitleMethod: Method? = null
    private var getKeyMethod: Method? = null
    private var addPrefMethod: Method? = null

    // 标记是否已初始化
    private var initialized = false
    private var methodsLoaded = false

    // 待处理的 Activity 列表（使用 WeakReference 防止内存泄漏）
    private val pendingActivities = mutableListOf<WeakReference<Activity>>()
    private val injectedActivities = mutableSetOf<String>()

    /**
     * 初始化注入器
     */
    fun init(classLoader: ClassLoader) {
        Log.i(TAG, "=========== SettingsInjector 初始化 ===========")

        // 尝试从缓存加载方法
        loadMethodsFromCache(classLoader)

        // Hook 旧版 SettingsUI
        hookLegacySettings(classLoader)

        // Hook 新版 MainSettingsUI
        hookNewSettings(classLoader)

        Log.i(TAG, "✅ SettingsInjector 初始化完成")
    }

    /**
     * 使用 DexKit 查找方法
     */
    fun findMethodsWithDexKit(dexKit: DexKitBridge, classLoader: ClassLoader) {
        Log.i(TAG, "🔍 使用 DexKit 查找 Preference 方法...")

        try {
            val clsPref = XposedHelpers.findClass(
                "com.tencent.mm.ui.base.preference.Preference",
                classLoader
            )

            // 1. 查找 setKey 方法 - 使用 usingStrings 定位
            val setKeyCandidates = dexKit.findMethod {
                searchPackages("com.tencent.mm.ui.base.preference")
                matcher {
                    declaredClass = "com.tencent.mm.ui.base.preference.Preference"
                    returnType = "void"
                    paramTypes("java.lang.String")
                    usingStrings("Preference")
                }
            }

            val targetSetKey = setKeyCandidates.firstOrNull()
            if (targetSetKey != null) {
                setKeyMethod = XposedHelpers.findMethodExact(
                    targetSetKey.className,
                    classLoader,
                    targetSetKey.methodName,
                    String::class.java
                )
                Log.i(TAG, "✅ 找到 setKey 方法: ${targetSetKey.methodName}")

                ConfigManager.saveMethod(
                    "Preference_setKey",
                    com.iww.module.core.config.MethodInfo(
                        className = targetSetKey.className,
                        methodName = targetSetKey.methodName,
                        returnType = "void",
                        parameters = listOf("java.lang.String")
                    )
                )
            }

            // 2. 查找 setTitle 方法 - 参数为 CharSequence
            val setTitleCandidates = dexKit.findMethod {
                searchPackages("com.tencent.mm.ui.base.preference")
                matcher {
                    declaredClass = "com.tencent.mm.ui.base.preference.Preference"
                    returnType = "void"
                    paramTypes("java.lang.CharSequence")
                }
            }

            if (setTitleCandidates.isNotEmpty()) {
                val target = setTitleCandidates.last() // 使用最后一个，通常是 setTitle
                setTitleMethod = XposedHelpers.findMethodExact(
                    target.className,
                    classLoader,
                    target.methodName,
                    CharSequence::class.java
                )
                Log.i(TAG, "✅ 找到 setTitle 方法: ${target.methodName}")

                ConfigManager.saveMethod(
                    "Preference_setTitle",
                    com.iww.module.core.config.MethodInfo(
                        className = target.className,
                        methodName = target.methodName,
                        returnType = "void",
                        parameters = listOf("java.lang.CharSequence")
                    )
                )
            }

            // 3. 查找 getKey 方法 - 无参数，返回 String
            val getKeyCandidates = dexKit.findMethod {
                searchPackages("com.tencent.mm.ui.base.preference")
                matcher {
                    declaredClass = "com.tencent.mm.ui.base.preference.Preference"
                    paramCount = 0
                    returnType = "java.lang.String"
                }
            }

            val targetGetKey = getKeyCandidates.firstOrNull { it.methodName != "toString" }
            if (targetGetKey != null) {
                getKeyMethod = XposedHelpers.findMethodExact(
                    targetGetKey.className,
                    classLoader,
                    targetGetKey.methodName
                )
                Log.i(TAG, "✅ 找到 getKey 方法: ${targetGetKey.methodName}")

                ConfigManager.saveMethod(
                    "Preference_getKey",
                    com.iww.module.core.config.MethodInfo(
                        className = targetGetKey.className,
                        methodName = targetGetKey.methodName,
                        returnType = "java.lang.String",
                        parameters = emptyList()
                    )
                )
            }

            // 4. 查找 Adapter 类和 addPreference 方法
            val adapterClass = dexKit.findClass {
                searchPackages("com.tencent.mm.ui.base.preference")
                matcher {
                    superClass = "android.widget.BaseAdapter"
                    methods {
                        add {
                            modifiers = Modifier.PUBLIC
                            name = "getView"
                            paramCount = 3
                        }
                        add {
                            name = "<init>"
                            paramCount = 3
                        }
                    }
                }
            }.singleOrNull()

            if (adapterClass != null) {
                val addPrefCandidates = dexKit.findMethod {
                    searchPackages("com.tencent.mm.ui.base.preference")
                    matcher {
                        declaredClass = adapterClass.name
                        paramTypes("com.tencent.mm.ui.base.preference.Preference", "int")
                        returnType = "void"
                    }
                }

                val targetAddPref = addPrefCandidates.firstOrNull()
                if (targetAddPref != null) {
                    addPrefMethod = XposedHelpers.findMethodExact(
                        targetAddPref.className,
                        classLoader,
                        targetAddPref.methodName,
                        clsPref,
                        Int::class.javaPrimitiveType
                    )
                    Log.i(TAG, "✅ 找到 addPreference 方法: ${targetAddPref.methodName} in ${targetAddPref.className}")

                    ConfigManager.saveMethod(
                        "PreferenceAdapter_addPreference",
                        com.iww.module.core.config.MethodInfo(
                            className = targetAddPref.className,
                            methodName = targetAddPref.methodName,
                            returnType = "void",
                            parameters = listOf("com.tencent.mm.ui.base.preference.Preference", "int")
                        )
                    )
                }
            }

            initialized = true
            methodsLoaded = true
            Log.i(TAG, "✅ DexKit 方法查找完成")

            // 处理待注入的 Activity
            processPendingActivities(classLoader)

        } catch (e: Throwable) {
            Log.e(TAG, "❌ DexKit 查找方法失败", e)
        }
    }

    /**
     * 处理待注入的 Activity
     */
    private fun processPendingActivities(classLoader: ClassLoader) {
        // 先清理已回收的引用
        pendingActivities.removeAll { it.get() == null }
        
        if (pendingActivities.isEmpty()) return

        Log.i(TAG, "🔄 处理 ${pendingActivities.size} 个待注入 Activity...")

        val iterator = pendingActivities.iterator()
        while (iterator.hasNext()) {
            val activityRef = iterator.next()
            val activity = activityRef.get()
            
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                iterator.remove()
                continue
            }
            
            val activityKey = "${activity.javaClass.name}@${activity.hashCode()}"

            // 检查是否已经注入过
            if (injectedActivities.contains(activityKey)) {
                Log.d(TAG, "Activity 已注入过，跳过: $activityKey")
                iterator.remove()
                continue
            }

            try {
                Log.i(TAG, "🔄 延迟注入到 ${activity.javaClass.name}...")
                val success = injectLegacyEntry(activity, classLoader, "delayed")
                if (success) {
                    injectedActivities.add(activityKey)
                    iterator.remove()
                    Log.i(TAG, "✅ 延迟注入成功: ${activity.javaClass.name}")
                }
            } catch (e: Throwable) {
                Log.w(TAG, "⚠️ 延迟注入失败: ${e.message}")
            }
        }

        Log.i(TAG, "🔄 待注入 Activity 处理完成，剩余: ${pendingActivities.size}")
    }

    /**
     * 从配置加载方法
     */
    private fun loadMethodsFromCache(classLoader: ClassLoader) {
        Log.i(TAG, "📖 从配置加载方法...")

        try {
            val setKeyInfo = ConfigManager.getMethod("Preference_setKey")
            if (setKeyInfo != null) {
                setKeyMethod = XposedHelpers.findMethodExact(
                    setKeyInfo.className,
                    classLoader,
                    setKeyInfo.methodName,
                    String::class.java
                )
                Log.i(TAG, "✅ 从配置加载 setKey: ${setKeyInfo.methodName}")
            }

            val setTitleInfo = ConfigManager.getMethod("Preference_setTitle")
            if (setTitleInfo != null) {
                setTitleMethod = XposedHelpers.findMethodExact(
                    setTitleInfo.className,
                    classLoader,
                    setTitleInfo.methodName,
                    CharSequence::class.java
                )
                Log.i(TAG, "✅ 从配置加载 setTitle: ${setTitleInfo.methodName}")
            }

            val getKeyInfo = ConfigManager.getMethod("Preference_getKey")
            if (getKeyInfo != null) {
                getKeyMethod = XposedHelpers.findMethodExact(
                    getKeyInfo.className,
                    classLoader,
                    getKeyInfo.methodName
                )
                Log.i(TAG, "✅ 从配置加载 getKey: ${getKeyInfo.methodName}")
            }

            val addPrefInfo = ConfigManager.getMethod("PreferenceAdapter_addPreference")
            if (addPrefInfo != null) {
                val clsPref = XposedHelpers.findClass("com.tencent.mm.ui.base.preference.Preference", classLoader)
                addPrefMethod = XposedHelpers.findMethodExact(
                    addPrefInfo.className,
                    classLoader,
                    addPrefInfo.methodName,
                    clsPref,
                    Int::class.javaPrimitiveType
                )
                Log.i(TAG, "✅ 从配置加载 addPreference: ${addPrefInfo.methodName}")
            }

            if (setKeyMethod != null && setTitleMethod != null && getKeyMethod != null) {
                initialized = true
                methodsLoaded = true
                Log.i(TAG, "✅ 所有方法已从配置加载")
            }

        } catch (e: Throwable) {
            Log.w(TAG, "从配置加载方法失败: ${e.message}")
        }
    }

    /**
     * Hook 旧版设置页面 (SettingsUI)
     */
    private fun hookLegacySettings(classLoader: ClassLoader) {
        try {
            val clsSettingsUI = try {
                XposedHelpers.findClass(Constants.CLAZZ_SETTINGS_UI, classLoader)
            } catch (_: Throwable) {
                Log.w(TAG, "SettingsUI 类不存在，跳过旧版 Hook")
                return
            }

            Log.i(TAG, "开始 Hook 旧版 SettingsUI: ${Constants.CLAZZ_SETTINGS_UI}")

            // Hook onCreate 方法
            try {
                XposedHelpers.findAndHookMethod(
                    clsSettingsUI,
                    "onCreate",
                    android.os.Bundle::class.java,
                    object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam?) {
                            val activity = param?.thisObject as? Activity ?: return
                            Log.i(TAG, "[SettingsUI] onCreate 执行后: ${activity.javaClass.name}")
                        }
                    }
                )
                Log.i(TAG, "✅ Hook onCreate 成功")
            } catch (e: Throwable) {
                Log.w(TAG, "Hook onCreate 失败: ${e.message}")
            }

            // Hook initView 方法
            try {
                val initViewMethod = XposedHelpers.findMethodExact(clsSettingsUI, "initView", *arrayOf<Class<*>>())
                XposedBridge.hookMethod(initViewMethod, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam?) {
                        val activity = param?.thisObject as? Activity ?: return
                        Log.i(TAG, "[SettingsUI] initView 执行后: ${activity.javaClass.name}")
                        injectLegacyEntry(activity, classLoader, "initView")
                    }
                })
                Log.i(TAG, "✅ Hook initView 成功")
            } catch (e: Throwable) {
                Log.w(TAG, "Hook initView 失败: ${e.message}")
            }

            // Hook onResume 方法（作为备选注入点）
            try {
                XposedHelpers.findAndHookMethod(
                    clsSettingsUI,
                    "onResume",
                    object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam?) {
                            val activity = param?.thisObject as? Activity ?: return
                            Log.i(TAG, "[SettingsUI] onResume 执行后: ${activity.javaClass.name}")
                            activity.window?.decorView?.postDelayed({
                                injectLegacyEntry(activity, classLoader, "onResume")
                            }, 350)
                        }
                    }
                )
                Log.i(TAG, "✅ Hook onResume 成功")
            } catch (e: Throwable) {
                Log.w(TAG, "Hook onResume 失败: ${e.message}")
            }

            // Hook onPreferenceTreeClick 处理点击事件
            hookPreferenceClick(clsSettingsUI, classLoader)

            Log.i(TAG, "✅ 旧版 SettingsUI Hook 完成")

        } catch (t: Throwable) {
            Log.e(TAG, "旧版 SettingsUI Hook 失败", t)
        }
    }

    /**
     * Hook 新版设置页面 (MainSettingsUI)
     */
    private fun hookNewSettings(classLoader: ClassLoader) {
        try {
            // 检查新版 UI 是否存在
            try {
                XposedHelpers.findClass(Constants.CLAZZ_MAIN_SETTINGS_UI, classLoader)
            } catch (_: Throwable) {
                Log.w(TAG, "MainSettingsUI 类不存在，跳过新版 Hook")
                return
            }

            Log.i(TAG, "开始 Hook 新版 MainSettingsUI: ${Constants.CLAZZ_MAIN_SETTINGS_UI}")

            // 获取 MainSettingsUI 类
            val clsMainSettingsUI = XposedHelpers.findClass(Constants.CLAZZ_MAIN_SETTINGS_UI, classLoader)

            // Hook onCreate 方法
            try {
                XposedHelpers.findAndHookMethod(
                    clsMainSettingsUI,
                    "onCreate",
                    android.os.Bundle::class.java,
                    object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam?) {
                            val activity = param?.thisObject as? Activity ?: return
                            Log.i(TAG, "[MainSettingsUI] onCreate 执行后: ${activity.javaClass.name}")
                        }
                    }
                )
                Log.i(TAG, "✅ Hook MainSettingsUI onCreate 成功")
            } catch (e: Throwable) {
                Log.w(TAG, "Hook MainSettingsUI onCreate 失败: ${e.message}")
            }

            // 获取基类 MMActivity
            val clsMMActivity = XposedHelpers.findClass(Constants.CLAZZ_MMActivity, classLoader)

            // Hook onCreateOptionsMenu
            try {
                val mOnCreateOptionsMenu = XposedHelpers.findMethodExact(
                    clsMMActivity,
                    "onCreateOptionsMenu",
                    Menu::class.java
                )

                XposedBridge.hookMethod(mOnCreateOptionsMenu, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam?) {
                        val activity = param?.thisObject ?: return
                        // 检查是否是 MainSettingsUI
                        if (activity.javaClass.name != Constants.CLAZZ_MAIN_SETTINGS_UI) return

                        val menu = param.args[0] as? Menu ?: return
                        // 防止重复添加
                        if (menu.findItem(MENU_ID_IWW) == null) {
                            menu.add(0, MENU_ID_IWW, 0, TITLE_IWW_ENTRY)
                                .setIcon(android.R.drawable.ic_menu_preferences)
                            Log.i(TAG, "✅ 在新版设置页面注入菜单项")
                        }
                    }
                })
                Log.i(TAG, "✅ Hook onCreateOptionsMenu 成功")
            } catch (e: Throwable) {
                Log.w(TAG, "Hook onCreateOptionsMenu 失败: ${e.message}")
            }

            // Hook onOptionsItemSelected 处理点击
            try {
                val mOnOptionsItemSelected = XposedHelpers.findMethodExact(
                    clsMMActivity,
                    "onOptionsItemSelected",
                    MenuItem::class.java
                )

                XposedBridge.hookMethod(mOnOptionsItemSelected, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam?) {
                        val activity = param?.thisObject as? Activity ?: return
                        // 检查是否是 MainSettingsUI
                        if (activity.javaClass.name != Constants.CLAZZ_MAIN_SETTINGS_UI) return

                        val item = param.args[0] as? MenuItem ?: return
                        if (item.itemId == MENU_ID_IWW) {
                            openSettingsActivity(activity)
                            param.result = true // 消费事件
                        }
                    }
                })
                Log.i(TAG, "✅ Hook onOptionsItemSelected 成功")
            } catch (e: Throwable) {
                Log.w(TAG, "Hook onOptionsItemSelected 失败: ${e.message}")
            }

            Log.i(TAG, "✅ 新版 MainSettingsUI Hook 完成")

        } catch (t: Throwable) {
            Log.e(TAG, "新版 MainSettingsUI Hook 失败", t)
        }
    }

    /**
     * 注入到旧版设置页面
     */
    private fun injectLegacyEntry(activity: Activity, classLoader: ClassLoader, stage: String): Boolean {
        val activityKey = "${activity.javaClass.name}@${activity.hashCode()}"

        // 检查是否已经注入过
        if (injectedActivities.contains(activityKey)) {
            Log.d(TAG, "Activity 已注入过，跳过: $activityKey")
            return true
        }

        // 检查方法是否已初始化
        if (!initialized || setKeyMethod == null || setTitleMethod == null) {
            // 如果不是延迟注入阶段，添加到待处理列表
            if (!stage.startsWith("delayed_")) {
                val alreadyPending = pendingActivities.any { 
                    it.get()?.javaClass?.name == activity.javaClass.name 
                }
                if (!alreadyPending) {
                    pendingActivities.add(WeakReference(activity))
                    Log.i(TAG, "⏳ 方法未初始化，添加到待处理列表: ${activity.javaClass.name} (stage=$stage)")
                }
            } else {
                Log.w(TAG, "延迟注入时方法仍未初始化，跳过: ${activity.javaClass.name}")
            }
            return false
        }

        return try {
            Log.i(TAG, "========== 开始注入到 ${activity.javaClass.name} (stage=$stage) ==========")

            // 1. 创建 IconPreference 实例
            val clsIconPref = XposedHelpers.findClass(Constants.CLAZZ_ICON_PREFERENCE, classLoader)
            val prefInstance = XposedHelpers.newInstance(clsIconPref, activity as Context)
            Log.d(TAG, "✅ 创建 IconPreference 实例成功")

            // 2. 设置 key 和 title
            setKeyMethod?.invoke(prefInstance, KEY_IWW_ENTRY)
            setTitleMethod?.invoke(prefInstance, TITLE_IWW_ENTRY)
            Log.d(TAG, "✅ 设置 key 和 title 成功")

            // 3. 获取 PreferenceScreen
            val prefScreen = XposedHelpers.callMethod(activity, "getPreferenceScreen")
                ?: throw IllegalStateException("PreferenceScreen is null")
            Log.d(TAG, "✅ 获取 PreferenceScreen 成功: ${prefScreen.javaClass.name}")

            // 4. 检查是否已存在
            if (hasExistingEntry(prefScreen)) {
                Log.d(TAG, "设置项已存在，跳过注入")
                return true
            }

            // 5. 解析 addPreference 调用
            val (receiver, method) = resolveAddPrefInvocation(activity, prefScreen, prefInstance)
                ?: throw IllegalStateException("无法解析 addPreference 调用")

            // 6. 执行注入
            method.isAccessible = true
            method.invoke(receiver, prefInstance, 0)
            notifyDataSetChanged(receiver, prefScreen)

            // 标记为已注入
            injectedActivities.add(activityKey)
            Log.i(TAG, "✅ 注入成功 (stage=$stage)")
            true

        } catch (e: Throwable) {
            Log.e(TAG, "❌ 注入失败 (stage=$stage): ${e.message}", e)
            false
        }
    }

    /**
     * 检查是否已存在设置项
     */
    private fun hasExistingEntry(prefScreen: Any): Boolean {
        val findPref = prefScreen.javaClass.methods.firstOrNull {
            it.name == "findPreference" &&
                    it.parameterTypes.size == 1 &&
                    it.parameterTypes[0] == String::class.java
        }
        return try {
            val result = findPref?.invoke(prefScreen, KEY_IWW_ENTRY)
            result != null
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * 解析 addPreference 调用
     */
    private fun resolveAddPrefInvocation(
        activity: Activity,
        prefScreen: Any,
        prefInstance: Any
    ): Pair<Any, Method>? {
        // 方法1: 直接使用 addPrefMethod
        addPrefMethod?.let { method ->
            if (method.declaringClass.isInstance(prefScreen)) {
                return prefScreen to method
            }
        }

        // 方法2: 从 Activity 字段查找 receiver
        val receiver = findReceiverFromActivity(activity, addPrefMethod?.declaringClass)
        if (receiver != null && addPrefMethod != null) {
            return receiver to addPrefMethod!!
        }

        // 方法3: 使用反射查找 addPreference 方法
        val fallbackMethod = findAddPreferenceMethod(prefScreen, prefInstance)
        if (fallbackMethod != null) {
            return prefScreen to fallbackMethod
        }

        return null
    }

    /**
     * 从 Activity 字段查找 receiver
     */
    private fun findReceiverFromActivity(activity: Activity, declaringClass: Class<*>?): Any? {
        if (declaringClass == null) return null

        var cls: Class<*>? = activity.javaClass
        while (cls != null) {
            cls.declaredFields.forEach { field ->
                try {
                    field.isAccessible = true
                    val value = field.get(activity) ?: return@forEach
                    if (declaringClass.isInstance(value)) {
                        Log.w(TAG, "从 Activity 字段找到 receiver: ${field.name} = ${value.javaClass.name}")
                        return value
                    }
                } catch (_: Throwable) {
                    // ignore
                }
            }
            cls = cls.superclass
        }
        return null
    }

    /**
     * 查找 addPreference 方法
     */
    private fun findAddPreferenceMethod(target: Any, prefInstance: Any): Method? {
        val prefClass = prefInstance.javaClass
        val candidates = target.javaClass.methods + target.javaClass.declaredMethods
        return candidates.firstOrNull { method ->
            val params = method.parameterTypes
            if (params.size != 2) return@firstOrNull false
            val firstMatch = params[0].isAssignableFrom(prefClass)
            val secondMatch = params[1] == Int::class.javaPrimitiveType || params[1] == Int::class.java
            method.returnType == Void.TYPE && firstMatch && secondMatch
        }?.also {
            Log.w(TAG, "使用备选 addPreference 方法: ${it.declaringClass.name}#${it.name}")
        }
    }

    /**
     * 刷新列表
     */
    private fun notifyDataSetChanged(vararg targets: Any) {
        targets.forEach { target ->
            try {
                val method = target.javaClass.methods.firstOrNull {
                    it.name == "notifyDataSetChanged" && it.parameterTypes.isEmpty()
                } ?: return@forEach
                method.isAccessible = true
                method.invoke(target)
                return
            } catch (_: Throwable) {
                // ignore
            }
        }
    }

    /**
     * Hook Preference 点击事件
     */
    private fun hookPreferenceClick(cls: Class<*>, classLoader: ClassLoader) {
        try {
            val methods = cls.methods + cls.declaredMethods
            val targetMethods = methods.filter { it.name == "onPreferenceTreeClick" }

            if (targetMethods.isEmpty()) {
                Log.w(TAG, "未找到 onPreferenceTreeClick 方法")
                return
            }

            for (method in targetMethods) {
                try {
                    XposedBridge.hookMethod(method, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam?) {
                            if (param?.args?.size ?: 0 < 2) return
                            val preference = param?.args?.get(1) ?: return

                            // 使用 getKey 方法获取 key
                            val key = try {
                                getKeyMethod?.invoke(preference) as? String
                            } catch (e: Throwable) {
                                Log.e(TAG, "获取 key 失败: ${e.message}")
                                null
                            }

                            Log.d(TAG, "onPreferenceTreeClick: key = $key")

                            if (KEY_IWW_ENTRY == key) {
                                val activity = param.thisObject as Activity
                                openSettingsActivity(activity)
                                param.result = true
                            }
                        }
                    })
                    Log.i(TAG, "✅ Hook onPreferenceTreeClick 成功")
                } catch (e: Throwable) {
                    Log.w(TAG, "Hook onPreferenceTreeClick 失败: ${e.message}")
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Hook onPreferenceTreeClick 失败: ${e.message}")
        }
    }

    /**
     * 打开设置页面
     */
    private fun openSettingsActivity(activity: Activity) {
        // 使用纯代码布局版本，避免 XML 布局 ID 问题
        com.iww.module.ui.SettingsDialog.show(activity)
    }
}
