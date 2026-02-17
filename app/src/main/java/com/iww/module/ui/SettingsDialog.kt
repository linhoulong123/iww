package com.iww.module.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.iww.module.feature.redpacket.RedPacketConfig
import com.iww.module.feature.redpacket.RedPacketManager
import com.iww.module.xposed.ResourceInjectorHolder

/**
 * 设置对话框
 * 参考 profile001 设计，使用代码动态创建布局
 * 所有资源通过 ResourceInjectorHolder 加载，确保在微信环境中正确显示
 */

object SettingsDialog {

    private const val TAG = "Iww-Xposed"

    // 使用 WeakReference 避免内存泄漏
    private var currentDialogRef: java.lang.ref.WeakReference<Dialog>? = null

    // 当前对话框的根布局引用，用于页面切换
    private var currentRootLayoutRef: java.lang.ref.WeakReference<LinearLayout>? = null

    // 当前内容容器（可切换）
    private var currentContentContainerRef: java.lang.ref.WeakReference<LinearLayout>? = null

    // 页面栈，用于返回导航
    private val pageStack = mutableListOf<PageInfo>()

    // 获取当前对话框（可能为 null）
    private val currentDialog: Dialog?
        get() = currentDialogRef?.get()

    // 获取当前根布局（可能为 null）
    private val currentRootLayout: LinearLayout?
        get() = currentRootLayoutRef?.get()

    // 获取当前内容容器（可能为 null）
    private val currentContentContainer: LinearLayout?
        get() = currentContentContainerRef?.get()

    // 页面信息数据类
    private data class PageInfo(
        val title: String, val contentView: View, val isMainPage: Boolean = false
    )

    // 设计稿基准宽度 1080px
    private const val DESIGN_WIDTH = 1080


    /**
     * 设置项类型枚举
     * 定义所有支持的设置项类型
     */

    enum class SettingItemType {
        /**
         * 可点击项 - 点击进入二级菜单或执行操作
         * 用于：基础设置、聊天功能等主菜单项
         */

        CLICKABLE,

        /**
         * 在当前页面可展开项 - 点击在当前页面展开子项
         * 用于：需要快速查看的子功能
         */
        EXPANDABLE,

        /**
         * 纯开关项 - 只有开启/关闭功能
         * 用于：防撤回、去广告等单一功能
         */
        SWITCH,

        /**
         * 开关 + 可展开组合
         * 左侧开关控制功能，右侧箭头点击展开详细设置
         * 用于：自动回复（开关控制+详细配置）
         */
        SWITCH_EXPANDABLE,

        /**
         * 分隔线 - 用于视觉分组
         */
        DIVIDER,

        /**
         * 输入框项 - 用于文本输入配置
         * 用于：关键词、回复内容等文本配置
         */
        INPUT,

        /**
         * 对话框输入项 - 点击弹出对话框输入
         * 用于：需要确认/取消的输入场景
         */
        INPUT_DIALOG,

        /**
         * 选择框项 - 点击弹出选择对话框
         * 用于：回复模式等需要从多个选项中选择
         */
        SELECT,

        /**
         * 图片选择项 - 显示图片网格供选择
         * 用于：表情包选择等图片选择场景
         */
        IMAGE_PICKER
    }


    data class SettingItem(
        val type: SettingItemType,
        val icon: String = "",
        val title: String = "",
        val subtitle: String = "",
        var isChecked: Boolean = false,
        val children: List<SettingItem> = emptyList(),
        val action: (() -> Unit)? = null,
        val onCheckedChange: ((Boolean) -> Unit)? = null,
        val inputValue: String = "",
        val onInputChange: ((String) -> Unit)? = null,
        val inputHint: String = "",
        val showVariableTags: Boolean = false,
        val selectOptions: List<SelectOption> = emptyList(),
        val selectedOption: String = "",
        val onSelectChange: ((String) -> Unit)? = null,
        val imageList: List<String> = emptyList(),
        val selectedImage: String = "",
        val onImageSelect: ((String) -> Unit)? = null
    )

    data class SelectOption(
        val value: String,
        val label: String,
        val description: String = ""
    )

    /**
     * 创建主菜单（一级菜单）数据
     * 每个项点击后进入二级菜单
     */
    private fun createMainMenuData(activity: Activity): List<SettingItem> {
        return listOf(
            // ========== 基础设置 ==========
            // 类型：CLICKABLE - 点击进入二级菜单
            // 二级菜单包含：防撤回（开关）、自动回复（开关+展开）等
            SettingItem(
                type = SettingItemType.CLICKABLE,
                icon = "icon_setting1",
                title = "基础设置",
                subtitle = "核心功能配置",
                action = {
                    // 点击进入二级菜单
                    showSubMenuDialog(
                        activity, "基础设置", listOf(

                            SettingItem(
                                type = SettingItemType.SWITCH,
                                title = "功能1",
                                subtitle = "功能1",
                                isChecked = false,
                                onCheckedChange = { isOn ->
                                    showToast(activity, "功能1${if (isOn) "已开启" else "已关闭"}")
                                }),


                            SettingItem(
                                type = SettingItemType.SWITCH,
                                title = "功能2",
                                subtitle = "功能2",
                                isChecked = false,
                                onCheckedChange = { isOn ->
                                    showToast(activity, "功能2${if (isOn) "已开启" else "已关闭"}")
                                },
                            ),
                        )
                    )
                }),

            // ========== 聊天功能 ==========
            SettingItem(
                type = SettingItemType.CLICKABLE,
                icon = "icon_chat",
                title = "聊天功能",
                subtitle = "聊天增强功能",
                action = {
                    showSubMenuDialog(
                        activity, "聊天功能", listOf(
                            // 防撤回 - 可展开
                            SettingItem(
                                type = SettingItemType.EXPANDABLE,
                                title = "防撤回",
                                subtitle = "阻止消息撤回",
                                isChecked = false,
                                children = listOf(
                                    //纯开关
                                    SettingItem(
                                        type = SettingItemType.SWITCH,
                                        title = "防撤回总开关",
                                        subtitle = "",
                                        isChecked = false,
                                        onCheckedChange = { isOn ->
                                            showToast(
                                                activity,
                                                "防撤回${if (isOn) "已开启" else "已关闭"}"
                                            )
                                        },
                                    ),

                                    SettingItem(
                                        type = SettingItemType.SWITCH,
                                        title = "保留自己撤回的内容",
                                        subtitle = "",
                                        isChecked = false,
                                        onCheckedChange = { isOn ->
                                            showToast(
                                                activity,
                                                "防撤回${if (isOn) "已开启" else "已关闭"}"
                                            )
                                        },
                                    ),

                                    // 消息防撤回自定义提示 - 点击打开窗口
                                    SettingItem(
                                        type = SettingItemType.INPUT_DIALOG,
                                        title = "消息防撤回自定义提示",
                                        subtitle = "点击输入",
                                        inputHint = "点击下方标签插入变量",
                                        showVariableTags = true
                                    ),

                                    )
                            ),

                            // 骰子控制 - 开关
                            SettingItem(
                                type = SettingItemType.SWITCH,
                                icon = "icon_game",
                                title = "聊天功能2",
                                subtitle = "聊天功能2",
                                isChecked = false,
                                onCheckedChange = { isOn ->
                                    showToast(
                                        activity, "聊天功能2${if (isOn) "已开启" else "已关闭"}"
                                    )
                                },

                                ),

                            // 猜拳控制 - 开关 + 展开
                            SettingItem(
                                type = SettingItemType.SWITCH,
                                icon = "icon_game",
                                title = "聊天功能3",
                                subtitle = "聊天功能3",
                                isChecked = false,
                                onCheckedChange = { isOn ->
                                    showToast(
                                        activity, "功能2${if (isOn) "已开启" else "已关闭"}"
                                    )
                                },

                                ),

                            // 拍一拍增强 - 可展开
                            SettingItem(
                                type = SettingItemType.SWITCH,
                                title = "聊天功能4",

                                )
                        )
                    )
                }),

            // ========== 娱乐功能 ==========
            SettingItem(
                type = SettingItemType.CLICKABLE, 
                icon = "icon_game", 
                title = "娱乐功能", 
                action = {
                    showSubMenuDialog(
                        activity, "娱乐功能", listOf(
                            // 红包功能 - 点击进入三级菜单
                            SettingItem(
                                type = SettingItemType.CLICKABLE,
                                icon = "icon_red_packet",
                                title = "红包功能",
                                subtitle = "自动抢红包相关设置",
                                action = {
                                    showRedPacketSettings(activity)
                                }
                            ),
                            // 其他娱乐功能可以在这里添加
                            SettingItem(
                                type = SettingItemType.SWITCH,
                                title = "娱乐功能1",
                                subtitle = "娱乐功能1描述",
                                isChecked = false,
                                onCheckedChange = { isOn ->
                                    showToast(activity, "娱乐功能1${if (isOn) "已开启" else "已关闭"}")
                                }
                            )
                        )
                    )
                }),

            // ========== 朋友圈 ==========
            SettingItem(
                type = SettingItemType.CLICKABLE,
                icon = "icon_collect",
                title = "朋友圈",
                action = {
                    showSubMenuDialog(
                        activity, "朋友圈", listOf(
                            SettingItem(
                                type = SettingItemType.SWITCH,
                                icon = "icon_security",
                                title = "去广告",
                                subtitle = "去除朋友圈广告",
                                isChecked = false,
                                onCheckedChange = { isOn ->
                                    showToast(activity, "去广告${if (isOn) "已开启" else "已关闭"}")
                                }),
                            SettingItem(
                                type = SettingItemType.SWITCH_EXPANDABLE,
                                icon = "icon_doc",
                                title = "自动点赞",
                                subtitle = "自动点赞好友朋友圈",
                                isChecked = false,
                                onCheckedChange = { isOn ->
                                    showToast(
                                        activity, "自动点赞${if (isOn) "已开启" else "已关闭"}"
                                    )
                                },
                                children = listOf(
                                    SettingItem(
                                        type = SettingItemType.CLICKABLE,
                                        icon = "icon_chat",
                                        title = "选择好友",
                                        action = { showToast(activity, "选择好友") }), SettingItem(
                                        type = SettingItemType.SWITCH,
                                        icon = "icon_security",
                                        title = "智能跳过",
                                        subtitle = "跳过已点赞的内容",
                                        isChecked = true,
                                        onCheckedChange = { isOn ->
                                            showToast(
                                                activity,
                                                "智能跳过${if (isOn) "已开启" else "已关闭"}"
                                            )
                                        })
                                )
                            ),

                            )
                    )
                }),

            // ========== 扩展功能 ==========
            SettingItem(
                type = SettingItemType.CLICKABLE,
                icon = "icon_extend",
                title = "扩展功能",
                action = {
                    showSubMenuDialog(
                        activity, "扩展功能", listOf(
                            SettingItem(
                                type = SettingItemType.CLICKABLE,
                                title = "扩展功能1",
                                action = { showToast(activity, "扩展功能1") }),

                            SettingItem(
                                type = SettingItemType.CLICKABLE,
                                title = "扩展功能2",
                                action = { showToast(activity, "扩展功能2") }),
                        )
                    )
                }),

            // ========== 关于模块 ==========
            SettingItem(
                type = SettingItemType.CLICKABLE,
                icon = "icon_regard",
                title = "关于模块",
                action = {
                    showToast(activity, "Iww Module v1.0")
                })
        )
    }

