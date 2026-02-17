package com.iww.module.feature.redpacket

import android.content.Context
import android.util.Log
import com.iww.module.core.config.ConfigManager
import com.iww.module.dexkit.DexKit
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class RedPacketManager private constructor() {

    companion object {
        private const val TAG = "Iww-Xposed"
        private const val MAX_PROCESSED_PACKETS = 1000
        private const val CLEANUP_INTERVAL_HOURS = 1L

        @Volatile
        private var INSTANCE: RedPacketManager? = null

        fun getInstance(): RedPacketManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: RedPacketManager().also { INSTANCE = it }
            }
        }
    }

    private var config: RedPacketConfig = RedPacketConfig()

    private var scheduler: ScheduledExecutorService? = null

    private val processedRedPackets = ConcurrentHashMap<String, Long>()

    private var classLoader: ClassLoader? = null

    private var msgInfoClass: Class<*>? = null
    private var msgStorageClass: Class<*>? = null
    private var redPacketClass: Class<*>? = null

    private var isInitialized = false

    fun init(classLoader: ClassLoader) {
        if (isInitialized) {
            Log.w(TAG, "RedPacketManager 已经初始化")
            return
        }

        this.classLoader = classLoader
        
        if (scheduler == null || scheduler?.isShutdown == true) {
            scheduler = Executors.newScheduledThreadPool(2)
            startPeriodicCleanup()
        }

        loadConfig()

        findWeChatClasses()

        hookMessageReceiver()

        isInitialized = true
        Log.i(TAG, "✅ RedPacketManager 初始化完成")
    }
    
    private fun startPeriodicCleanup() {
        scheduler?.scheduleAtFixedRate({
            cleanupOldPackets()
        }, CLEANUP_INTERVAL_HOURS, CLEANUP_INTERVAL_HOURS, TimeUnit.HOURS)
    }
    
    private fun cleanupOldPackets() {
        val now = System.currentTimeMillis()
        val oneDayAgo = now - 24 * 60 * 60 * 1000
        
        val iterator = processedRedPackets.entries.iterator()
        var removed = 0
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.value < oneDayAgo) {
                iterator.remove()
                removed++
            }
        }
        
        if (processedRedPackets.size > MAX_PROCESSED_PACKETS) {
            val toRemove = processedRedPackets.size - MAX_PROCESSED_PACKETS
            val oldest = processedRedPackets.entries.sortedBy { it.value }.take(toRemove)
            oldest.forEach { processedRedPackets.remove(it.key) }
            removed += toRemove
        }
        
        if (removed > 0) {
            Log.d(TAG, "清理了 $removed 个过期红包记录")
        }
    }

    private fun loadConfig() {
        config = ConfigManager.getRedPacketConfig() ?: RedPacketConfig()
        Log.i(TAG, "📋 红包配置加载完成: autoGrab=${config.autoGrabEnabled}")
    }

    fun saveConfig(newConfig: RedPacketConfig) {
        config = newConfig
        ConfigManager.saveRedPacketConfig(config)
        Log.i(TAG, "💾 红包配置已保存")
    }

    fun getConfig(): RedPacketConfig = config

    fun updateConfig(update: RedPacketConfig.() -> Unit) {
        config.apply(update)
        saveConfig(config)
    }

    private fun findWeChatClasses() {
        try {
            val loader = classLoader ?: return
            val bridge = DexKit.getBridge()

            if (bridge == null) {
                Log.w(TAG, "⚠️ DexKit Bridge 不可用，使用硬编码类名查找...")
                findWeChatClassesFallback(loader)
                return
            }

            Log.i(TAG, "🔍 使用 DexKit Bridge 查找微信类...")

            msgInfoClass = findClassByMethodString(bridge, loader, "MsgInfo", listOf(
                "MicroMsg.MsgInfo"
            ))

            msgStorageClass = findClassByMethodString(bridge, loader, "MsgInfoStorage", listOf(
                "MicroMsg.MsgInfoStorage"
            ))

            redPacketClass = findRedPacketClassWithDexKit(bridge, loader)

            Log.i(TAG, "📦 消息类: ${msgInfoClass?.name ?: "未找到"}")
            Log.i(TAG, "📦 存储类: ${msgStorageClass?.name ?: "未找到"}")
            Log.i(TAG, "📦 红包类: ${redPacketClass?.name ?: "未找到"}")

        } catch (e: Exception) {
            Log.e(TAG, "❌ 查找微信类失败: ${e.message}")
        }
    }

    private fun findClassByMethodString(
        bridge: DexKitBridge,
        loader: ClassLoader,
        className: String,
        searchStrings: List<String>
    ): Class<*>? {
        Log.d(TAG, "🔍 DexKit 查找 $className, 字符串: $searchStrings")
        
        for (str in searchStrings) {
            try {
                val results = bridge.findClass {
                    matcher {
                        methods {
                            add {
                                usingStrings(str)
                            }
                        }
                    }
                }
                Log.d(TAG, "🔍 DexKit 查找 $className 结果数: ${results.size}")
                if (results.isNotEmpty()) {
                    val foundClass = Class.forName(results.first().name, false, loader)
                    Log.i(TAG, "✅ DexKit 找到$className: ${foundClass.name}")
                    return foundClass
                }
            } catch (e: Exception) {
                Log.d(TAG, "DexKit 查找$className 失败: ${e.message}")
            }
        }

        Log.d(TAG, "⚠️ DexKit 未找到 $className")
        return null
    }

    private fun findRedPacketClassWithDexKit(
        bridge: DexKitBridge,
        loader: ClassLoader
    ): Class<*>? {
        Log.d(TAG, "🔍 开始 DexKit 查找红包类...")

        val searchConfigs = listOf(
            Pair("ReceiveLuckyMoney", "MicroMsg.NetSceneReceiveLuckyMoney"),
            Pair("OpenLuckyMoney", "MicroMsg.NetSceneOpenLuckyMoney")
        )

        for ((configName, searchString) in searchConfigs) {
            try {
                Log.d(TAG, "🔍 DexKit 查找 $configName, 字符串: $searchString")
                val results = bridge.findClass {
                    matcher {
                        methods {
                            add {
                                name = "<init>"
                                usingStrings(searchString)
                            }
                        }
                    }
                }
                Log.d(TAG, "🔍 结果数: ${results.size}")
                if (results.isNotEmpty()) {
                    val foundClass = Class.forName(results.first().name, false, loader)
                    Log.i(TAG, "✅ DexKit 找到红包类: ${foundClass.name}")
                    return foundClass
                }
            } catch (e: Exception) {
                Log.d(TAG, "DexKit 查找 $configName 失败: ${e.message}")
            }
        }

        Log.d(TAG, "⚠️ DexKit 未找到红包类，尝试回退...")
        return findRedPacketClassFallback(loader)
    }

    private fun findWeChatClassesFallback(loader: ClassLoader) {
        msgInfoClass = findClassSafely(loader, "com.tencent.mm.storage.MsgInfo")
            ?: findClassSafely(loader, "com.tencent.mm.message.MsgInfo")

        msgStorageClass = findClassSafely(loader, "com.tencent.mm.storage.MsgInfoStorage")
            ?: findClassSafely(loader, "com.tencent.mm.storage.MsgInfoStorageLogic")

        redPacketClass = findRedPacketClassFallback(loader)

        Log.i(TAG, "📦 消息类: ${msgInfoClass?.name ?: "未找到"}")
        Log.i(TAG, "📦 存储类: ${msgStorageClass?.name ?: "未找到"}")
        Log.i(TAG, "📦 红包类: ${redPacketClass?.name ?: "未找到"}")
    }

    private fun findRedPacketClassFallback(loader: ClassLoader): Class<*>? {
        val possibleClasses = listOf(
            "com.tencent.mm.plugin.luckymoney.model.LuckyMoneyReceiver",
            "com.tencent.mm.plugin.luckymoney.ui.LuckyMoneyReceiveUI",
            "com.tencent.mm.plugin.luckymoney.model.aa",
            "com.tencent.mm.plugin.redenvelope.model.RedEnvelopeReceiver"
        )

        for (className in possibleClasses) {
            val clazz = findClassSafely(loader, className)
            if (clazz != null) {
                Log.i(TAG, "✅ 找到红包类: $className")
                return clazz
            }
        }

        return null
    }

    private fun findClassSafely(loader: ClassLoader, className: String): Class<*>? {
        return try {
            Class.forName(className, false, loader)
        } catch (e: ClassNotFoundException) {
            Log.d(TAG, "类未找到: $className")
            null
        } catch (e: Exception) {
            Log.e(TAG, "查找类失败: $className - ${e.message}")
            null
        }
    }

    private fun hookMessageReceiver() {
        try {
            val loader = classLoader ?: return

            Log.i(TAG, "🔗 开始Hook消息接收...")

            hookMsgStorageInsert(loader)

            hookMsgNotification(loader)

            hookLuckyMoneyUI(loader)

            hookChattingUI(loader)

            Log.i(TAG, "✅ 消息接收Hook完成")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Hook消息接收失败: ${e.message}")
        }
    }

    private fun hookLuckyMoneyUI(loader: ClassLoader) {
        try {
            val bridge = DexKit.getBridge()
            
            val luckyMoneyUIClass = if (bridge != null) {
                findLuckyMoneyUIClassWithDexKit(bridge, loader)
            } else {
                findClassSafely(loader, "com.tencent.mm.plugin.luckymoney.ui.LuckyMoneyReceiveUI")
                    ?: findClassSafely(loader, "com.tencent.mm.plugin.luckymoney.ui.En_fba8b60f")
            }

            if (luckyMoneyUIClass == null) {
                Log.d(TAG, "⚠️ 未找到红包UI类")
                return
            }

            Log.i(TAG, "📦 找到红包UI类: ${luckyMoneyUIClass.name}")

            for (method in luckyMoneyUIClass.declaredMethods) {
                if (method.name == "onCreate" || method.name == "onResume" || method.name == "onNewIntent") {
                    hookMethod(method, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam?) {
                            Log.i(TAG, "🧧 红包界面打开: ${method.name}")
                            val activity = param?.thisObject as? android.app.Activity
                            if (activity != null) {
                                Log.i(TAG, "🧧 红包Activity: ${activity.javaClass.name}")
                                tryAutoClickRedPacket(activity)
                            }
                        }
                    })
                    Log.i(TAG, "✅ Hook红包UI方法: ${method.name}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Hook红包UI失败: ${e.message}")
        }
    }

    private fun findLuckyMoneyUIClassWithDexKit(bridge: DexKitBridge, loader: ClassLoader): Class<*>? {
        Log.d(TAG, "🔍 DexKit 查找红包UI类...")

        val searchStrings = listOf(
            "luckymoney",
            "LuckyMoney",
            "红包详情",
            "开红包"
        )

        for (searchStr in searchStrings) {
            try {
                val results = bridge.findClass {
                    matcher {
                        methods {
                            add {
                                usingStrings(searchStr)
                            }
                        }
                    }
                }
                if (results.isNotEmpty()) {
                    for (result in results) {
                        if (result.name.contains("luckymoney", ignoreCase = true) ||
                            result.name.contains("ui", ignoreCase = true)) {
                            val clazz = Class.forName(result.name, false, loader)
                            if (android.app.Activity::class.java.isAssignableFrom(clazz)) {
                                Log.i(TAG, "✅ DexKit 找到红包UI类: ${clazz.name}")
                                return clazz
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        return null
    }

    private fun tryAutoClickRedPacket(activity: android.app.Activity) {
        try {
            if (!config.autoGrabEnabled) {
                Log.i(TAG, "⏸️ 自动抢红包已关闭")
                return
            }

            Log.i(TAG, "🎯 尝试自动点击红包...")

            val decorView = activity.window.decorView
            val rootView = decorView as? android.view.ViewGroup ?: return

            findAndClickOpenButton(rootView, activity)

        } catch (e: Exception) {
            Log.e(TAG, "❌ 自动点击红包失败: ${e.message}")
        }
    }

    private fun findAndClickOpenButton(viewGroup: android.view.ViewGroup, activity: android.app.Activity) {
        val delay = config.getActualDelayTime()
        
        android.os.Handler(activity.mainLooper).postDelayed({
            try {
                val openButton = findViewByText(viewGroup, listOf("開", "开", "Open"))
                if (openButton != null) {
                    Log.i(TAG, "🎯 找到开红包按钮，准备点击")
                    openButton.performClick()
                    Log.i(TAG, "✅ 已点击开红包按钮")
                } else {
                    Log.d(TAG, "⚠️ 未找到开红包按钮")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ 点击开红包按钮失败: ${e.message}")
            }
        }, delay)
    }

    private fun findViewByText(viewGroup: android.view.ViewGroup, texts: List<String>): android.view.View? {
        for (i in 0 until viewGroup.childCount) {
            val child = viewGroup.getChildAt(i)
            
            if (child is android.widget.TextView) {
                val text = child.text?.toString() ?: ""
                if (texts.any { text.contains(it) }) {
                    return child
                }
            }
            
            if (child is android.widget.Button) {
                val text = child.text?.toString() ?: ""
                if (texts.any { text.contains(it) }) {
                    return child
                }
            }
            
            if (child is android.view.ViewGroup) {
                val found = findViewByText(child, texts)
                if (found != null) return found
            }
        }
        return null
    }

    private fun hookChattingUI(loader: ClassLoader) {
        try {
            val chattingUIClass = findClassSafely(loader, "com.tencent.mm.ui.chatting.ChattingUI")
                ?: findClassSafely(loader, "com.tencent.mm.ui.chatting.ChattingUI${'$'}a")
                ?: return

            Log.i(TAG, "📦 找到聊天UI类: ${chattingUIClass.name}")

            for (method in chattingUIClass.declaredMethods) {
                if (method.name.contains("onItemClick") || method.name.contains("onClick")) {
                    hookMethod(method, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam?) {
                            Log.d(TAG, "💬 聊天界面点击事件")
                        }
                    })
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Hook聊天UI失败: ${e.message}")
        }
    }

    private fun hookMsgStorageInsert(loader: ClassLoader) {
        try {
            val storageClass = msgStorageClass
                ?: findClassSafely(loader, "com.tencent.mm.storage.MsgInfoStorage")
                ?: findClassSafely(loader, "com.tencent.mm.model.MsgInfoStorage")
                ?: findClassSafely(loader, "com.tencent.mm.storage.MsgInfoStorageLogic")

            if (storageClass == null) {
                Log.w(TAG, "⚠️ 未找到消息存储类")
                return
            }

            Log.i(TAG, "📦 找到消息存储类: ${storageClass.name}")

            val methods = storageClass.declaredMethods
            var hookedCount = 0

            for (method in methods) {
                val paramTypes = method.parameterTypes

                val hasMsgParam = paramTypes.any { paramType ->
                    paramType.name.contains("MsgInfo", ignoreCase = true) || 
                    paramType.name.contains("Message", ignoreCase = true) ||
                    paramType.name.contains("MsgObject", ignoreCase = true) ||
                    paramType.simpleName?.contains("Msg", ignoreCase = true) == true ||
                    paramType.name == msgInfoClass?.name
                }

                if (hasMsgParam || method.name == "a" || method.name == "insert" || method.name == "add") {
                    hookMethod(method, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam?) {
                            param?.args?.forEach { arg ->
                                if (arg != null) {
                                    try {
                                        val content = getMessageContent(arg)
                                        if (content != null && isRedPacketContent(content)) {
                                            Log.i(TAG, "🧧 检测到红包消息存储")
                                            handleRedPacketMessage(arg)
                                        }
                                    } catch (_: Exception) {}
                                }
                            }
                        }
                    })
                    Log.i(TAG, "✅ Hook消息存储方法: ${method.name}, 参数: ${paramTypes.map { it.simpleName }}")
                    hookedCount++
                }
            }

            if (hookedCount == 0) {
                Log.w(TAG, "⚠️ 未找到可Hook的消息存储方法，尝试Hook所有方法")
                for (method in methods) {
                    if (method.parameterTypes.isNotEmpty()) {
                        hookMethod(method, object : XC_MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam?) {
                                param?.args?.forEach { arg ->
                                    if (arg != null) {
                                        try {
                                            val content = getMessageContent(arg)
                                            if (content != null && isRedPacketContent(content)) {
                                                Log.i(TAG, "🧧 检测到红包消息存储(备用)")
                                                handleRedPacketMessage(arg)
                                            }
                                        } catch (_: Exception) {}
                                    }
                                }
                            }
                        })
                        hookedCount++
                    }
                }
            }

            Log.i(TAG, "📋 消息存储方法Hook数量: $hookedCount")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Hook消息存储失败: ${e.message}")
        }
    }

    private fun isRedPacketContent(content: String): Boolean {
        return content.contains("wxpay://") ||
                content.contains("<msg><appmsg appid=\"wx") ||
                content.contains("红包") ||
                content.contains("LuckyMoney") ||
                content.contains("redenvelope") ||
                content.contains("luckymoney") ||
                content.contains("nativeurl=")
    }

    private fun hookMsgNotification(loader: ClassLoader) {
        try {
            val notifyClass = findClassSafely(loader, "com.tencent.mm.booter.notification.NotificationService")
                ?: findClassSafely(loader, "com.tencent.mm.plugin.notification.NotificationService")
                ?: findClassSafely(loader, "com.tencent.mm.booter.notification.a")

            if (notifyClass == null) {
                Log.w(TAG, "⚠️ 未找到通知服务类")
                return
            }

            Log.i(TAG, "📦 找到通知服务类: ${notifyClass.name}")

            val methods = notifyClass.declaredMethods
            var hookedCount = 0

            for (method in methods) {
                if (method.name.contains("notify") || method.name.contains("show") || method.name.contains("a")) {
                    hookMethod(method, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam?) {
                            Log.d(TAG, "📬 通知方法被调用: ${method.name}")
                            param?.args?.forEach { arg ->
                                if (arg != null) {
                                    val content = getMessageContent(arg)
                                    if (content != null && isRedPacketContent(content)) {
                                        Log.i(TAG, "🧧 检测到红包通知")
                                        handleRedPacketMessage(arg)
                                    }
                                }
                            }
                        }
                    })
                    Log.i(TAG, "✅ Hook通知方法: ${method.name}")
                    hookedCount++
                }
            }

            if (hookedCount == 0) {
                Log.w(TAG, "⚠️ 未找到可Hook的通知方法")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Hook消息通知失败: ${e.message}")
        }
    }

    private fun isRedPacketMessage(msgObj: Any): Boolean {
        try {
            val content = getMessageContent(msgObj) ?: return false
            return isRedPacketContent(content)
        } catch (e: Exception) {
            return false
        }
    }

    private fun getMessageContent(msgObj: Any): String? {
        return try {
            XposedHelpers.getObjectField(msgObj, "content") as? String
                ?: XposedHelpers.callMethod(msgObj, "getContent") as? String
                ?: XposedHelpers.callMethod(msgObj, "a") as? String
        } catch (e: Exception) {
            null
        }
    }

    private fun getMessageSender(msgObj: Any): String? {
        return try {
            XposedHelpers.getObjectField(msgObj, "talker") as? String
                ?: XposedHelpers.getObjectField(msgObj, "sender") as? String
                ?: XposedHelpers.callMethod(msgObj, "getTalker") as? String
        } catch (e: Exception) {
            null
        }
    }

    private fun getMessageId(msgObj: Any): String? {
        return try {
            val msgId = XposedHelpers.getLongField(msgObj, "msgId")
                ?: XposedHelpers.callMethod(msgObj, "getMsgId")
            msgId?.toString()
        } catch (e: Exception) {
            System.identityHashCode(msgObj).toString()
        }
    }

    private fun handleRedPacketMessage(msgObj: Any) {
        try {
            Log.i(TAG, "🧧 handleRedPacketMessage 被调用")
            
            val msgId = getMessageId(msgObj)
            if (msgId == null) {
                Log.w(TAG, "⚠️ 无法获取消息ID")
                return
            }

            if (processedRedPackets.containsKey(msgId)) {
                Log.d(TAG, "⏭️ 红包已处理过: $msgId")
                return
            }

            val sender = getMessageSender(msgObj) ?: "未知"
            val content = getMessageContent(msgObj) ?: ""

            Log.i(TAG, "🧧 检测到红包消息: msgId=$msgId, sender=$sender")
            Log.d(TAG, "🧧 红包内容: $content")

            processedRedPackets[msgId] = System.currentTimeMillis()

            Log.i(TAG, "📋 当前配置: autoGrab=${config.autoGrabEnabled}, delayGrab=${config.delayGrabEnabled}, delay=${config.delayTimeMs}ms")

            if (!config.shouldGrab(sender, content)) {
                Log.i(TAG, "🚫 红包被过滤: sender=$sender")
                return
            }

            if (!config.autoGrabEnabled) {
                Log.i(TAG, "⏸️ 自动抢红包已关闭，仅记录红包")
                return
            }

            val delay = config.getActualDelayTime()
            Log.i(TAG, "⏰ 将在 ${delay}ms 后抢红包")

            scheduler?.schedule({
                grabRedPacket(msgObj, sender)
            }, delay, TimeUnit.MILLISECONDS)

        } catch (e: Exception) {
            Log.e(TAG, "❌ 处理红包消息失败: ${e.message}", e)
        }
    }

    private fun grabRedPacket(msgObj: Any, sender: String) {
        try {
            Log.i(TAG, "🎯 开始抢红包: sender=$sender")

            val redPacketInfo = extractRedPacketInfo(msgObj)
            Log.i(TAG, "📦 红包信息: nativeUrl=${redPacketInfo.nativeUrl.take(50)}..., msgKey=${redPacketInfo.msgKey}")

            if (redPacketInfo.nativeUrl.isEmpty()) {
                Log.w(TAG, "⚠️ 红包nativeUrl为空，无法抢红包")
                return
            }

            val success = performGrabRedPacket(redPacketInfo)

            if (success) {
                Log.i(TAG, "✅ 抢红包成功: sender=$sender")

                if (config.autoReplyEnabled) {
                    scheduleReply(sender)
                }
            } else {
                Log.w(TAG, "⚠️ 抢红包失败: sender=$sender")
            }

        } catch (e: Exception) {
            Log.e(TAG, "❌ 抢红包异常: ${e.message}", e)
        }
    }

    private fun extractRedPacketInfo(msgObj: Any): RedPacketInfo {
        val content = getMessageContent(msgObj) ?: ""
        val sender = getMessageSender(msgObj) ?: ""

        Log.d(TAG, "🔍 提取红包信息，内容长度: ${content.length}")

        val nativeUrl = extractNativeUrl(content)
        val msgKey = extractMsgKey(content)

        Log.d(TAG, "🔍 提取结果: nativeUrl长度=${nativeUrl.length}, msgKey长度=${msgKey.length}")

        return RedPacketInfo(
            sender = sender,
            content = content,
            nativeUrl = nativeUrl,
            msgKey = msgKey,
            timestamp = System.currentTimeMillis()
        )
    }

    private fun extractNativeUrl(content: String): String {
        val regex = "nativeurl=\"([^\"]+)\"".toRegex()
        return regex.find(content)?.groupValues?.get(1) ?: ""
    }

    private fun extractMsgKey(content: String): String {
        val regex = "msgkey=\"([^\"]+)\"".toRegex()
        return regex.find(content)?.groupValues?.get(1) ?: ""
    }

    private fun performGrabRedPacket(info: RedPacketInfo): Boolean {
        return try {
            Log.i(TAG, "🔧 执行抢红包...")
            
            val loader = classLoader
            if (loader == null) {
                Log.e(TAG, "❌ ClassLoader为空")
                return false
            }

            val grabClass = findRedPacketGrabClass(loader)
            if (grabClass == null) {
                Log.e(TAG, "❌ 未找到抢红包类")
                return false
            }

            Log.i(TAG, "📦 找到抢红包类: ${grabClass.name}")

            val result = callGrabMethod(grabClass, info)

            Log.i(TAG, "📋 抢红包结果: $result")
            result != null
        } catch (e: Exception) {
            Log.e(TAG, "❌ 执行抢红包失败: ${e.message}", e)
            false
        }
    }

    private fun findRedPacketGrabClass(loader: ClassLoader): Class<*>? {
        val possibleClasses = listOf(
            "com.tencent.mm.plugin.luckymoney.model.LuckyMoneyRequest",
            "com.tencent.mm.plugin.luckymoney.model.ah",
            "com.tencent.mm.plugin.luckymoney.model.af",
            "com.tencent.mm.plugin.luckymoney.model.ag",
            "com.tencent.mm.plugin.luckymoney.b.a.a"
        )

        for (className in possibleClasses) {
            try {
                val clazz = XposedHelpers.findClass(className, loader)
                Log.i(TAG, "✅ 找到抢红包类: $className")
                return clazz
            } catch (e: Exception) {
                Log.d(TAG, "未找到类: $className")
            }
        }

        Log.w(TAG, "⚠️ 所有抢红包类都未找到")
        return null
    }

    private fun callGrabMethod(clazz: Class<*>, info: RedPacketInfo): Any? {
        return try {
            Log.i(TAG, "🔧 调用抢红包方法...")
            
            val constructors = clazz.constructors
            Log.d(TAG, "📋 构造函数数量: ${constructors.size}")
            
            constructors.forEachIndexed { index, constructor ->
                Log.d(TAG, "📋 构造函数[$index]: ${constructor.parameterTypes.map { it.simpleName }}")
            }

            val constructor = constructors.firstOrNull { 
                it.parameterTypes.size >= 2 
            } ?: constructors.firstOrNull()

            if (constructor == null) {
                Log.e(TAG, "❌ 未找到合适的构造函数")
                return null
            }

            Log.i(TAG, "🔧 使用构造函数: ${constructor.parameterTypes.map { it.simpleName }}")

            val instance = when (constructor.parameterTypes.size) {
                0 -> constructor.newInstance()
                1 -> constructor.newInstance(info.nativeUrl)
                2 -> constructor.newInstance(info.nativeUrl, info.msgKey)
                3 -> constructor.newInstance(info.nativeUrl, info.msgKey, 0)
                else -> constructor.newInstance(info.nativeUrl, info.msgKey, 0, "")
            }

            Log.i(TAG, "✅ 创建实例成功: ${instance?.javaClass?.name}")

            val methods = clazz.methods.filter { 
                it.name == "doScene" || 
                it.name == "execute" || 
                it.name == "run" ||
                it.name == "a"
            }
            
            Log.d(TAG, "📋 可用方法: ${methods.map { it.name }}")

            val execMethod = methods.firstOrNull()
            if (execMethod != null) {
                Log.i(TAG, "🔧 调用方法: ${execMethod.name}")
                val result = execMethod.invoke(instance)
                Log.i(TAG, "✅ 方法调用完成")
                result
            } else {
                Log.w(TAG, "⚠️ 未找到执行方法")
                instance
            }

        } catch (e: Exception) {
            Log.e(TAG, "❌ 调用抢红包方法失败: ${e.message}", e)
            null
        }
    }

    private fun scheduleReply(sender: String) {
        val delay = config.replyDelayMs

        scheduler?.schedule({
            sendReply(sender)
        }, delay, TimeUnit.MILLISECONDS)
    }

    private fun sendReply(sender: String) {
        try {
            val replyContent = config.getReplyContent()
            Log.i(TAG, "💬 发送回复: $replyContent")

            val loader = classLoader ?: return

            val sendClass = findSendMsgClass(loader) ?: return

            sendMessage(sendClass, sender, replyContent)

        } catch (e: Exception) {
            Log.e(TAG, "❌ 发送回复失败: ${e.message}")
        }
    }

    private fun findSendMsgClass(loader: ClassLoader): Class<*>? {
        val possibleClasses = listOf(
            "com.tencent.mm.model.MsgInfoStorage",
            "com.tencent.mm.plugin.messenger.foundation.a.n",
            "com.tencent.mm.modelmulti.h"
        )

        for (className in possibleClasses) {
            try {
                return XposedHelpers.findClass(className, loader)
            } catch (e: Exception) {
            }
        }

        return null
    }

    private fun sendMessage(sendClass: Class<*>, sender: String, content: String) {
        try {
            val method = sendClass.methods.find {
                it.parameterTypes.size >= 2 &&
                        it.parameterTypes[0] == String::class.java
            } ?: return

            method.invoke(null, sender, content)
            Log.i(TAG, "✅ 消息发送成功: $content")

        } catch (e: Exception) {
            Log.e(TAG, "❌ 发送消息失败: ${e.message}")
        }
    }

    private fun hookMethod(method: Method, callback: XC_MethodHook) {
        try {
            XposedBridge.hookMethod(method, callback)
        } catch (e: Throwable) {
            Log.e(TAG, "Hook方法失败: ${method.name} - ${e.message}")
        }
    }

    fun release() {
        scheduler?.shutdown()
        scheduler = null
        processedRedPackets.clear()
        classLoader = null
        msgInfoClass = null
        msgStorageClass = null
        redPacketClass = null
        isInitialized = false
        INSTANCE = null
    }
}

data class RedPacketInfo(
    val sender: String,
    val content: String,
    val nativeUrl: String,
    val msgKey: String,
    val timestamp: Long
)
