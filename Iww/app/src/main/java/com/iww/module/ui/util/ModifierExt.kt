package com.iww.module.ui.util

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/**
 * ============================================================================
 * Modifier 扩展函数
 * ============================================================================
 *
 * 【设计说明】
 * 提供常用的 Modifier 扩展，简化代码编写
 *
 * 【使用方式】
 *
 * 1. 无波纹点击效果：
 *    Modifier.clickNoRipple { /* 点击处理 */ }
 *
 *    或带参数：
 *    Modifier.clickNoRipple(
 *        enabled = true,
 *        onClickLabel = "描述",
 *        onClick = { /* 点击处理 */ }
 *    )
 *
 * 【适用场景】
 * - 图片按钮（不需要 Material 波纹效果）
 * - 列表项点击（需要自定义点击效果时）
 * - 任何需要纯点击无视觉反馈的场景
 *
 * 【对比】
 * - Modifier.clickable()：默认带波纹效果
 * - Modifier.clickNoRipple()：无波纹效果，更轻量
 * ============================================================================
 */

/**
 * 无波纹点击效果扩展
 *
 * 与标准 clickable 的区别：
 * - 移除了点击时的波纹/水波纹效果
 * - 适用于需要自定义点击视觉反馈的场景
 *
 * @param enabled 是否启用点击（默认 true）
 * @param onClickLabel 无障碍描述标签（可选）
 * @param onClick 点击回调函数
 *
 * 【使用示例】
 * Box(
 *     modifier = Modifier.clickNoRipple {
 *         // 处理点击事件
 *         navController.navigate("detail")
 *     }
 * ) { ... }
 */
@Composable
fun Modifier.clickNoRipple(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    onClick: () -> Unit
): Modifier {
    return this.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,  // 关键：设置为 null 移除波纹效果
        enabled = enabled,
        onClickLabel = onClickLabel,
        onClick = onClick
    )
}
