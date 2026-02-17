package com.iww.module.dexkit.model

/**
 * 类信息数据类
 *
 * @param name 完整类名
 * @param simpleName 简单类名
 * @param packageName 包名
 * @param isInterface 是否是接口
 * @param isAbstract 是否是抽象类
 * @param superClass 父类名
 * @param interfaces 实现的接口列表
 * @param methods 方法列表
 * @param fields 字段列表
 */
data class DexClassInfo(
    val name: String,
    val simpleName: String = name.substringAfterLast('.'),
    val packageName: String = name.substringBeforeLast('.', ""),
    val isInterface: Boolean = false,
    val isAbstract: Boolean = false,
    val superClass: String = "",
    val interfaces: List<String> = emptyList(),
    val methods: List<DexMethodInfo> = emptyList(),
    val fields: List<DexFieldInfo> = emptyList()
) {
    /**
     * 获取 Class 对象
     */
    fun getClass(classLoader: ClassLoader): Class<*>? {
        return try {
            classLoader.loadClass(name)
        } catch (e: ClassNotFoundException) {
            null
        }
    }
}

/**
 * 方法信息数据类
 *
 * @param name 方法名
 * @param className 所属类名
 * @param returnType 返回类型
 * @param paramTypes 参数类型列表
 * @param modifiers 修饰符
 * @param annotations 注解列表
 */
data class DexMethodInfo(
    val name: String,
    val className: String,
    val returnType: String = "void",
    val paramTypes: List<String> = emptyList(),
    val modifiers: Int = 0,
    val annotations: List<String> = emptyList()
) {
    /**
     * 获取完整方法签名
     */
    val signature: String
        get() = buildString {
            append(className)
            append("#")
            append(name)
            append("(")
            append(paramTypes.joinToString(", "))
            append(")")
            if (returnType.isNotEmpty() && returnType != "void") {
                append(": ")
                append(returnType)
            }
        }

    /**
     * 获取 Method 对象
     */
    fun getMethod(classLoader: ClassLoader): java.lang.reflect.Method? {
        return try {
            val clazz = classLoader.loadClass(className)
            val paramClasses = paramTypes.map { classLoader.loadClass(it) }.toTypedArray()
            clazz.getDeclaredMethod(name, *paramClasses)
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * 字段信息数据类
 *
 * @param name 字段名
 * @param className 所属类名
 * @param type 字段类型
 * @param modifiers 修饰符
 */
data class DexFieldInfo(
    val name: String,
    val className: String,
    val type: String,
    val modifiers: Int = 0
) {
    /**
     * 获取 Field 对象
     */
    fun getField(classLoader: ClassLoader): java.lang.reflect.Field? {
        return try {
            val clazz = classLoader.loadClass(className)
            clazz.getDeclaredField(name)
        } catch (e: Exception) {
            null
        }
    }
}
