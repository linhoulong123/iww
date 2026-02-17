package com.iww.module.core.config

import android.util.Log
import com.iww.module.core.constants.Constants
import com.iww.module.feature.redpacket.RedPacketConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object ConfigManager {

    private const val TAG = "Iww-Xposed"
    private const val CONFIG_FILE_NAME = "config.json"
    private const val MODULE_PACKAGE = "com.iww.module"

    private var configFile: File? = null
    private var configData: JSONObject = JSONObject()

    @Volatile
    private var isInitialized = false

    private var currentPackageName: String = "com.tencent.mm"

    fun init(packageName: String = "com.tencent.mm") {
        if (isInitialized) return

        currentPackageName = packageName

        synchronized(this) {
            if (isInitialized) return

            try {
                val moduleDir = File("/data/data/$MODULE_PACKAGE/files/iww_cache")

                if (moduleDir.exists() && moduleDir.canRead() && moduleDir.canWrite()) {
                    configFile = File(moduleDir, CONFIG_FILE_NAME)

                    if (configFile!!.exists()) {
                        loadConfig()
                    } else {
                        configData = JSONObject()
                        saveConfig()
                    }

                    Log.i(TAG, "╔══════════════════════════════════════════════════════════╗")
                    Log.i(TAG, "║           ConfigManager 初始化                           ║")
                    Log.i(TAG, "╚══════════════════════════════════════════════════════════╝")
                    Log.i(TAG, "📁 使用文件存储 (模块目录)")
                    Log.i(TAG, "📁 存储路径: ${configFile!!.absolutePath}")

                    checkVersionChange()

                    isInitialized = true
                    Log.i(TAG, "✅ ConfigManager 初始化完成")
                } else {
                    Log.i(TAG, "⚠️ 模块目录不可访问 (Android 安全限制)，使用微信目录")
                    initFallback()
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ ConfigManager 初始化失败: ${e.message}")
                e.printStackTrace()
                initFallback()
            }
        }
    }

    private fun initFallback() {
        try {
            Log.d(TAG, "📱 当前微信包名: $currentPackageName")
            
            val fallbackDir = File("/data/data/$currentPackageName/files/iww_cache")
            if (!fallbackDir.exists()) {
                val created = fallbackDir.mkdirs()
                Log.d(TAG, "创建缓存目录: ${fallbackDir.absolutePath}, 结果: $created")
            }

            configFile = File(fallbackDir, CONFIG_FILE_NAME)
            if (configFile!!.exists()) {
                loadConfig()
            } else {
                configData = JSONObject()
                saveConfig()
            }

            Log.i(TAG, "╔══════════════════════════════════════════════════════════╗")
            Log.i(TAG, "║           ConfigManager 初始化                           ║")
            Log.i(TAG, "╚══════════════════════════════════════════════════════════╝")
            Log.i(TAG, "📁 使用文件存储 (微信目录)")
            Log.i(TAG, "📁 存储路径: ${configFile!!.absolutePath}")

            checkVersionChange()

            isInitialized = true
            Log.i(TAG, "✅ ConfigManager 初始化完成")
        } catch (e: Exception) {
            Log.e(TAG, "❌ 备用路径初始化失败: ${e.message}")
            isInitialized = true
        }
    }

    private fun setDirectoryPermissions(dir: File) {
        try {
            dir.setReadable(true, false)
            dir.setWritable(true, false)
            dir.setExecutable(true, false)

            var parent = dir.parentFile
            while (parent != null && parent.absolutePath != "/data") {
                parent.setReadable(true, false)
                parent.setWritable(true, false)
                parent.setExecutable(true, false)
                parent = parent.parentFile
            }

            Log.i(TAG, "✅ 目录权限设置完成: ${dir.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "❌ 设置目录权限失败: ${e.message}")
        }
    }

    private fun loadConfig() {
        try {
            val file = configFile ?: return
            if (!file.exists()) {
                configData = JSONObject()
                return
            }

            FileInputStream(file).use { fis ->
                val buffer = ByteArray(fis.available())
                fis.read(buffer)
                val json = String(buffer, Charsets.UTF_8)
                configData = JSONObject(json)
                Log.i(TAG, "📖 配置加载成功")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 加载配置失败: ${e.message}")
            configData = JSONObject()
        }
    }

    private fun saveConfig() {
        try {
            val file = configFile ?: return
            FileOutputStream(file).use { fos ->
                fos.write(configData.toString(2).toByteArray(Charsets.UTF_8))
            }
            file.setReadable(true, false)
            file.setWritable(true, false)
        } catch (e: Exception) {
            Log.e(TAG, "❌ 保存配置失败: ${e.message}")
        }
    }

    private fun checkVersionChange() {
        try {
            val currentModuleVersion = Constants.MODULE_VERSION

            val cachedModuleVersion = configData.optString("module_version", "")

            if (cachedModuleVersion != currentModuleVersion) {
                Log.i(TAG, "🔄 检测到版本变化:")
                Log.i(TAG, "   模块: $cachedModuleVersion -> $currentModuleVersion")
                Log.i(TAG, "   清除所有缓存...")

                clearAllCache()

                configData.put("module_version", currentModuleVersion)
                saveConfig()

                Log.i(TAG, "✅ 缓存已清除，版本已更新")
            } else {
                Log.i(TAG, "✅ 版本未变化，缓存有效")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 检查版本变化失败: ${e.message}")
        }
    }

    fun clearAllCache() {
        val keysToRemove = mutableListOf<String>()
        configData.keys().forEach { key ->
            if (key.startsWith("class_") ||
                key.startsWith("method_") ||
                key.startsWith("field_") ||
                key.startsWith("dexkit_") ||
                key == "hook_descriptors" ||
                key == "cache_version" ||
                key == "cache_timestamp"
            ) {
                keysToRemove.add(key)
            }
        }
        keysToRemove.forEach { configData.remove(it) }
        saveConfig()
        Log.i(TAG, "🧹 已清除 ${keysToRemove.size} 个缓存项")
    }

    fun printStats() {
        var classCount = 0
        var methodCount = 0
        var fieldCount = 0
        var otherCount = 0

        configData.keys().forEach { key ->
            when {
                key.startsWith("class_") -> classCount++
                key.startsWith("method_") -> methodCount++
                key.startsWith("field_") -> fieldCount++
                else -> otherCount++
            }
        }

        Log.i(TAG, "📊 配置统计:")
        Log.i(TAG, "   类缓存: $classCount")
        Log.i(TAG, "   方法缓存: $methodCount")
        Log.i(TAG, "   字段缓存: $fieldCount")
        Log.i(TAG, "   其他: $otherCount")
    }

    fun saveClass(key: String, className: String) {
        configData.put("class_$key", className)
        saveConfig()
        Log.d(TAG, "💾 保存类: $key -> $className")
    }

    fun getClass(key: String): String? {
        return if (configData.has("class_$key")) configData.getString("class_$key") else null
    }

    fun hasClass(key: String): Boolean {
        return configData.has("class_$key")
    }

    fun saveClasses(classes: Map<String, String>) {
        classes.forEach { (key, value) ->
            configData.put("class_$key", value)
        }
        configData.put("last_update", System.currentTimeMillis())
        saveConfig()
        Log.d(TAG, "💾 批量保存 ${classes.size} 个类")
    }

    fun getAllClasses(): Map<String, String> {
        val result = mutableMapOf<String, String>()
        configData.keys().forEach { key ->
            if (key.startsWith("class_")) {
                result[key.removePrefix("class_")] = configData.optString(key, "")
            }
        }
        return result
    }

    fun saveMethod(key: String, methodInfo: MethodInfo) {
        val json = JSONObject().apply {
            put("className", methodInfo.className)
            put("methodName", methodInfo.methodName)
            put("returnType", methodInfo.returnType)
            put("parameters", JSONArray(methodInfo.parameters))
            put("isStatic", methodInfo.isStatic)
        }
        configData.put("method_$key", json)
        saveConfig()
        Log.d(TAG, "💾 保存方法: $key")
    }

    fun getMethod(key: String): MethodInfo? {
        if (!configData.has("method_$key")) return null
        return try {
            val obj = configData.getJSONObject("method_$key")
            val paramsArray = obj.optJSONArray("parameters")
            val params = if (paramsArray != null) {
                (0 until paramsArray.length()).map { paramsArray.getString(it) }
            } else {
                emptyList()
            }
            MethodInfo(
                className = obj.getString("className"),
                methodName = obj.getString("methodName"),
                returnType = obj.optString("returnType", ""),
                parameters = params,
                isStatic = obj.optBoolean("isStatic", false)
            )
        } catch (e: Exception) {
            Log.e(TAG, "❌ 解析方法信息失败: ${e.message}")
            null
        }
    }

    fun hasMethod(key: String): Boolean {
        return configData.has("method_$key")
    }

    fun saveField(key: String, fieldType: String) {
        configData.put("field_$key", fieldType)
        saveConfig()
        Log.d(TAG, "💾 保存字段: $key -> $fieldType")
    }

    fun getField(key: String): String? {
        return if (configData.has("field_$key")) configData.getString("field_$key") else null
    }

    fun hasField(key: String): Boolean {
        return configData.has("field_$key")
    }

    fun saveDexKitClassSearch(keyword: String, classNames: List<String>) {
        val key = "dexkit_class_$keyword"
        val json = JSONObject().apply {
            put("results", JSONArray(classNames))
        }
        configData.put(key, json)
        saveConfig()
        Log.d(TAG, "💾 保存 DexKit 类搜索: $keyword -> ${classNames.size} 个结果")
    }

    fun getDexKitClassSearch(keyword: String): List<String>? {
        val key = "dexkit_class_$keyword"
        if (!configData.has(key)) return null
        return try {
            val obj = configData.getJSONObject(key)
            val array = obj.getJSONArray("results")
            (0 until array.length()).map { array.getString(it) }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 解析 DexKit 类搜索结果失败: ${e.message}")
            null
        }
    }

    fun hasDexKitClassSearch(keyword: String): Boolean {
        return configData.has("dexkit_class_$keyword")
    }

    fun saveDexKitMethodSearch(keyword: String, methods: List<MethodInfo>) {
        val key = "dexkit_method_$keyword"
        val json = JSONObject().apply {
            val array = JSONArray()
            methods.forEach { method ->
                array.put(JSONObject().apply {
                    put("className", method.className)
                    put("methodName", method.methodName)
                    put("returnType", method.returnType)
                    put("parameters", JSONArray(method.parameters))
                    put("isStatic", method.isStatic)
                })
            }
            put("results", array)
        }
        configData.put(key, json)
        saveConfig()
        Log.d(TAG, "💾 保存 DexKit 方法搜索: $keyword -> ${methods.size} 个结果")
    }

    fun getDexKitMethodSearch(keyword: String): List<MethodInfo>? {
        val key = "dexkit_method_$keyword"
        if (!configData.has(key)) return null
        return try {
            val obj = configData.getJSONObject(key)
            val array = obj.getJSONArray("results")
            (0 until array.length()).map { i ->
                val item = array.getJSONObject(i)
                val paramsArray = item.optJSONArray("parameters")
                val params = if (paramsArray != null) {
                    (0 until paramsArray.length()).map { paramsArray.getString(it) }
                } else {
                    emptyList()
                }
                MethodInfo(
                    className = item.getString("className"),
                    methodName = item.getString("methodName"),
                    returnType = item.optString("returnType", ""),
                    parameters = params,
                    isStatic = item.optBoolean("isStatic", false)
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 解析 DexKit 方法搜索结果失败: ${e.message}")
            null
        }
    }

    fun hasDexKitMethodSearch(keyword: String): Boolean {
        return configData.has("dexkit_method_$keyword")
    }

    fun saveSettingsActivityClass(className: String) {
        val classes = getSettingsActivityClasses().toMutableSet()
        classes.add(className)
        configData.put("settings_activity_classes", JSONArray(classes))
        saveConfig()
        Log.d(TAG, "💾 保存设置页面: $className")
    }

    fun getSettingsActivityClasses(): List<String> {
        if (!configData.has("settings_activity_classes")) return emptyList()
        return try {
            val array = configData.getJSONArray("settings_activity_classes")
            (0 until array.length()).map { array.getString(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun savePreferenceClass(key: String, className: String) {
        configData.put("pref_$key", className)
        saveConfig()
        Log.d(TAG, "💾 保存 Preference 类: $key -> $className")
    }

    fun getPreferenceClass(key: String): String? {
        return if (configData.has("pref_$key")) configData.getString("pref_$key") else null
    }

    fun savePreference(key: String, value: String) {
        configData.put("pref_setting_$key", value)
        saveConfig()
        Log.d(TAG, "💾 保存偏好: $key = $value")
    }

    fun getPreference(key: String, defaultValue: String = ""): String {
        return if (configData.has("pref_setting_$key")) configData.optString("pref_setting_$key", defaultValue) else defaultValue
    }

    fun getBooleanPreference(key: String, defaultValue: Boolean = false): Boolean {
        return if (configData.has("pref_setting_$key")) configData.optBoolean("pref_setting_$key", defaultValue) else defaultValue
    }

    fun saveBooleanPreference(key: String, value: Boolean) {
        configData.put("pref_setting_$key", value)
        saveConfig()
    }

    private const val KEY_RED_PACKET_CONFIG = "red_packet_config"

    fun saveRedPacketConfig(config: RedPacketConfig) {
        val json = JSONObject().apply {
            put("autoGrabEnabled", config.autoGrabEnabled)
            put("delayGrabEnabled", config.delayGrabEnabled)
            put("delayTimeMs", config.delayTimeMs)
            put("autoReplyEnabled", config.autoReplyEnabled)
            put("replyMode", config.replyMode)
            put("replyText", config.replyText)
            put("replyEmojiIndex", config.replyEmojiIndex)
            put("keywordFilterEnabled", config.keywordFilterEnabled)
            put("filterKeywords", JSONArray(config.filterKeywords))
            put("listFilterMode", config.listFilterMode)
            put("whitelist", JSONArray(config.whitelist))
            put("blacklist", JSONArray(config.blacklist))
            put("replyDelayMs", config.replyDelayMs)
            put("antiDetectEnabled", config.antiDetectEnabled)
        }
        configData.put(KEY_RED_PACKET_CONFIG, json)
        saveConfig()
        Log.i(TAG, "💾 红包配置已保存")
    }

    fun getRedPacketConfig(): RedPacketConfig? {
        if (!configData.has(KEY_RED_PACKET_CONFIG)) return null
        return try {
            val obj = configData.getJSONObject(KEY_RED_PACKET_CONFIG)
            RedPacketConfig(
                autoGrabEnabled = obj.optBoolean("autoGrabEnabled", false),
                delayGrabEnabled = obj.optBoolean("delayGrabEnabled", false),
                delayTimeMs = obj.optLong("delayTimeMs", 500),
                autoReplyEnabled = obj.optBoolean("autoReplyEnabled", false),
                replyMode = obj.optString("replyMode", "text"),
                replyText = obj.optString("replyText", "谢谢老板~"),
                replyEmojiIndex = obj.optInt("replyEmojiIndex", 0),
                keywordFilterEnabled = obj.optBoolean("keywordFilterEnabled", false),
                filterKeywords = parseStringList(obj.optJSONArray("filterKeywords")),
                listFilterMode = obj.optString("listFilterMode", "none"),
                whitelist = parseStringList(obj.optJSONArray("whitelist")),
                blacklist = parseStringList(obj.optJSONArray("blacklist")),
                replyDelayMs = obj.optLong("replyDelayMs", 1000),
                antiDetectEnabled = obj.optBoolean("antiDetectEnabled", true)
            )
        } catch (e: Exception) {
            Log.e(TAG, "❌ 读取红包配置失败: ${e.message}")
            null
        }
    }

    private fun parseStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return (0 until array.length()).map { array.getString(it) }
    }

    private const val KEY_HOOK_DESCRIPTORS = "hook_descriptors"

    fun saveHookDescriptors(descriptors: List<HookDescriptor>) {
        val json = JSONArray().apply {
            descriptors.forEach { desc ->
                put(JSONObject().apply {
                    put("id", desc.id)
                    put("type", desc.type.name)
                    put("className", desc.className)
                    put("methodName", desc.methodName)
                    put("fieldName", desc.fieldName)
                    put("signature", desc.signature)
                    put("timestamp", desc.timestamp)
                })
            }
        }
        configData.put(KEY_HOOK_DESCRIPTORS, json)
        saveConfig()
        Log.i(TAG, "💾 保存 ${descriptors.size} 个 HookDescriptor")
    }

    fun getHookDescriptors(): List<HookDescriptor> {
        if (!configData.has(KEY_HOOK_DESCRIPTORS)) return emptyList()
        return try {
            val array = configData.getJSONArray(KEY_HOOK_DESCRIPTORS)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                HookDescriptor(
                    id = obj.getString("id"),
                    type = HookType.valueOf(obj.getString("type")),
                    className = obj.getString("className"),
                    methodName = obj.optString("methodName", ""),
                    fieldName = obj.optString("fieldName", ""),
                    signature = obj.getString("signature"),
                    timestamp = obj.optLong("timestamp", 0)
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ 读取 HookDescriptor 失败: ${e.message}")
            emptyList()
        }
    }

    fun isCacheValid(timestamp: Long, validityDays: Int = 7): Boolean {
        val ageMillis = System.currentTimeMillis() - timestamp
        val validityMillis = validityDays * 24 * 60 * 60 * 1000L
        return ageMillis <= validityMillis
    }

    fun hasHookDescriptors(): Boolean {
        return configData.has(KEY_HOOK_DESCRIPTORS) && 
               configData.getJSONArray(KEY_HOOK_DESCRIPTORS).length() > 0
    }

    fun getCacheVersion(): String {
        return configData.optString("cache_version", "")
    }

    fun saveCacheVersion(version: String) {
        configData.put("cache_version", version)
        saveConfig()
    }

    fun getCacheTimestamp(): Long {
        return configData.optLong("cache_timestamp", 0L)
    }

    fun saveCacheTimestamp(timestamp: Long) {
        configData.put("cache_timestamp", timestamp)
        saveConfig()
    }

    fun clearHookDescriptors() {
        configData.remove(KEY_HOOK_DESCRIPTORS)
        configData.remove("cache_version")
        configData.remove("cache_timestamp")
        saveConfig()
        Log.i(TAG, "🗑️ HookDescriptor 缓存已清除")
    }
}