    /**
     * 显示二级菜单
     * 使用页面切换方式，在同一个Dialog中显示
     *
     * @param activity Activity 上下文
     * @param title 二级菜单标题
     * @param items 二级菜单项列表
     */
    private fun showSubMenuDialog(
        activity: Activity, title: String, items: List<SettingItem>
    ) {
        try {
            Log.i(TAG, "========== 显示二级菜单: $title ==========")

            if (activity.isFinishing || activity.isDestroyed) {
                Log.e(TAG, "❌ Activity 已结束")
                return
            }

            activity.runOnUiThread {
                navigateToSubPage(activity, title, items)
            }
        } catch (e: Throwable) {
            Log.e(TAG, "❌ 显示二级菜单失败: ${e.message}", e)
        }
    }


    /**
     * 显示设置对话框
     */
    fun show(activity: Activity) {
        try {
            Log.i(TAG, "========== 显示设置对话框 ==========")

            if (activity.isFinishing || activity.isDestroyed) {
                Log.e(TAG, "❌ Activity 已结束或销毁")
                return
            }

            activity.runOnUiThread {
                createAndShowDialog(activity)
            }

        } catch (e: Throwable) {
            Log.e(TAG, "❌ 显示设置对话框失败: ${e.message}", e)
        }
    }

    private fun createAndShowDialog(activity: Activity) {
        try {
            // 清空页面栈
            pageStack.clear()

            // 获取屏幕缩放比例
            val scale = getScale(activity)

            // 创建根布局
            val rootLayout = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.WHITE)
            }
            currentRootLayoutRef = java.lang.ref.WeakReference(rootLayout)

            // 创建标题栏（用于二级及以上页面）
            val titleBar = createNavigationTitleBar(activity, "", scale) { }
            titleBar.visibility = View.GONE  // 默认隐藏，主页面不需要
            rootLayout.addView(titleBar)

