package com.iww.module.core.config

import com.google.gson.annotations.SerializedName

data class ConfigData(

    @SerializedName("version")
    var version: Int = CURRENT_VERSION,

    @SerializedName("wechat_version")
    var wechatVersion: String = "",

    @SerializedName("module_version")
    var moduleVersion: String = "1.0.0",

    @SerializedName("last_update_time")
    var lastUpdateTime: Long = System.currentTimeMillis(),

    @SerializedName("found_classes")
    var foundClasses: MutableMap<String, String> = mutableMapOf(),

    @SerializedName("found_methods")
    var foundMethods: MutableMap<String, MethodInfo> = mutableMapOf(),

    @SerializedName("found_fields")
    var foundFields: MutableMap<String, String> = mutableMapOf(),

    @SerializedName("dexkit_cache")
    var dexkitCache: DexKitCache = DexKitCache(),

    @SerializedName("settings_info")
    var settingsInfo: SettingsInfo = SettingsInfo(),

    @SerializedName("preferences")
    var preferences: MutableMap<String, String> = mutableMapOf()
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

data class MethodInfo(
    @SerializedName("class_name")
    var className: String = "",

    @SerializedName("method_name")
    var methodName: String = "",

    @SerializedName("return_type")
    var returnType: String = "",

    @SerializedName("parameters")
    var parameters: List<String> = emptyList(),

    @SerializedName("is_static")
    var isStatic: Boolean = false
)

data class DexKitCache(
    @SerializedName("searched_classes")
    var searchedClasses: MutableList<String> = mutableListOf(),

    @SerializedName("searched_methods")
    var searchedMethods: MutableList<String> = mutableListOf(),

    @SerializedName("class_search_results")
    var classSearchResults: MutableMap<String, List<String>> = mutableMapOf(),

    @SerializedName("method_search_results")
    var methodSearchResults: MutableMap<String, List<MethodInfo>> = mutableMapOf()
)

data class SettingsInfo(
    @SerializedName("settings_activity_classes")
    var settingsActivityClasses: MutableList<String> = mutableListOf(),

    @SerializedName("preference_classes")
    var preferenceClasses: MutableMap<String, String> = mutableMapOf(),

    @SerializedName("setting_keys")
    var settingKeys: MutableList<String> = mutableListOf(),

    @SerializedName("resource_ids")
    var resourceIds: MutableMap<String, Int> = mutableMapOf()
)

enum class HookType {
    METHOD,
    CLASS,
    FIELD
}

data class HookDescriptor(
    val id: String,
    val type: HookType,
    val className: String,
    val methodName: String = "",
    val fieldName: String = "",
    val signature: String,
    val timestamp: Long
)
