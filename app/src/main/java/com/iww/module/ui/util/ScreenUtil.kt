package com.iww.module.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * ============================================================================
 * 屏幕适配工具类
 * ============================================================================
 *
 * 【设计说明】
 * 本工具类用于将设计稿中的 px 尺寸自动适配到不同分辨率的 Android 设备。
 *
 * 【设计稿基准】
 * - 设计稿宽度：1080px（标准设计稿尺寸）
 * - 所有 UI 标注都基于这个宽度
 *
 * 【适配原理】
 * 1. 获取当前设备的屏幕宽度（px 和 dp）
 * 2. 计算缩放比例：当前屏幕宽度 / 设计稿宽度
 * 3. 将设计稿 px 值乘以缩放比例，转换为设备上的实际尺寸
 *
 * 【使用方式】
 *
 * 1. 间距/宽高适配（转换为 dp）：
 *    Modifier.padding(horizontal = 92.px())
 *    Modifier.size(278.px())
 *    Modifier.height(200.px())
 *
 * 2. 字体大小适配（转换为 sp）：
 *    Text(fontSize = 60.textPx())
 *
 * 3. 直接使用 dp 比例（较少使用）：
 *    Modifier.width(100.realPx())
 *
 * 【注意事项】
 * - 所有扩展函数都必须在 @Composable 函数中调用
 * - 数值直接使用设计稿上的 px 值即可，不需要手动计算
 * - 建议在项目中统一使用此工具，保持适配一致性
 * ============================================================================
 */

/**
 * 设计稿基准宽度（px）
 * 根据实际设计稿修改此值
 */
private const val DesignWidth = 1080f

/**
 * 获取屏幕宽度（像素 px）
 */
@Composable
private fun screenWidthPx() = LocalContext.current.resources.displayMetrics.widthPixels

/**
 * 获取屏幕宽度（dp）
 */
@Composable
private fun screenWidthDp() = LocalConfiguration.current.screenWidthDp

/**
 * 获取屏幕密度
 */
@Composable
private fun density() = LocalDensity.current.density

/**
 * 基于像素的缩放比例
 * 用于精确像素计算
 */
@Composable
private fun ratioPx() = screenWidthPx() / DesignWidth

/**
 * 基于 dp 的缩放比例
 * 用于 dp 相关计算
 */
@Composable
private fun ratioDp() = screenWidthDp() / DesignWidth

/**
 * 将设计稿 px 值转换为 dp
 *
 * 【使用示例】
 * Modifier.padding(92.px())  // 设计稿标注 92px
 * Modifier.size(278.px())    // 设计稿标注 278px
 *
 * @return 适配后的 dp 值
 */
@Composable
fun Float.px() = (this * ratioPx() / density()).dp

@Composable
fun Int.px() = this.toFloat().px()

/**
 * 将设计稿 px 值转换为 dp（基于 dp 比例）
 *
 * 【使用场景】
 * 当需要基于 dp 比例进行适配时使用
 * 一般情况建议使用 px() 方法
 *
 * @return 适配后的 dp 值
 */
@Composable
fun Float.realPx() = (this * ratioDp()).dp

@Composable
fun Int.realPx() = this.toFloat().realPx()

/**
 * 将设计稿 px 值转换为 sp（用于字体）
 *
 * 【使用示例】
 * Text(fontSize = 60.textPx())  // 设计稿标注 60px 字体
 *
 * @return 适配后的 sp 值
 */
@Composable
fun Float.textPx() = (this * ratioPx() / density()).sp

@Composable
fun Int.textPx() = this.toFloat().textPx()
