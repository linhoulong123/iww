import java.text.SimpleDateFormat
import java.util.Date

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val buildTimestamp: String = SimpleDateFormat("yyMMdd.HHmm").format(Date())

android {
    namespace = "com.iww.module"
    compileSdk {
        version = release(36)
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    defaultConfig {
        applicationId = "com.iww.module"
        minSdk = 24
        targetSdk = 36
        versionCode = SimpleDateFormat("yyMMddHH").format(Date()).toInt()
        versionName = buildTimestamp

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

afterEvaluate {
    tasks.findByName("assembleDebug")?.doLast {
        val apkDir = file("build/outputs/apk/debug")
        apkDir.listFiles()?.forEach { apk ->
            if (apk.name.endsWith(".apk") && !apk.name.startsWith("Iww-")) {
                val newName = "Iww-v$buildTimestamp.apk"
                apk.renameTo(File(apk.parent, newName))
            }
        }
    }

    tasks.findByName("assembleRelease")?.doLast {
        val apkDir = file("build/outputs/apk/release")
        apkDir.listFiles()?.forEach { apk ->
            if (apk.name.endsWith(".apk") && !apk.name.startsWith("Iww-")) {
                val newName = "Iww-v$buildTimestamp.apk"
                apk.renameTo(File(apk.parent, newName))
            }
        }
    }
}

/**
 * DexKit 模块依赖配置说明
 *
 * ## DexKit依赖位置
 * - 路径: app/libs/dexkit-2.0.7.aar
 * - 引用: implementation(files("libs/dexkit-2.0.7.aar"))
 *
 * ## DexKit版本说明
 * - 当前版本: 2.0.7
 * - 项目地址: https://github.com/chriskongxk/DexKit
 * - 功能: 高性能DEX文件解析和搜索库
 *
 * ## 模块文件结构
 * ├── app/libs/
 * │   ├── dexkit-2.0.7.aar          # DexKit核心库
 * │   └── api-82.jar                # Xposed API
 * │
 * └── app/src/main/java/com/iww/module/
 *     ├── dexkit/
 *     │   ├── DexKit.kt              # 原DexKit入口（保持兼容）
 *     │   ├── core/
 *     │   │   └── DexKitExecutor.kt  # 新的高性能执行器 ⭐
 *     │   ├── cache/
 *     │   │   └── DexCacheManager.kt # 缓存管理器 ⭐
 *     │   ├── search/
 *     │   │   └── DexSearcher.kt     # 搜索工具类 ⭐
 *     │   └── util/
 *     │       └── DexMethodDescriptor.kt # 方法描述符 ⭐
 *     └── xposed/
 *         └── XposedEntry.kt        # Xposed入口（已集成新API）
 *
 * ⭐ 表示本次重构新增的文件
 */
dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    compileOnly(files("libs\\api-82.jar"))
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.cardview:cardview:1.0.0")   // r角卡片
    implementation("com.android.volley:volley:1.2.1")   // 网络权限
    implementation("pl.droidsonroids.gif:android-gif-drawable:1.2.28")
    implementation("com.github.bumptech.glide:glide:4.16.0")

    // ========================================
    // DexKit依赖配置
    // 位置: app/libs/dexkit-2.0.7.aar
    // 用途: 高性能DEX文件解析和搜索
    // 原理: 使用C++/NDK直接解析Dex二进制格式
    // 性能: O(1)搜索复杂度 vs Java反射O(n)
    // ========================================
    implementation(files("libs/dexkit-2.0.7.aar"))

    // DexKit 依赖的 FlatBuffers 库
    implementation("com.google.flatbuffers:flatbuffers-java:23.5.26")

    implementation("org.jetbrains.kotlin:kotlin-reflect:1.9.0")

    // Gson for JSON serialization
    implementation("com.google.code.gson:gson:2.10.1")

    // ========================================
    // Jetpack Compose 依赖
    // ========================================
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

}