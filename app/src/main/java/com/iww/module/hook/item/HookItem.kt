package com.iww.module.hook.item

import com.iww.module.core.config.HookType
import de.robv.android.xposed.XC_MethodHook

data class DexKitMatcher(
    val searchPackages: List<String> = emptyList(),
    val usingStrings: List<String> = emptyList(),
    val returnType: String = "",
    val paramTypes: List<String> = emptyList(),
    val declaredClass: String = "",
    val methodName: String = ""
)

data class HookItem(
    val id: String,
    val type: HookType,
    val isEnabled: Boolean = true,
    val priority: Int = 50,
    val className: String = "",
    val methodName: String = "",
    val fieldName: String = "",
    val classNamePattern: String = "",
    val methodNamePattern: String = "",
    val fieldNamePattern: String = "",
    val returnTypePattern: String = "",
    val paramTypesPattern: List<String> = emptyList(),
    val dexKitMatcher: DexKitMatcher? = null,
    val callback: XC_MethodHook = object : XC_MethodHook() {},
    val paramTypes: Array<Class<*>> = emptyArray()
)