            // 分隔线
            val divider = View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, pxToDp(activity, 2, scale)
                )
                setBackgroundColor(Color.parseColor("#E0E0E0"))
                visibility = View.GONE  // 默认隐藏
            }
            rootLayout.addView(divider)

            // 创建内容容器（用于页面切换）
            val contentContainer = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                )
            }
            currentContentContainerRef = java.lang.ref.WeakReference(contentContainer)
            rootLayout.addView(contentContainer)

            // 创建主页面内容
            val mainPageContent = createMainPageContent(activity, scale)
            contentContainer.addView(mainPageContent)

            // 保存主页面到栈
            pageStack.add(PageInfo("主页面", mainPageContent, true))

            // 创建对话框
            val dialog = Dialog(activity).apply {
                setContentView(rootLayout)
                setCancelable(true)
                setCanceledOnTouchOutside(true)
            }

            // 设置窗口属性 - 自适应窗口大小
            dialog.window?.apply {
                // 获取 Activity 窗口的实际尺寸（适配小窗模式）
                val decorView = activity.window?.decorView
                val activityWidth =
                    decorView?.width ?: activity.resources.displayMetrics.widthPixels
                val activityHeight =
                    decorView?.height ?: activity.resources.displayMetrics.heightPixels

                // 根据 Activity 窗口大小计算对话框尺寸
                // 小窗模式下使用更小的高度比例，确保不超出窗口
                val heightRatio = if (activityHeight < 1000) 0.75f else 0.82f
                val dialogWidth = (activityWidth * 0.92).toInt()
                val dialogHeight = (activityHeight * heightRatio).toInt()

                Log.i(
                    TAG,
                    "Activity尺寸: ${activityWidth}x${activityHeight}, 对话框尺寸: ${dialogWidth}x${dialogHeight}, 高度比例=$heightRatio"
                )

                val params = attributes
                params.width = dialogWidth
                params.height = dialogHeight
                params.gravity = Gravity.CENTER
                attributes = params

                setBackgroundDrawable(GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 45f
                    setColor(Color.WHITE)
                })

                // 设置输入法弹出时平移布局，防止对话框被挤出屏幕
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
            }

            currentDialogRef = java.lang.ref.WeakReference(dialog)
            dialog.show()
            Log.i(TAG, "✅ 设置对话框已显示")

            // 监听 Activity 窗口大小变化（适配小窗模式切换）
            activity.window?.decorView?.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                if (left != oldLeft || top != oldTop || right != oldRight || bottom != oldBottom) {
                    val newWidth = right - left
                    val newHeight = bottom - top
                    Log.i(TAG, "窗口大小变化: ${newWidth}x${newHeight}")
                    updateDialogSize(activity, dialog, newWidth, newHeight)
                }
            }

        } catch (e: Throwable) {
            Log.e(TAG, "❌ 创建对话框失败: ${e.message}", e)
            Toast.makeText(activity, "打开设置失败", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * 创建主页面内容
     * 包含顶部背景、用户卡片、搜索框和功能列表
     */
    private fun createMainPageContent(activity: Activity, scale: Float): View {
        val mainContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        // 顶部区域容器 - 使用 LinearLayout 垂直布局
        val headerContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // 背景图容器 - 使用 FrameLayout 让背景图完整显示
        val bgContainer = FrameLayout(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                pxToDp(activity, 650, scale)  // 增加高度到 650px，容纳用户卡片和搜索框
            )
        }

        // 背景图 (底层)
        val bgDrawable = loadResource(activity, "bg")
        val bgImageView = ImageView(activity).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
            if (bgDrawable != null) {
                setImageDrawable(bgDrawable)
            } else {
                setBackgroundColor(Color.parseColor("#FF6B6B"))
            }
            // 使用 CENTER_CROP 保持比例，填满容器
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        bgContainer.addView(bgImageView)

        // 顶部栏容器 (包含左侧logo和右侧设置图标) - 显示在背景图上面
        val topBarContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = pxToDp(activity, 30, scale)  // 顶部 30px
            }
            gravity = Gravity.CENTER_VERTICAL
        }

        // Logo 区域 (左侧距离 30px)
        val logoContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ).apply {
                marginStart = pxToDp(activity, 30, scale)  // 左侧 30px
            }
            gravity = Gravity.CENTER_VERTICAL
        }

        // Logo 图标
        val logoDrawable = loadResource(activity, "logo")
        val logoImageView = ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                pxToDp(activity, 200, scale),  // Logo 宽度 200px
                pxToDp(activity, 100, scale)   // Logo 高度 100px
            )
            if (logoDrawable != null) {
                setImageDrawable(logoDrawable)
            } else {
                // 资源加载失败，使用默认背景色
                setBackgroundColor(Color.parseColor("#FF6B6B"))
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        logoContainer.addView(logoImageView)
        topBarContainer.addView(logoContainer)

        // 右侧设置图标 (右侧距离 30px)
        val settingIconContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = pxToDp(activity, 30, scale)  // 右侧 5px
            }
            gravity = Gravity.CENTER_VERTICAL
        }

        val settingDrawable = loadResource(activity, "icon_setting")
        val settingImageView = ImageView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                pxToDp(activity, 65, scale),  // 图标宽度 65px
                pxToDp(activity, 65, scale)   // 图标高度 65px
            )
            if (settingDrawable != null) {
                setImageDrawable(settingDrawable)
            } else {
                // 资源加载失败，使用默认背景色
                setBackgroundColor(Color.parseColor("#CCCCCC"))
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
            isClickable = true
            isFocusable = true
            setOnClickListener {
                Log.i(TAG, "设置图标被点击")
                showToast(activity, "设置")
            }
        }
        settingIconContainer.addView(settingImageView)
        topBarContainer.addView(settingIconContainer)

        bgContainer.addView(topBarContainer)

        // 用户卡片区域 - 放在背景图容器内，底部对齐
        val userCard = createUserCard(activity, scale)
        val userCardParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, pxToDp(activity, 280, scale)  // 设置固定高度 280px
        ).apply {
            gravity = Gravity.BOTTOM  // 底部对齐
            bottomMargin = pxToDp(activity, 180, scale)  // 距离底部 80px，为搜索框留空间
            marginStart = pxToDp(activity, 92, scale)  // 左边距 92px
            marginEnd = pxToDp(activity, 92, scale)  // 右边距 92px
        }
        userCard.layoutParams = userCardParams
        bgContainer.addView(userCard)

        // 搜索框 - 放在背景图容器内，用户卡片下方
        val searchBox = createSearchBox(activity, scale)
        val searchBoxParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            pxToDp(activity, 100, scale)  // 搜索框高度 100px（增加20px）
        ).apply {
            gravity = Gravity.BOTTOM  // 底部对齐
            bottomMargin = pxToDp(activity, 40, scale)  // 距离底部 40px（往上移20px）
            marginStart = pxToDp(activity, 92, scale)  // 左边距 92px
            marginEnd = pxToDp(activity, 92, scale)  // 右边距 92px
        }
        searchBox.layoutParams = searchBoxParams
        bgContainer.addView(searchBox)

        headerContainer.addView(bgContainer)
        mainContainer.addView(headerContainer)

        // 功能列表区域
        val scrollView = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        val featureContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                pxToDp(activity, 92, scale),  // 左边距增加到 150px，与个人信息对齐
                pxToDp(activity, 40, scale),  // 减小顶部间距，因为用户卡片已经向上偏移
                pxToDp(activity, 92, scale), pxToDp(activity, 40, scale)
            )
        }

        // 功能列表数据配置
        val mainMenuItems = createMainMenuData(activity)

        // 创建一级菜单项
        mainMenuItems.forEachIndexed { index, item ->
            val itemView = createSettingItem(
                activity, item, scale, featureContainer, 0, index, "main"
            )
            featureContainer.addView(itemView)

            // 添加间距
            if (index < mainMenuItems.size - 1) {
                featureContainer.addView(View(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, pxToDp(activity, 65, scale)
                    )
                })
            }
        }

        scrollView.addView(featureContainer)
        mainContainer.addView(scrollView)

        return mainContainer
    }

    /**
     * 更新对话框大小
     */
    private fun updateDialogSize(activity: Activity, dialog: Dialog, width: Int, height: Int) {
        try {
            dialog.window?.apply {
                // 根据新的窗口大小计算对话框尺寸
                val heightRatio = if (height < 1000) 0.75f else 0.82f
                val dialogWidth = (width * 0.92).toInt()
                val dialogHeight = (height * heightRatio).toInt()

                Log.i(TAG, "更新对话框尺寸: ${dialogWidth}x${dialogHeight}")

                val params = attributes
                params.width = dialogWidth
                params.height = dialogHeight
                attributes = params
            }
        } catch (e: Exception) {
            Log.e(TAG, "更新对话框大小失败: ${e.message}")
        }
    }

    /**
     * 创建导航标题栏
     * 包含左侧返回按钮（带灰色左箭头）和居中标题
     *
     * @param activity Activity上下文
     * @param title 标题文字
     * @param scale 屏幕缩放比例
     * @param onBack 返回按钮点击回调
     */
    private fun createNavigationTitleBar(
        activity: Activity, title: String, scale: Float, onBack: () -> Unit
    ): LinearLayout {
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, pxToDp(activity, 110, scale)  // 高度 110px
            )
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                pxToDp(activity, 20, scale),  // 左侧内边距 20px
                0, pxToDp(activity, 20, scale),  // 右侧内边距 20px
                0
            )

            // 返回按钮容器（左侧）
            val backContainer = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT
                )
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true

                // 灰色左箭头
                val arrowView = ImageView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        pxToDp(activity, 40, scale),
                        pxToDp(activity, 40, scale)
                    )
                    val drawable = loadResource(activity, "icon_right")
                    if (drawable != null) {
                        setImageDrawable(drawable)
                        rotation = 180f
                    } else {
                        setImageResource(android.R.drawable.ic_media_previous)
                        setColorFilter(Color.parseColor("#999999"))
                        rotation = 180f
                    }
                }
                addView(arrowView)

                // 返回文字
                addView(TextView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginStart = pxToDp(activity, 8, scale)
                    }
                    text = "返回"
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 35 * scale)
                    setTextColor(Color.parseColor("#999999"))
                })

                setOnClickListener { onBack() }
            }
            addView(backContainer)

            // 标题（居中）
            addView(TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f  // 占据剩余空间
                ).apply {
                    marginStart = pxToDp(activity, 20, scale)
                    marginEnd = pxToDp(activity, 20, scale)
                }
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 40 * scale)
                setTextColor(Color.parseColor("#333333"))
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER  // 文字居中
            })

            // 右侧占位（保持标题居中）
            addView(View(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    pxToDp(activity, 100, scale),  // 与左侧返回按钮区域等宽
                    LinearLayout.LayoutParams.MATCH_PARENT
                )
            })
        }
    }

    /**
     * 切换到二级菜单页面
     * 在同一个Dialog中切换内容，而不是新建Dialog
     */
    private fun navigateToSubPage(activity: Activity, title: String, items: List<SettingItem>) {
        try {
            Log.i(TAG, "========== 切换到二级页面: $title ==========")

            if (currentContentContainer == null || currentRootLayout == null) {
                Log.e(TAG, "❌ 内容容器为空")
                return
            }

            // 获取当前页面信息
            val currentPage = pageStack.lastOrNull()
            if (currentPage == null) {
                Log.e(TAG, "❌ 页面栈为空")
                return
            }

            // 创建二级页面内容
            val scale = getScale(activity)
            val subPageContent = createSubPageContent(activity, title, items, scale)

            // 隐藏当前内容
            currentContentContainer?.removeAllViews()

            // 显示标题栏和分隔线
            currentRootLayout?.let { root ->
                // 显示标题栏（第一个子View）
                if (root.childCount > 0) {
                    val titleBar = root.getChildAt(0) as? LinearLayout
                    titleBar?.visibility = View.VISIBLE
                    // 更新标题
                    val titleView = titleBar?.getChildAt(1) as? TextView
                    titleView?.text = title
                    // 更新返回按钮点击事件
                    val backContainer = titleBar?.getChildAt(0) as? LinearLayout
                    backContainer?.setOnClickListener {
                        navigateBack(activity)
                    }
                }
                // 显示分隔线（第二个子View）
                if (root.childCount > 1) {
                    root.getChildAt(1).visibility = View.VISIBLE
                }
            }

            // 添加新页面内容
            currentContentContainer?.addView(subPageContent)

            // 压入页面栈
            pageStack.add(PageInfo(title, subPageContent))

            Log.i(TAG, "✅ 已切换到二级页面: $title, 栈深度: ${pageStack.size}")

        } catch (e: Throwable) {
            Log.e(TAG, "❌ 切换页面失败: ${e.message}", e)
        }
    }

    /**
     * 返回上一页
     */
    private fun navigateBack(activity: Activity) {
        try {
            Log.i(TAG, "========== 返回上一页 ==========")

            if (pageStack.size <= 1) {
                Log.i(TAG, "已经在主页面，关闭对话框")
                currentDialog?.dismiss()
                return
            }

            // 弹出当前页面
            pageStack.removeAt(pageStack.size - 1)

            // 获取上一页
            val previousPage = pageStack.lastOrNull()
            if (previousPage == null) {
                Log.e(TAG, "❌ 上一页为空")
                return
            }

            // 清空当前内容
            currentContentContainer?.removeAllViews()

            // 如果是主页面，隐藏标题栏
            if (previousPage.isMainPage) {
                currentRootLayout?.let { root ->
                    if (root.childCount > 0) {
                        root.getChildAt(0).visibility = View.GONE  // 隐藏标题栏
                    }
                    if (root.childCount > 1) {
                        root.getChildAt(1).visibility = View.GONE  // 隐藏分隔线
                    }
                }
            } else {
                // 更新标题栏标题
                currentRootLayout?.let { root ->
                    if (root.childCount > 0) {
                        val titleBar = root.getChildAt(0) as? LinearLayout
                        val titleView = titleBar?.getChildAt(1) as? TextView
                        titleView?.text = previousPage.title
                    }
                }
            }

            // 恢复上一页内容
            currentContentContainer?.addView(previousPage.contentView)

            Log.i(TAG, "✅ 已返回上一页: ${previousPage.title}, 栈深度: ${pageStack.size}")

        } catch (e: Throwable) {
            Log.e(TAG, "❌ 返回失败: ${e.message}", e)
        }
    }

    /**
     * 创建二级页面内容
     */
    private fun createSubPageContent(
        activity: Activity, title: String, items: List<SettingItem>, scale: Float
    ): View {
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        // 功能列表区域
        val scrollView = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }

        val featureContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                pxToDp(activity, 40, scale),
                pxToDp(activity, 30, scale),
                pxToDp(activity, 40, scale),
                pxToDp(activity, 30, scale)
            )
        }

        // 创建二级菜单项（level=1，表示二级菜单，不显示图标）
        items.forEachIndexed { index, item ->
            val itemView = createSettingItem(
                activity, item, scale, featureContainer, 1, index, "submenu"
            ) { subTitle, subItems ->
                // 点击进入三级页面
                navigateToSubPage(activity, subTitle, subItems)
            }
            featureContainer.addView(itemView)

            // 添加分隔线
            if (index < items.size - 1) {
                featureContainer.addView(createDivider(activity, scale))
            }
        }

        scrollView.addView(featureContainer)
        container.addView(scrollView)

        return container
    }

    /**
     * 创建用户卡片
     * 参考 profile001: 头像 278px，昵称 60px，ID 42px
     */
    private fun createUserCard(activity: Activity, scale: Float): LinearLayout {
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            // 不在这里设置 layoutParams，由调用者设置
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                pxToDp(activity, 20, scale),  // 内边距左 20px
                0, 0, 0
            )

            // 头像 (278px)
            val avatarDrawable = loadResource(activity, "user_avatar")
            val avatar = ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    pxToDp(activity, 278, scale), pxToDp(activity, 278, scale)
                )
                if (avatarDrawable != null) {
                    setImageDrawable(avatarDrawable)
                } else {
                    // 资源加载失败，使用默认背景色
                    setBackgroundColor(Color.parseColor("#DDDDDD"))
                }
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            addView(avatar)

            // 用户信息
            val infoLayout = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply {
                    marginStart = pxToDp(activity, 90, scale)
                }

                // 昵称行 (60px 字体)
                val nameRow = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL

                    val nameText = TextView(activity).apply {
                        text = "机器小怪兽"
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, 48 * scale)
                        setTextColor(Color.BLACK)
                        setTypeface(null, android.graphics.Typeface.BOLD)
                    }
                    addView(nameText)

                    // 编辑图标 (48px)
                    val editDrawable = loadResource(activity, "icon_edit")
                    val editIcon = ImageView(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            pxToDp(activity, 48, scale), pxToDp(activity, 48, scale)
                        ).apply {
                            marginStart = pxToDp(activity, 16, scale)
                        }
                        if (editDrawable != null) {
                            setImageDrawable(editDrawable)
                        } else {
                            // 资源加载失败，使用默认背景色
                            setBackgroundColor(Color.parseColor("#AAAAAA"))
                        }
                    }
                    addView(editIcon)
                }
                addView(nameRow)

                // ID (42px 字体)
                val idText = TextView(activity).apply {
                    text = "ID:2236985"
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 36 * scale)
                    setTextColor(Color.parseColor("#A0A7BA"))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = pxToDp(activity, 16, scale)
                    }
                }
                addView(idText)
            }
            addView(infoLayout)
        }
    }

    /**
     * 创建功能项
     * 参考 profile001: 高度 136px，图标 136px，字体 46px，间距 38px
     */
    /**
     * 创建设置项视图的分发器
     * 根据 SettingItemType 调用对应的创建方法
     *
     * @param activity Activity 上下文
     * @param item 设置项数据
     * @param scale 屏幕缩放比例
     * @param container 父容器，用于插入子菜单
     * @param level 当前层级（0=一级，1=二级，2=三级）
     * @param index 在列表中的索引
     * @param parentTag 父项的 tag，用于生成唯一标识
     * @return 创建好的 View
     */
    private fun createSettingItem(
        activity: Activity,
        item: SettingItem,
        scale: Float,
        container: LinearLayout,
        level: Int,
        index: Int,
        parentTag: String = "root",
        onNavigate: ((String, List<SettingItem>) -> Unit)? = null
    ): View {
        return when (item.type) {
            SettingItemType.DIVIDER -> createDivider(activity, scale)
            SettingItemType.SWITCH -> createSwitchItem(activity, item, scale, level)
            SettingItemType.CLICKABLE -> createClickableItem(
                activity, item, scale, level, onNavigate
            )

            SettingItemType.EXPANDABLE -> createExpandableItem(
                activity, item, scale, container, level, index, parentTag
            )

            SettingItemType.SWITCH_EXPANDABLE -> createSwitchExpandableItem(
                activity, item, scale, container, level, index, parentTag
            )

            SettingItemType.INPUT -> createInputItem(activity, item, scale, level)

            SettingItemType.INPUT_DIALOG -> createInputDialogItem(activity, item, scale, level)

            SettingItemType.SELECT -> createSelectItem(activity, item, scale, level)

            SettingItemType.IMAGE_PICKER -> createImagePickerItem(activity, item, scale, level)
        }
    }

    /**
     * 创建纯开关设置项
     * 布局：[图标] [标题+副标题] [开关]
     */
    private fun createSwitchItem(
        activity: Activity, item: SettingItem, scale: Float, level: Int
    ): LinearLayout {
        val indent = getIndentForLevel(activity, level, scale)

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                pxToDp(activity, if (level == 0) 120 else 110, scale)
            ).apply {
                marginStart = indent
            }
            gravity = Gravity.CENTER_VERTICAL


            // 文字区域
            val textContainer = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply {
                    marginStart = pxToDp(activity, 20, scale)
                }

                addView(TextView(activity).apply {
                    text = item.title
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 38 * scale)
                    setTextColor(Color.parseColor("#333333"))
                })

                if (item.subtitle.isNotEmpty()) {
                    addView(TextView(activity).apply {
                        text = item.subtitle
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, 28 * scale)
                        setTextColor(Color.parseColor("#999999"))
                    })
                }
            }
            addView(textContainer)

            // 开关，添加左右边距与其他控件对齐
            addView(android.widget.Switch(activity).apply {
                isChecked = item.isChecked
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = pxToDp(activity, 20, scale)
                }
                setOnCheckedChangeListener { _, isChecked ->
                    item.isChecked = isChecked
                    item.onCheckedChange?.invoke(isChecked)
                }
            })
        }
    }

    /**
     * 创建可点击设置项
     * 点击进入二级菜单或执行操作
     * 布局：[图标] [标题+副标题] [箭头]
     */
    private fun createClickableItem(
        activity: Activity,
        item: SettingItem,
        scale: Float,
        level: Int,
        onNavigate: ((String, List<SettingItem>) -> Unit)? = null
    ): LinearLayout {
        val indent = getIndentForLevel(activity, level, scale)

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                pxToDp(activity, if (level == 0) 120 else 100, scale)
            ).apply {
                marginStart = indent
            }
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true

            setOnClickListener {
                // 如果有子项且提供了导航回调，则进入下一级页面
                if (item.children.isNotEmpty() && onNavigate != null) {
                    onNavigate(item.title, item.children)
                } else {
                    // 否则执行普通点击动作
                    item.action?.invoke()
                }
            }

            if (level == 0) {
                // 一级菜单：显示图标、高度120px
                if (item.icon.isNotEmpty()) {
                    val iconSize = pxToDp(activity, 80, scale)
                    addView(ImageView(activity).apply {
                        layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
                        val drawable = loadResource(activity, item.icon)
                        if (drawable != null) setImageDrawable(drawable)
                        else setBackgroundColor(Color.parseColor("#CCCCCC"))
                    })
                }

                // 文字区域 - 一级菜单左边距20px
                val textContainer = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    ).apply {
                        marginStart = pxToDp(activity, 25, scale)
                    }

                    addView(TextView(activity).apply {
                        text = item.title
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, 38 * scale)
                        setTextColor(Color.parseColor("#333333"))
                    })

                    if (item.subtitle.isNotEmpty()) {
                        addView(TextView(activity).apply {
                            text = item.subtitle
                            setTextSize(TypedValue.COMPLEX_UNIT_PX, 28 * scale)
                            setTextColor(Color.parseColor("#999999"))
                        })
                    }
                }
                addView(textContainer)
            } else {
                // 二级菜单：不显示图标、高度110px、文字左边距10px
                val textContainer = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    ).apply {
                        marginStart = pxToDp(activity, 20, scale)
                    }

                    addView(TextView(activity).apply {
                        text = item.title
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, 42 * scale)
                        setTextColor(Color.parseColor("#333333"))
                    })

                }
                addView(textContainer)
            }

            // 箭头 - 使用 icon_right 资源，一级和二级独立配置
            if (level == 0) {
                // 一级菜单箭头
                addView(ImageView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        pxToDp(activity, 48, scale), pxToDp(activity, 48, scale)
                    ).apply {
                        marginEnd = pxToDp(activity, 7, scale)
                    }
                    val drawable = loadResource(activity, "icon_right")
                    if (drawable != null) {
                        setImageDrawable(drawable)
                    } else {
                        setImageResource(android.R.drawable.ic_menu_more)
                        setColorFilter(Color.parseColor("#999999"))
                    }
                })
            } else {
                // 二级菜单箭头
                addView(ImageView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        pxToDp(activity, 40, scale), pxToDp(activity, 40, scale)
                    ).apply {
                        marginEnd = pxToDp(activity, 42, scale)
                    }
                    val drawable = loadResource(activity, "icon_right")
                    if (drawable != null) {
                        setImageDrawable(drawable)
                    } else {
                        setImageResource(android.R.drawable.ic_menu_more)
                        setColorFilter(Color.parseColor("#999999"))
                    }
                })
            }
        }
    }

    /**
     * 创建可展开设置项
     * 点击在当前页面展开/收起子菜单
     */
    private fun createExpandableItem(
        activity: Activity,
        item: SettingItem,
        scale: Float,
        container: LinearLayout,
        level: Int,
        index: Int,
        parentTag: String
    ): LinearLayout {
        val currentTag = "${parentTag}_${level}_$index"
        val indent = getIndentForLevel(activity, level, scale)

        val itemView = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                pxToDp(activity, if (level == 0) 120 else 100, scale)
            ).apply {
                marginStart = indent
            }
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true

            setOnClickListener {
                toggleSubMenu(
                    activity, container, this, item.children, level, index, currentTag, scale
                )
            }


            // 文字区域
            val textContainer = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply {
                    // 二级菜单无图标，不需要额外左边距
                    marginStart = pxToDp(activity, 20, scale)
                }

                addView(TextView(activity).apply {
                    text = item.title
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 38 * scale)
                    setTextColor(Color.parseColor("#333333"))
                })

                // 添加"点击详细设置"提示文字
                addView(TextView(activity).apply {
                    text = "点击详细设置"
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 28 * scale)
                    setTextColor(Color.parseColor("#999999"))
                })
            }
            addView(textContainer)

            // 箭头 - 使用 icon_right 资源，与开关控件对齐
            addView(ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    pxToDp(activity, 48, scale), pxToDp(activity, 48, scale)
                ).apply {
                    // 添加右边距，与开关控件对齐
                    marginEnd = pxToDp(activity, 42, scale)
                }
                val drawable = loadResource(activity, "icon_right")
                if (drawable != null) {
                    setImageDrawable(drawable)
                } else {
                    setImageResource(android.R.drawable.ic_menu_more)
                    setColorFilter(Color.parseColor("#999999"))
                }
                rotation = 0f
                tag = "arrow_$currentTag"
            })
        }

        return itemView
    }

    /**
     * 创建"开关 + 可展开"组合项
     * 左侧开关控制功能，右侧箭头点击展开详细设置
     */
    private fun createSwitchExpandableItem(
        activity: Activity,
        item: SettingItem,
        scale: Float,
        container: LinearLayout,
        level: Int,
        index: Int,
        parentTag: String
    ): LinearLayout {
        val currentTag = "${parentTag}_${level}_$index"
        val indent = getIndentForLevel(activity, level, scale)

        val itemView = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                pxToDp(activity, if (level == 0) 120 else 100, scale)
            ).apply {
                marginStart = indent
            }
            gravity = Gravity.CENTER_VERTICAL

            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * scale
                setColor(Color.parseColor(if (item.isChecked) "#E8F5E9" else "#FFFFFF"))
            }
        }

        // 左侧可点击区域（展开）
        val leftArea = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f
            )
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true

            setOnClickListener {
                toggleSubMenu(
                    activity, container, itemView, item.children, level, index, currentTag, scale
                )
            }


            // 文字区域
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply {
                    marginStart = pxToDp(activity, 20, scale)
                }

                addView(TextView(activity).apply {
                    text = item.title
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 38 * scale)
                    setTextColor(Color.parseColor("#333333"))
                })

            })
        }
        itemView.addView(leftArea)

        // 开关（与其他开关控件对齐）
        itemView.addView(android.widget.Switch(activity).apply {
            isChecked = item.isChecked
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = pxToDp(activity, 20, scale)
            }

            setOnCheckedChangeListener { _, isChecked ->
                item.isChecked = isChecked
                item.onCheckedChange?.invoke(isChecked)


                // 如果关闭，自动收起子菜单
                if (!isChecked) {
                    val subMenuTag = "submenu_$currentTag"
                    val existingSubMenu = container.findViewWithTag<LinearLayout>(subMenuTag)
                    if (existingSubMenu != null) {
                        toggleSubMenu(
                            activity,
                            container,
                            itemView,
                            item.children,
                            level,
                            index,
                            currentTag,
                            scale
                        )
                    }
                }
            }
        })

        return itemView
    }

    /**
     * 切换子菜单展开/收起
     */
    private fun toggleSubMenu(
        activity: Activity,
        container: LinearLayout,
        parentView: View,
        children: List<SettingItem>,
        level: Int,
        index: Int,
        parentTag: String,
        scale: Float
    ) {
        val subMenuTag = "submenu_$parentTag"
        val existingSubMenu = container.findViewWithTag<LinearLayout>(subMenuTag)
        val arrowView = parentView.findViewWithTag<ImageView>("arrow_$parentTag")

        if (existingSubMenu != null) {
            // 收起 - 箭头恢复向右（0度）
            existingSubMenu.animate().alpha(0f).setDuration(200)
                .withEndAction { container.removeView(existingSubMenu) }.start()
            arrowView?.animate()?.rotation(0f)?.setDuration(200)?.start()
        } else {
            // 展开 - 箭头向下（90度）
            val subMenuContainer = LinearLayout(activity).apply {
                this.tag = subMenuTag
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    // 展开卡片左侧与父级文字对齐（与父级缩进一致）
                    marginStart = when (level) {
                        0 -> pxToDp(activity, 50, scale)
                        1 -> pxToDp(activity, 50, scale)
                        else -> pxToDp(activity, 100, scale)
                    }
                    marginEnd = pxToDp(activity, 50, scale)  // 卡片右边距
                    topMargin = pxToDp(activity, 10, scale)
                    bottomMargin = pxToDp(activity, 10, scale)
                }

                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 16f * scale
                    setColor(
                        Color.parseColor(
                            when (level) {
                                0 -> "#F5F5F5"
                                1 -> "#FAFAFA"
                                else -> "#FFFFFF"
                            }
                        )
                    )
                }

                setPadding(
                    pxToDp(activity, -50, scale),
                    pxToDp(activity, 20, scale),
                    pxToDp(activity, 25, scale),
                    pxToDp(activity, 20, scale)
                )
            }

            // 递归创建子项
            children.forEachIndexed { childIndex, child ->
                val childView = createSettingItem(
                    activity, child, scale, subMenuContainer, level + 1, childIndex, parentTag
                )
                subMenuContainer.addView(childView)

                if (childIndex < children.size - 1 && child.type != SettingItemType.EXPANDABLE && child.type != SettingItemType.SWITCH_EXPANDABLE) {
                    subMenuContainer.addView(createDivider(activity, scale))
                }
            }

            val parentIndex = container.indexOfChild(parentView)
            container.addView(subMenuContainer, parentIndex + 1)

            subMenuContainer.alpha = 0f
            subMenuContainer.animate().alpha(1f).setDuration(200).start()
            arrowView?.animate()?.rotation(90f)?.setDuration(200)?.start()
        }
    }

    /**
     * 创建输入框设置项
     * 布局：[标题] [输入框]
     */
    private fun createInputItem(
        activity: Activity, item: SettingItem, scale: Float, level: Int
    ): LinearLayout {
        val indent = getIndentForLevel(activity, level, scale)

        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = indent
                topMargin = pxToDp(activity, 10, scale)
                bottomMargin = pxToDp(activity, 10, scale)
            }

            // 标题
            addView(TextView(activity).apply {
                text = item.title
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 55 * scale)
                setTextColor(Color.parseColor("#333333"))
            })

            // 输入框
            addView(android.widget.EditText(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = pxToDp(activity, 10, scale)
                }
                hint = item.inputHint
                setText(item.inputValue)
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 30 * scale)
                setTextColor(Color.parseColor("#333333"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 8f * scale
                    setColor(Color.parseColor("#F5F5F5"))
                    setStroke(1, Color.parseColor("#E0E0E0"))
                }
                setPadding(
                    pxToDp(activity, 15, scale),
                    pxToDp(activity, 15, scale),
                    pxToDp(activity, 15, scale),
                    pxToDp(activity, 15, scale)
                )

                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(
                        s: CharSequence?, start: Int, count: Int, after: Int
                    ) {
                    }

                    override fun onTextChanged(
                        s: CharSequence?, start: Int, before: Int, count: Int
                    ) {
                    }

                    override fun afterTextChanged(s: Editable?) {
                        item.onInputChange?.invoke(s?.toString() ?: "")
                    }
                })
            })
        }
    }

    /**
     * 创建对话框输入项
     * 点击弹出对话框输入，有取消/确认按钮
     */
    private fun createInputDialogItem(
        activity: Activity, item: SettingItem, scale: Float, level: Int
    ): LinearLayout {
        val indent = getIndentForLevel(activity, level, scale)

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                pxToDp(activity, if (level == 0) 120 else 100, scale)
            ).apply {
                marginStart = indent
            }
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true

            setOnClickListener {
                showInputDialog(activity, item, scale)
            }

            // 文字区域
            val textContainer = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply {
                    marginStart = pxToDp(activity, 20, scale)
                }

                addView(TextView(activity).apply {
                    text = item.title
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 38 * scale)
                    setTextColor(Color.parseColor("#333333"))
                })

                // 显示当前值或提示文字
                addView(TextView(activity).apply {
                    text = item.inputValue.takeIf { it.isNotEmpty() } ?: item.subtitle
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 28 * scale)
                    setTextColor(Color.parseColor(if (item.inputValue.isNotEmpty()) "#2196F3" else "#999999"))
                })
            }
            addView(textContainer)

            // 箭头
            addView(ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    pxToDp(activity, 40, scale), pxToDp(activity, 40, scale)
                ).apply {
                    marginEnd = pxToDp(activity, 42, scale)
                }
                val drawable = loadResource(activity, "icon_right")
                if (drawable != null) {
                    setImageDrawable(drawable)
                } else {
                    setImageResource(android.R.drawable.ic_menu_more)
                    setColorFilter(Color.parseColor("#999999"))
                }
            })
        }
    }

    /**
     * 显示输入对话框
     * 自定义样式：背景#EAF2F8，圆角32f，输入框背景#f2f3f4，圆角32f
     */
    private fun showInputDialog(activity: Activity, item: SettingItem, scale: Float) {
        // 获取主对话框宽度（Activity宽度的0.92）
        val mainDialogWidth = ((activity.window?.decorView?.width
            ?: activity.resources.displayMetrics.widthPixels) * 0.92).toInt()
        // 输入框对话框宽度（主对话框的0.9）
        val dialogWidth = (mainDialogWidth * 0.9).toInt()
        // 输入框宽度（输入框窗口的0.9）
        val editTextWidth = (dialogWidth * 0.9).toInt()

        // 创建对话框（先创建，供按钮引用）
        val inputDialog = Dialog(activity)

        // 标题
        val titleView = TextView(activity).apply {
            text = item.title
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 55 * scale)
            setTextColor(Color.parseColor("#333333"))
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = pxToDp(activity, 45, scale)
            }
        }

        // 输入框
        val editText = EditText(activity).apply {
            setText(item.inputValue)
            hint = "请输入内容"
            setHintTextColor(Color.parseColor("#CACFD2"))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 40 * scale)
            setTextColor(Color.parseColor("#333333"))
            gravity = Gravity.START or Gravity.TOP
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 20f * scale
                setColor(Color.parseColor("#f2f3f4"))
                // 无边框线
            }
            setPadding(
                pxToDp(activity, 24, scale),
                pxToDp(activity, 20, scale),
                pxToDp(activity, 24, scale),
                pxToDp(activity, 20, scale)
            )
            layoutParams = LinearLayout.LayoutParams(
                editTextWidth, pxToDp(activity, 200, scale)
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }

        // 取消按钮（宽度为对话框的1/2）
        val cancelButton = TextView(activity).apply {
            text = "取消"
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 45 * scale)
            setTextColor(Color.parseColor("#666666"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                dialogWidth / 2, pxToDp(activity, 90, scale)
            )
            setOnClickListener {
                inputDialog.dismiss()
            }
        }

        // 确认按钮（宽度为对话框的1/2）
        val confirmButton = TextView(activity).apply {
            text = "确认"
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 45 * scale)
            setTextColor(Color.parseColor("#2196F3"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                dialogWidth / 2, pxToDp(activity, 90, scale)
            )
            setOnClickListener {
                val newValue = editText.text?.toString() ?: ""
                item.onInputChange?.invoke(newValue)
                inputDialog.dismiss()
            }
        }

        // 标签数据
        val tags = listOf(
            "微信ID" to "#user#",
            "名称" to "#nickname#",
            "备注" to "#remark#",
            "内容" to "#content#",
            "微信号" to "#alias#",
            "实名" to "#realName#",
            "时间" to "#time#"
        )

        // 创建标签容器（流式布局效果）- 仅当 showVariableTags 为 true 时显示
        val tagContainer = if (item.showVariableTags) {
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = pxToDp(activity, 20, scale)
                    bottomMargin = pxToDp(activity, 20, scale)
                }
            }
        } else null

        // 每行最多显示3个标签
        val tagsPerRow = 3
        var currentRow: LinearLayout? = null

        if (item.showVariableTags) {
            tags.forEachIndexed { index, (label, variable) ->
                if (index % tagsPerRow == 0) {
                    currentRow = LinearLayout(activity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply {
                            bottomMargin = pxToDp(activity, 15, scale)
                            leftMargin = pxToDp(activity, 12, scale)
                        }
                    }
                    tagContainer?.addView(currentRow)
                }

                val tagView = TextView(activity).apply {
                    text = label
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 32 * scale)
                    setTextColor(Color.parseColor("#3498db"))
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 38f * scale
                        setColor(Color.parseColor("#ebf5fb"))
                    }
                    // 根据文字宽度自适应，左右各加5px
                    measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
                    val textWidth = paint.measureText(label).toInt()
                    val tagWidth = textWidth + pxToDp(activity, 20, scale) // 文字宽度 + 10px（左右各5px）
                    setPadding(
                        pxToDp(activity, 5, scale),
                        pxToDp(activity, 12, scale),
                        pxToDp(activity, 5, scale),
                        pxToDp(activity, 12, scale)
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        tagWidth, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginEnd =
                            if ((index + 1) % tagsPerRow != 0) pxToDp(activity, 12, scale) else 0
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        val start = editText.selectionStart.coerceAtLeast(0)
                        val end = editText.selectionEnd.coerceAtLeast(0)
                        editText.text?.replace(
                            start.coerceAtMost(end), start.coerceAtLeast(end), variable
                        )
                    }
                }
                currentRow?.addView(tagView)
            }
        }

        // 标签副标题
        val tagSubtitleView = TextView(activity).apply {
            text = "点击插入变量"
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 28 * scale)
            setTextColor(Color.parseColor("#999999"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = pxToDp(activity, 8, scale)
                bottomMargin = pxToDp(activity, 8, scale)
            }
        }

        // 按钮上方水平分隔线
        val buttonTopDivider = View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, pxToDp(activity, 1, scale)
            ).apply {
                topMargin = pxToDp(activity, 20, scale)
                bottomMargin = pxToDp(activity, 20, scale)
            }
            setBackgroundColor(Color.parseColor("#E0E0E0"))
        }

        // 按钮分隔线（垂直）
        val buttonDivider = View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                pxToDp(activity, 1, scale), pxToDp(activity, 50, scale)
            )
            setBackgroundColor(Color.parseColor("#E0E0E0"))
        }

        // 按钮容器
        val buttonContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(cancelButton)
            addView(buttonDivider)
            addView(confirmButton)
        }

        // 内容容器
        val contentContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                pxToDp(activity, 30, scale),
                pxToDp(activity, 30, scale),
                pxToDp(activity, 30, scale),
                pxToDp(activity, 20, scale)
            )
            addView(titleView)
            addView(editText)
            tagContainer?.let {
                addView(it)
                addView(tagSubtitleView)
            }
            addView(buttonTopDivider)
            addView(buttonContainer)
        }

        // 配置对话框
        inputDialog.apply {
            setContentView(contentContainer)
            setCancelable(true)
            setCanceledOnTouchOutside(true)
            window?.apply {
                setBackgroundDrawable(GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 32f * scale
                    setColor(Color.parseColor("#fdfefe"))
                })
                setLayout(dialogWidth, LinearLayout.LayoutParams.WRAP_CONTENT)
                // 设置输入法弹出时平移布局，防止对话框被挤出屏幕
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
            }
        }

        inputDialog.show()
    }

    /**
     * 创建分隔线
     */
    private fun createDivider(activity: Activity, scale: Float): View {
        return View(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, pxToDp(activity, 1, scale)
            ).apply {
                topMargin = pxToDp(activity, 16, scale)
                bottomMargin = pxToDp(activity, 16, scale)
            }
            setBackgroundColor(Color.parseColor("#E0E0E0"))
        }
    }

    /**
     * 根据层级获取左边缩进
     */
    private fun getIndentForLevel(activity: Activity, level: Int, scale: Float): Int {
        return when (level) {
            0 -> pxToDp(activity, 0, scale)
            1 -> pxToDp(activity, 50, scale)
            2 -> pxToDp(activity, 100, scale)
            else -> pxToDp(activity, 150, scale)
        }
    }

    /**
     * 加载资源
     * 优先使用注入的资源，失败时回退到本地资源
     */
    private fun loadResource(activity: Activity, resName: String): Drawable? {
        val injectedDrawable = ResourceInjectorHolder.getInjectedDrawable(resName)
        if (injectedDrawable != null) {
            Log.d(TAG, "✅ 使用注入资源: $resName")
            return injectedDrawable
        }

        Log.e(TAG, "❌ 无法加载资源: $resName")
        return null
    }

    /**
     * 创建搜索框
     * 圆角 32f，白色背景，带搜索图标和提示文字
     */
    private fun createSearchBox(activity: Activity, scale: Float): LinearLayout {
        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL

            // 设置圆角背景
            val backgroundDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 32f * scale  // 圆角 32f
                setColor(Color.WHITE)
                // 添加轻微阴影效果（通过描边模拟）
                setStroke(1, Color.parseColor("#E0E0E0"))
            }
            background = backgroundDrawable

            // 内边距
            setPadding(
                pxToDp(activity, 24, scale),
                pxToDp(activity, 16, scale),
                pxToDp(activity, 24, scale),
                pxToDp(activity, 16, scale)
            )

            // 搜索图标
            val searchIcon = ImageView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    pxToDp(activity, 40, scale), pxToDp(activity, 40, scale)
                )
                setImageResource(android.R.drawable.ic_search_category_default)
                setColorFilter(Color.parseColor("#999999"))
            }
            addView(searchIcon)

            // 提示文字
            val hintText = TextView(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply {
                    marginStart = pxToDp(activity, 16, scale)
                }
                text = "搜索功能..."
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 32 * scale)
                setTextColor(Color.parseColor("#999999"))
            }
            addView(hintText)
        }
    }

    /**
     * 获取屏幕缩放比例
     * 基于 Activity 窗口实际宽度计算，适配小窗模式
     */
    private fun getScale(activity: Activity): Float {
        // 获取 Activity 窗口的实际宽度
        val decorView = activity.window?.decorView
        val windowWidth = decorView?.width ?: activity.resources.displayMetrics.widthPixels

        // 基于窗口宽度计算缩放比例（以 1080px 为基准）
        val scale = windowWidth.toFloat() / DESIGN_WIDTH.toFloat()

        // 限制缩放范围，防止过大或过小
        return scale.coerceIn(0.5f, 1.2f)
    }

    /**
     * 将设计稿 px 转换为实际 dp
     */
    private fun pxToDp(activity: Activity, px: Int, scale: Float): Int {
        return (px * scale).toInt()
    }

    private fun showToast(activity: Activity, message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
        Log.i(TAG, "点击: $message")
    }

    private fun dismissDialog() {
        currentDialog?.dismiss()
        currentDialogRef = null
        currentRootLayoutRef = null
        currentContentContainerRef = null
    }

    /**
     * 获取配置值
     */
    private fun getConfig(activity: Activity, key: String, defaultValue: String): String {
        return try {
            val prefs =
                activity.getSharedPreferences("iww_settings", android.content.Context.MODE_PRIVATE)
            prefs.getString(key, defaultValue) ?: defaultValue
        } catch (e: Exception) {
            defaultValue
        }
    }

    /**
     * 保存配置值
     */
    private fun saveConfig(activity: Activity, key: String, value: String) {
        try {
            val prefs =
                activity.getSharedPreferences("iww_settings", android.content.Context.MODE_PRIVATE)
            prefs.edit().putString(key, value).apply()
        } catch (e: Exception) {
            Log.e(TAG, "保存配置失败: $key", e)
        }
    }

    /**
     * 显示表情包选择对话框
     */
    private fun showEmojiPickerDialog(activity: Activity) {
        val dialog = Dialog(activity)
        val scale = getScale(activity)
        val rpManager = com.iww.module.feature.redpacket.RedPacketManager.getInstance()

        val emojis = com.iww.module.feature.redpacket.RedPacketConfig.PRESET_EMOJIS
        val gridLayout = android.widget.GridLayout(activity).apply {
            columnCount = 5
            setPadding(
                pxToDp(activity, 20, scale),
                pxToDp(activity, 20, scale),
                pxToDp(activity, 20, scale),
                pxToDp(activity, 20, scale)
            )
        }

        emojis.forEachIndexed { index, emoji ->
            val emojiView = TextView(activity).apply {
                text = emoji
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 50 * scale)
                gravity = Gravity.CENTER
                layoutParams = android.widget.GridLayout.LayoutParams().apply {
                    width = pxToDp(activity, 100, scale)
                    height = pxToDp(activity, 100, scale)
                }
                setOnClickListener {
                    rpManager.updateConfig {
                        replyEmojiIndex = index
                        replyMode = com.iww.module.feature.redpacket.RedPacketConfig.REPLY_MODE_EMOJI
                    }
                    showToast(activity, "已选择表情包: $emoji")
                    dialog.dismiss()
                }
            }
            gridLayout.addView(emojiView)
        }

        dialog.setContentView(gridLayout)
        dialog.window?.apply {
            setBackgroundDrawable(GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 32f * scale
                setColor(Color.parseColor("#fdfefe"))
            })
        }
        dialog.show()
    }

    private fun showListFilterDialog(activity: Activity) {
        val rpManager = com.iww.module.feature.redpacket.RedPacketManager.getInstance()
        val rpConfig = rpManager.getConfig()

        val items = listOf(
            SettingItem(
                type = SettingItemType.CLICKABLE,
                title = "关闭名单过滤",
                subtitle = "抢所有人的红包",
                action = {
                    rpManager.updateConfig {
                        listFilterMode = com.iww.module.feature.redpacket.RedPacketConfig.FILTER_MODE_NONE
                    }
                    showToast(activity, "名单过滤已关闭")
                }
            ),
            SettingItem(
                type = SettingItemType.CLICKABLE,
                title = "白名单模式",
                subtitle = "只抢白名单中的人的红包",
                action = {
                    val currentConfig = rpManager.getConfig()
                    showInputDialog(activity, SettingItem(
                        type = SettingItemType.INPUT,
                        title = "设置白名单",
                        subtitle = "用逗号分隔多个昵称",
                        inputValue = currentConfig.whitelist.joinToString(","),
                        inputHint = "例如: 张三,李四,王五",
                        showVariableTags = false,
                        onInputChange = { value ->
                            val list = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            rpManager.updateConfig {
                                whitelist = list
                                listFilterMode = com.iww.module.feature.redpacket.RedPacketConfig.FILTER_MODE_WHITELIST
                            }
                            showToast(activity, "白名单已设置: ${list.size} 人")
                        }
                    ), getScale(activity))
                }
            ),
            SettingItem(
                type = SettingItemType.CLICKABLE,
                title = "黑名单模式",
                subtitle = "不抢黑名单中的人的红包",
                action = {
                    val currentConfig = rpManager.getConfig()
                    showInputDialog(activity, SettingItem(
                        type = SettingItemType.INPUT,
                        title = "设置黑名单",
                        subtitle = "用逗号分隔多个昵称",
                        inputValue = currentConfig.blacklist.joinToString(","),
                        inputHint = "例如: 广告君,推广号",
                        showVariableTags = false,
                        onInputChange = { value ->
                            val list = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            rpManager.updateConfig {
                                blacklist = list
                                listFilterMode = com.iww.module.feature.redpacket.RedPacketConfig.FILTER_MODE_BLACKLIST
                            }
                            showToast(activity, "黑名单已设置: ${list.size} 人")
                        }
                    ), getScale(activity))
                }
            )
        )

        showSubMenuDialog(activity, "名单过滤设置", items)
    }

    private fun showRedPacketSettings(activity: Activity) {
        val rpManager = com.iww.module.feature.redpacket.RedPacketManager.getInstance()

        val items = ArrayList<SettingItem>()

        items.add(SettingItem(
            type = SettingItemType.SWITCH,
            title = "自动抢红包总开关",
            subtitle = "开启后自动监控并抢红包",
            isChecked = rpManager.getConfig().autoGrabEnabled,
            onCheckedChange = { isOn ->
                rpManager.updateConfig { autoGrabEnabled = isOn }
                showToast(activity, "自动抢红包${if (isOn) "已开启" else "已关闭"}")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.SWITCH,
            title = "延时抢红包",
            subtitle = "开启后延迟一段时间再抢",
            isChecked = rpManager.getConfig().delayGrabEnabled,
            onCheckedChange = { isOn ->
                rpManager.updateConfig { delayGrabEnabled = isOn }
                showToast(activity, "延时抢红包${if (isOn) "已开启" else "已关闭"}")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.INPUT,
            title = "延迟时间(毫秒)",
            subtitle = "当前: ${rpManager.getConfig().delayTimeMs}ms",
            inputValue = rpManager.getConfig().delayTimeMs.toString(),
            inputHint = "请输入延迟时间(毫秒)",
            showVariableTags = false,
            onInputChange = { value ->
                val delay = value.toLongOrNull() ?: 500
                rpManager.updateConfig { delayTimeMs = delay }
                showToast(activity, "延迟时间已设置为 ${delay}ms")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.SWITCH,
            title = "防检测模式",
            subtitle = "增加随机延迟，降低被检测风险",
            isChecked = rpManager.getConfig().antiDetectEnabled,
            onCheckedChange = { isOn ->
                rpManager.updateConfig { antiDetectEnabled = isOn }
                showToast(activity, "防检测模式${if (isOn) "已开启" else "已关闭"}")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.SWITCH,
            title = "自动回复",
            subtitle = "抢红包后自动发送感谢消息",
            isChecked = rpManager.getConfig().autoReplyEnabled,
            onCheckedChange = { isOn ->
                rpManager.updateConfig { autoReplyEnabled = isOn }
                showToast(activity, "自动回复${if (isOn) "已开启" else "已关闭"}")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.SELECT,
            title = "回复模式",
            subtitle = "选择回复方式",
            selectOptions = listOf(
                SelectOption(
                    value = com.iww.module.feature.redpacket.RedPacketConfig.REPLY_MODE_TEXT.toString(),
                    label = "文字回复",
                    description = "发送文字消息"
                ),
                SelectOption(
                    value = com.iww.module.feature.redpacket.RedPacketConfig.REPLY_MODE_EMOJI.toString(),
                    label = "表情包回复",
                    description = "发送表情图片"
                )
            ),
            selectedOption = rpManager.getConfig().replyMode.toString(),
            onSelectChange = { value ->
                val newMode = value.toIntOrNull() ?: com.iww.module.feature.redpacket.RedPacketConfig.REPLY_MODE_TEXT
                rpManager.updateConfig { replyMode = newMode as String }
                showToast(activity, "已切换为${if (newMode == com.iww.module.feature.redpacket.RedPacketConfig.REPLY_MODE_TEXT) "文字回复" else "表情包回复"}")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.INPUT,
            title = "回复文字",
            subtitle = "点击设置回复内容",
            inputValue = rpManager.getConfig().replyText,
            inputHint = "请输入抢红包后的回复文字",
            showVariableTags = true,
            onInputChange = { value ->
                rpManager.updateConfig {
                    replyText = value
                    replyMode = com.iww.module.feature.redpacket.RedPacketConfig.REPLY_MODE_TEXT
                }
                showToast(activity, "回复文字已设置")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.IMAGE_PICKER,
            title = "选择表情包",
            imageList = listOf("redpacket"),
            selectedImage = if (rpManager.getConfig().replyMode == com.iww.module.feature.redpacket.RedPacketConfig.REPLY_MODE_EMOJI) "redpacket" else "",
            onImageSelect = { 
                rpManager.updateConfig { 
                    replyMode = com.iww.module.feature.redpacket.RedPacketConfig.REPLY_MODE_EMOJI
                }
                showToast(activity, "已选择表情包")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.INPUT,
            title = "回复延迟(毫秒)",
            subtitle = "当前: ${rpManager.getConfig().replyDelayMs}ms",
            inputValue = rpManager.getConfig().replyDelayMs.toString(),
            inputHint = "请输入回复延迟时间",
            showVariableTags = false,
            onInputChange = { value ->
                val delay = value.toLongOrNull() ?: 1000
                rpManager.updateConfig { replyDelayMs = delay }
                showToast(activity, "回复延迟已设置为 ${delay}ms")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.SWITCH,
            title = "关键词过滤",
            subtitle = "过滤包含特定关键词的红包",
            isChecked = rpManager.getConfig().keywordFilterEnabled,
            onCheckedChange = { isOn ->
                rpManager.updateConfig { keywordFilterEnabled = isOn }
                showToast(activity, "关键词过滤${if (isOn) "已开启" else "已关闭"}")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.INPUT,
            title = "过滤关键词",
            subtitle = "用逗号分隔多个关键词",
            inputValue = rpManager.getConfig().filterKeywords.joinToString(","),
            inputHint = "例如: 测试,广告,推广",
            showVariableTags = false,
            onInputChange = { value ->
                val keywords = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                rpManager.updateConfig { filterKeywords = keywords }
                showToast(activity, "已设置 ${keywords.size} 个过滤关键词")
            }
        ))

        items.add(SettingItem(
            type = SettingItemType.CLICKABLE,
            title = "名单过滤",
            subtitle = when (rpManager.getConfig().listFilterMode) {
                com.iww.module.feature.redpacket.RedPacketConfig.FILTER_MODE_WHITELIST -> "白名单模式"
                com.iww.module.feature.redpacket.RedPacketConfig.FILTER_MODE_BLACKLIST -> "黑名单模式"
                else -> "已关闭"
            },
            action = {
                showListFilterDialog(activity)
            }
        ))

        showSubMenuDialog(activity, "全自动抢红包", items)
    }

    private fun createSelectItem(
        activity: Activity,
        item: SettingItem,
        scale: Float,
        level: Int
    ): LinearLayout {
        val indent = getIndentForLevel(activity, level, scale)

        return LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                pxToDp(activity, if (level == 0) 120 else 110, scale)
            ).apply {
                marginStart = indent
            }
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, pxToDp(activity, 15, scale), 0, pxToDp(activity, 15, scale))

            isClickable = true
            isFocusable = true

            val selectedLabel = item.selectOptions.find { it.value == item.selectedOption }?.label
                ?: item.selectedOption

            val textContainer = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply {
                    marginStart = pxToDp(activity, 20, scale)
                }

                addView(TextView(activity).apply {
                    text = item.title
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 38 * scale)
                    setTextColor(Color.parseColor("#333333"))
                })

                if (item.subtitle.isNotEmpty()) {
                    addView(TextView(activity).apply {
                        text = item.subtitle
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, 28 * scale)
                        setTextColor(Color.parseColor("#999999"))
                    })
                }
            }
            addView(textContainer)

            addView(TextView(activity).apply {
                text = selectedLabel
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 32 * scale)
                setTextColor(Color.parseColor("#07C160"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = pxToDp(activity, 15, scale)
                }
            })

            addView(ImageView(activity).apply {
                val arrowDrawable = loadResource(activity, "icon_right")
                if (arrowDrawable != null) {
                    setImageDrawable(arrowDrawable)
                    rotation = 90f
                } else {
                    setImageResource(android.R.drawable.arrow_down_float)
                }
                layoutParams = LinearLayout.LayoutParams(
                    pxToDp(activity, 40, scale),
                    pxToDp(activity, 40, scale)
                ).apply {
                    marginEnd = pxToDp(activity, 20, scale)
                }
            })

            setOnClickListener {
                showSelectDialog(activity, item, scale)
            }
        }
    }

    private fun showSelectDialog(
        activity: Activity,
        item: SettingItem,
        scale: Float
    ) {
        val dialog = Dialog(activity)
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                pxToDp(activity, 30, scale),
                pxToDp(activity, 30, scale),
                pxToDp(activity, 30, scale),
                pxToDp(activity, 30, scale)
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 30f * scale
                setColor(Color.WHITE)
            }
        }

        layout.addView(TextView(activity).apply {
            text = item.title
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 42 * scale)
            setTextColor(Color.parseColor("#333333"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, pxToDp(activity, 20, scale))
        })

        for (option in item.selectOptions) {
            val optionView = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    pxToDp(activity, 20, scale),
                    pxToDp(activity, 25, scale),
                    pxToDp(activity, 20, scale),
                    pxToDp(activity, 25, scale)
                )
                isClickable = true

                addView(TextView(activity).apply {
                    text = option.label
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 36 * scale)
                    setTextColor(Color.parseColor("#333333"))
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    )
                })

                if (option.value == item.selectedOption) {
                    addView(ImageView(activity).apply {
                        setImageResource(android.R.drawable.checkbox_on_background)
                        layoutParams = LinearLayout.LayoutParams(
                            pxToDp(activity, 40, scale),
                            pxToDp(activity, 40, scale)
                        )
                        setColorFilter(Color.parseColor("#07C160"))
                    })
                }

                setOnClickListener {
                    item.onSelectChange?.invoke(option.value)
                    dialog.dismiss()
                }
            }

            if (option.description.isNotEmpty()) {
                optionView.addView(TextView(activity).apply {
                    text = option.description
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, 26 * scale)
                    setTextColor(Color.parseColor("#999999"))
                })
            }

            layout.addView(optionView)
        }

        dialog.setContentView(layout)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(
                (activity.resources.displayMetrics.widthPixels * 0.8).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.show()
    }

    private fun createImagePickerItem(
        activity: Activity,
        item: SettingItem,
        scale: Float,
        level: Int
    ): LinearLayout {
        val indent = getIndentForLevel(activity, level, scale)

        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = indent
            }
            setPadding(0, pxToDp(activity, 15, scale), 0, pxToDp(activity, 15, scale))

            val titleView = TextView(activity).apply {
                text = item.title
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 38 * scale)
                setTextColor(Color.parseColor("#333333"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = pxToDp(activity, 20, scale)
                    marginEnd = pxToDp(activity, 20, scale)
                    bottomMargin = pxToDp(activity, 15, scale)
                }
            }
            addView(titleView)

            val gridLayout = android.widget.GridLayout(activity).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = pxToDp(activity, 20, scale)
                    marginEnd = pxToDp(activity, 20, scale)
                }
                columnCount = 5
                rowCount = (item.imageList.size + 4) / 5
            }

            for (imageName in item.imageList) {
                val imageContainer = FrameLayout(activity).apply {
                    layoutParams = android.widget.GridLayout.LayoutParams().apply {
                        width = pxToDp(activity, 120, scale)
                        height = pxToDp(activity, 120, scale)
                        setMargins(
                            pxToDp(activity, 5, scale),
                            pxToDp(activity, 5, scale),
                            pxToDp(activity, 5, scale),
                            pxToDp(activity, 5, scale)
                        )
                    }

                    val imageView = ImageView(activity).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                        scaleType = ImageView.ScaleType.CENTER_CROP

                        val drawable = loadResource(activity, imageName)
                        if (drawable != null) {
                            setImageDrawable(drawable)
                        } else {
                            setBackgroundColor(Color.parseColor("#F0F0F0"))
                        }

                        if (imageName == item.selectedImage) {
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.RECTANGLE
                                cornerRadius = 10f * scale
                                setColor(Color.parseColor("#FFFFFF"))
                                setStroke(pxToDp(activity, 4, scale), Color.parseColor("#07C160"))
                            }
                        }
                    }
                    addView(imageView)

                    if (imageName == item.selectedImage) {
                        addView(ImageView(activity).apply {
                            setImageResource(android.R.drawable.checkbox_on_background)
                            setColorFilter(Color.parseColor("#07C160"))
                            layoutParams = FrameLayout.LayoutParams(
                                pxToDp(activity, 30, scale),
                                pxToDp(activity, 30, scale),
                                Gravity.END or Gravity.TOP
                            )
                        })
                    }

                    setOnClickListener {
                        item.onImageSelect?.invoke(imageName)
                    }
                }
                gridLayout.addView(imageContainer)
            }
            addView(gridLayout)
        }
    }
}
