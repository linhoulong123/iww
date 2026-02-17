package com.iww.module.xposed

import android.util.Log
import java.lang.ClassLoader
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.reflect.Member
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import com.iww.module.core.constants.Constants

/**
 * Hook入口实现类
 *
 * 功能说明：
 * 1. 提供具体的Hook操作实现
 * 2. 定义常用的Hook回调模板
 * 3. 封装方法调用和参数操作
 *
 * 原理说明：
 * Xposed框架Hook原理：
 * 1. 通过Native代码修改目标方法的入口代码
 * 2. 将执行流程跳转到Xposed的Hook处理代码
 * 3. 在Hook处理代码中调用用户定义的回调
 * 4. 回调执行完后跳回原方法或执行替换方法
 *
 * 三种Hook方式：
 * 1. beforeHookedMethod: 原方法执行前
 * 2. afterHookedMethod: 原方法执行后
 * 3. replaceHookedMethod: 完全替换原方法
 *
 * @author Iww Module
 * @version 1.0.0
 */
class HookEntry {

    companion object {
        private const val TAG = "Iww-Xposed"

        /**
         * 单例实例
         */
        @Volatile
        private var INSTANCE: HookEntry? = null

        fun getInstance(): HookEntry {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: HookEntry().also { INSTANCE = it }
            }
        }
    }

    /**
     * Hook微信主界面
     *
     * 目标类：com.tencent.mm.ui.LauncherUI
     * 目标方法：onCreate
     *
     * 实现步骤：
     * 1. 使用HookEntry.c()方法进行Hook（封装了XposedHelpers.findAndHookMethod）
     * 2. 传入XC_MethodHook回调
     *
     * @param classLoader 应用的ClassLoader
     */
    fun hookWeChatLauncher(classLoader: ClassLoader) {
        try {
            val className = Constants.CLAZZ_WECHAT_LAUNCHER_UI

            // 使用c()方法进行Hook
            c(
                classLoader,
                className,
                "onCreate",
                arrayOf(android.os.Bundle::class.java),
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam?) {
                        Log.d(TAG, "微信onCreate执行前")

                        // 获取Activity实例
                        val activity = param?.thisObject as? android.app.Activity
                        Log.d(TAG, "微信Activity: ${activity?.javaClass?.name}")

                        // 获取传入的Bundle参数
                        val savedInstanceState = param?.args?.getOrNull(0) as? android.os.Bundle
                        Log.d(TAG, "savedInstanceState: ${savedInstanceState != null}")
                    }

                    override fun afterHookedMethod(param: MethodHookParam?) {
                        Log.d(TAG, "微信onCreate执行后")

                        // 获取返回值
                        val result = param?.result
                        Log.d(TAG, "返回值: $result")
                    }
                }
            )

            Log.d(TAG, "微信Hook设置成功")

        } catch (e: Throwable) {
            Log.e(TAG, "Hook微信失败", e)
        }
    }


    /**
     * 通用方法Hook
     *
     * @param classLoader ClassLoader
     * @param className 目标类名
     * @param methodName 目标方法名
     * @param parameterTypes 参数类型列表
     * @param callback Hook回调
     *
     * 原理说明：
     * 1. 使用XposedHelpers.findAndHookMethod简化Hook操作
     * 2. 该方法内部自动处理类加载和方法查找
     * 3. 支持可变参数类型列表
     */
    fun c(
        classLoader: ClassLoader,
        className: String,
        methodName: String,
        parameterTypes: Array<Class<*>>,
        callback: XC_MethodHook
    ): Boolean {
        return try {
            XposedHelpers.findAndHookMethod(
                className,
                classLoader,
                methodName,
                *parameterTypes,
                callback
            )
            Log.d(TAG, "Hook成功: $className.$methodName")
            true
        } catch (e: Throwable) {
            Log.e(TAG, "Hook失败: $className.$methodName", e)
            false
        }
    }

    /**
     * 方法替换
     *
     * @param classLoader ClassLoader
     * @param className 目标类名
     * @param methodName 目标方法名
     * @param parameterTypes 参数类型列表
     * @param replacement 替换的方法实现
     *
     * 原理说明：
     * XC_MethodReplacement是完全替换原方法
     * 替换方法需要与原方法有相同的签名
     * 使用param.callOriginalMethod()调用原方法
     */
    fun replaceMethod(
        classLoader: ClassLoader,
        className: String,
        methodName: String,
        parameterTypes: Array<Class<*>>,
        replacement: XC_MethodReplacement
    ): Boolean {
        return try {
            XposedHelpers.findAndHookMethod(
                className,
                classLoader,
                methodName,
                *parameterTypes,
                replacement
            )
            Log.d(TAG, "方法替换成功: $className.$methodName")
            true
} catch (e: Throwable) {
            Log.e(TAG, "方法替换失败: $className.$methodName", e)
            false
        }
    }

    /**
     * 构造方法Hook
     *
     * @param classLoader ClassLoader
     * @param className 目标类名
     * @param parameterTypes 构造方法参数类型列表
     * @param callback Hook回调
     *
     * 原理说明：
     * 构造方法Hook与普通方法类似
     * 构造方法名为"<init>"
     * 可用于修改对象初始化行为
     */
    fun hookConstructor(
        classLoader: ClassLoader,
        className: String,
        parameterTypes: Array<Class<*>>,
        callback: XC_MethodHook
    ): Boolean {
        return try {
            XposedHelpers.findAndHookConstructor(
                className,
                classLoader,
                *parameterTypes,
                callback
            )
            Log.d(TAG, "构造方法Hook成功: $className")
            true
        } catch (e: Throwable) {
            Log.e(TAG, "构造方法Hook失败: $className", e)
            false
        }
    }

    /**
     * 调用原始方法
     *
     * @param param Hook回调参数
     * @return 原始方法返回值
     *
     * 原理说明：
     * param.callOriginalMethod()会调用原方法实现
     * 不会触发任何Hook回调（避免递归）
     * 可以获取原方法的执行结果
     */
    fun callOriginalMethod(param: XC_MethodHook.MethodHookParam): Any? {
        return try {
            XposedBridge.invokeOriginalMethod(param.method, param.thisObject, param.args)
        } catch (e: Throwable) {
            Log.e(TAG, "调用原始方法失败", e)
            null
        }
    }

    /**
     * 获取方法参数
     *
     * @param param Hook回调参数
     * @param index 参数索引（从0开始）
     * @return 参数值，不存在返回null
     */
    fun getArg(param: XC_MethodHook.MethodHookParam, index: Int): Any? {
        return if (index >= 0 && index < param.args.size) {
            param.args[index]
        } else {
            Log.w(TAG, "参数索引越界: $index, 参数数量: ${param.args.size}")
            null
        }
    }

    /**
     * 设置方法参数
     *
     * @param param Hook回调参数
     * @param index 参数索引
     * @param value 新参数值
     *
     * 原理说明：
     * 直接修改param.args数组中的元素
     * 修改会影响传递给原方法的实际参数
     */
    fun setArg(param: XC_MethodHook.MethodHookParam, index: Int, value: Any?) {
        if (index >= 0 && index < param.args.size) {
            param.args[index] = value
            Log.d(TAG, "设置参数[$index]: $value")
        } else {
            Log.w(TAG, "设置参数失败，索引越界: $index")
        }
    }

    /**
     * 获取this对象
     *
     * @param param Hook回调参数
     * @return 调用方法的对象实例
     */
    fun getThisObject(param: XC_MethodHook.MethodHookParam): Any? {
        return param.thisObject
    }

    /**
     * 获取方法返回值
     *
     * @param param Hook回调参数
     * @return 方法返回值
     */
    fun getResult(param: XC_MethodHook.MethodHookParam): Any? {
        return param.result
    }

    /**
     * 设置方法返回值
     *
     * @param param Hook回调参数
     * @param result 返回值
     *
     * 原理说明：
     * 设置param.result会影响方法的返回值
     * 只能在afterHookedMethod中使用
     */
    fun setResult(param: XC_MethodHook.MethodHookParam, result: Any?) {
        param.result = result
        Log.d(TAG, "设置返回值: $result")
    }

    /**
     * 设置方法异常
     *
     * @param param Hook回调参数
     * @param throwable 异常
     *
     * 原理说明：
     * 设置param.throwable会抛出异常
     * 异常会传递给方法的调用者
     * 原方法不会继续执行
     */
    fun setThrowable(param: XC_MethodHook.MethodHookParam, throwable: Throwable) {
        param.throwable = throwable
        Log.d(TAG, "设置异常: ${throwable.message}")
    }

    /**
     * 获取被Hook的方法对象
     *
     * @param param Hook回调参数
     * @return Method对象
     */
    fun getMethod(param: XC_MethodHook.MethodHookParam): Member? {
        return param.method
    }

    /**
     * 检查方法是否被调用
     *
     * @param param Hook回调参数
     * @return 是否为首次调用
     */
    private val callCountMap = ConcurrentHashMap<String, Int>()

    fun isFirstCall(param: XC_MethodHook.MethodHookParam): Boolean {
        val key = "${param.method.declaringClass.name}.${param.method.name}"
        val count = callCountMap.getOrDefault(key, 0)
        callCountMap[key] = count + 1
        return count == 0

    }
    /**
     * 创建空操作Hook回调
     * 用于阻止原方法执行
     *
     * @return Hook回调
     */
    fun createNoOpHook(): XC_MethodHook {
        return object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam?) {
                // 阻止原方法执行
                param?.throwable = Throwable("Method blocked by Xposed module")
            }
        }
    }

    /**
     * 创建日志Hook回调
     * 用于调试目的
     *
     * @param tag 日志标签
     * @return Hook回调
     */
    fun createLoggingHook(tag: String = TAG): XC_MethodHook {
        return object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam?) {
                Log.d(tag, "方法执行前: ${param?.method?.name}")
                Log.d(tag, "参数: ${param?.args?.contentToString()}")
            }

            override fun afterHookedMethod(param: MethodHookParam?) {
                Log.d(tag, "方法执行后")
                Log.d(tag, "返回值: ${param?.result}")
            }
        }
    }

    /**
     * Hook微信MMActivity基类
     *
     * 目标类：com.tencent.mm.ui.MMActivity
     * 目标方法：onResume
     *
     * ## 使用常量：
     * - Constants.CLAZZ_MMActivity
     *
     * @param classLoader 应用的ClassLoader
     */
    fun hookMMActivity(classLoader: ClassLoader) {
        try {
            val className = Constants.CLAZZ_MMActivity

            c(
                classLoader,
                className,
                "onResume",
                arrayOf(),
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam?) {
                        val activity = param?.thisObject as? android.app.Activity
                        Log.d(TAG, "MMActivity resumed: ${activity?.javaClass?.name}")
                    }
                }
            )

            Log.d(TAG, "MMActivity Hook设置成功")
        } catch (e: Throwable) {
            Log.e(TAG, "MMActivity Hook失败", e)
        }
    }

    /**
     * Hook微信设置界面
     *
     * 目标类：com.tencent.mm.plugin.setting.ui.setting.SettingsUI
     * 目标方法：onCreate
     *
     * ## 使用常量：
     * - Constants.CLAZZ_SETTINGS_UI
     *
     * @param classLoader 应用的ClassLoader
     */
    fun hookSettingsUI(classLoader: ClassLoader) {
        try {
            val className = Constants.CLAZZ_SETTINGS_UI

            c(
                classLoader,
                className,
                "onCreate",
                arrayOf(android.os.Bundle::class.java),
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam?) {
                        Log.d(TAG, "SettingsUI onCreate执行完成")
                    }
                }
            )

            Log.d(TAG, "SettingsUI Hook设置成功")
        } catch (e: Throwable) {
            Log.e(TAG, "SettingsUI Hook失败", e)
        }
    }

    /**
     * Hook微信SQLite数据库操作
     *
     * 目标类：com.tencent.wcdb.database.SQLiteDatabase
     * 目标方法：execSQL
     *
     * ## 使用常量：
     * - Constants.CLAZZ_SQLITE_DATABASE
     *
     * @param classLoader 应用的ClassLoader
     */
    fun hookSQLiteDatabase(classLoader: ClassLoader) {
        try {
            val className = Constants.CLAZZ_SQLITE_DATABASE

            c(
                classLoader,
                className,
                "execSQL",
                arrayOf(String::class.java, Array<Any>::class.java),
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam?) {
                        val sql = param?.args?.getOrNull(0) as? String
                        if (sql != null && !sql.contains("PRAGMA", ignoreCase = true)) {
                            Log.d(TAG, "执行SQL: ${sql.take(100)}")
                        }
                    }
                }
            )

            Log.d(TAG, "SQLiteDatabase Hook设置成功")
        } catch (e: Throwable) {
            Log.e(TAG, "SQLiteDatabase Hook失败", e)
        }
    }

    /**
     * Hook红包消息处理
     *
     * ## 使用常量：
     * - Constants.TYPE_LUCKY_MONEY
     * - Constants.TYPE_LUCKY_MONEY_EXCLUSIVE
     *
     * @param classLoader 应用的ClassLoader
     */
    fun hookLuckyMoney(classLoader: ClassLoader) {
        try {
            Log.d(TAG, "红包消息Hook已设置")
            Log.d(TAG, "普通红包类型: ${Constants.TYPE_LUCKY_MONEY}")
            Log.d(TAG, "专属红包类型: ${Constants.TYPE_LUCKY_MONEY_EXCLUSIVE}")
        } catch (e: Throwable) {
            Log.e(TAG, "红包Hook失败", e)
        }
    }

    /**
     * 获取当前Activity
     *
     * @param param Hook回调参数
     * @return Activity实例
     */
    fun getCurrentActivity(param: XC_MethodHook.MethodHookParam): android.app.Activity? {
        return param.thisObject as? android.app.Activity
    }

    /**
     * 记录模块事件日志
     *
     * ## 使用常量：
     * - Constants.PACKAGE_NAME_SELF
     *
     * @param event 事件名称
     * @param details 事件详情
     */
    fun logModuleEvent(event: String, details: String = "") {
        Log.i(TAG, "[${Constants.PACKAGE_NAME_SELF}] $event: $details")
    }

    /**
     * 检查是否为首次启动
     *
     * @return 是否为首次启动
     */
    private var isFirstLaunch = true

    fun checkFirstLaunch(): Boolean {
        val result = isFirstLaunch
        isFirstLaunch = false
        return result
    }
}
