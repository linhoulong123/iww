package com.iww.module.feature.redpacket

import com.google.gson.annotations.SerializedName

data class RedPacketConfig(
    @SerializedName("auto_grab_enabled")
    var autoGrabEnabled: Boolean = false,

    @SerializedName("delay_grab_enabled")
    var delayGrabEnabled: Boolean = false,

    @SerializedName("delay_time_ms")
    var delayTimeMs: Long = 500,

    @SerializedName("auto_reply_enabled")
    var autoReplyEnabled: Boolean = false,

    @SerializedName("reply_mode")
    var replyMode: String = "text",

    @SerializedName("reply_text")
    var replyText: String = "谢谢老板~",

    @SerializedName("reply_emoji_index")
    var replyEmojiIndex: Int = 0,

    @SerializedName("keyword_filter_enabled")
    var keywordFilterEnabled: Boolean = false,

    @SerializedName("filter_keywords")
    var filterKeywords: List<String> = emptyList(),

    @SerializedName("list_filter_mode")
    var listFilterMode: String = "none",

    @SerializedName("whitelist")
    var whitelist: List<String> = emptyList(),

    @SerializedName("blacklist")
    var blacklist: List<String> = emptyList(),

    @SerializedName("reply_delay_ms")
    var replyDelayMs: Long = 1000,

    @SerializedName("anti_detect_enabled")
    var antiDetectEnabled: Boolean = true
) {
    companion object {
        const val REPLY_MODE_TEXT = "text"
        const val REPLY_MODE_EMOJI = "emoji"

        const val FILTER_MODE_NONE = "none"
        const val FILTER_MODE_WHITELIST = "whitelist"
        const val FILTER_MODE_BLACKLIST = "blacklist"

        val PRESET_EMOJIS = listOf(
            "[微笑]", "[撇嘴]", "[色]", "[发呆]", "[得意]",
            "[流泪]", "[害羞]", "[闭嘴]", "[睡]", "[大哭]",
            "[尴尬]", "[发怒]", "[调皮]", "[呲牙]", "[惊讶]",
            "[难过]", "[酷]", "[冷汗]", "[抓狂]", "[吐]",
            "[偷笑]", "[可爱]", "[白眼]", "[傲慢]", "[饥饿]",
            "[困]", "[惊恐]", "[流汗]", "[憨笑]", "[大兵]",
            "[奋斗]", "[咒骂]", "[疑问]", "[嘘]", "[晕]",
            "[折磨]", "[衰]", "[骷髅]", "[敲打]", "[再见]",
            "[擦汗]", "[抠鼻]", "[鼓掌]", "[糗大了]", "[坏笑]",
            "[左哼哼]", "[右哼哼]", "[哈欠]", "[鄙视]", "[委屈]",
            "[快哭了]", "[阴险]", "[亲亲]", "[吓]", "[可怜]",
            "[菜刀]", "[西瓜]", "[啤酒]", "[篮球]", "[乒乓]",
            "[咖啡]", "[饭]", "[猪头]", "[玫瑰]", "[凋谢]",
            "[嘴唇]", "[爱心]", "[心碎]", "[蛋糕]", "[闪电]",
            "[炸弹]", "[刀]", "[足球]", "[瓢虫]", "[便便]",
            "[月亮]", "[太阳]", "[礼物]", "[拥抱]", "[强]",
            "[弱]", "[握手]", "[胜利]", "[抱拳]", "[勾引]",
            "[拳头]", "[差劲]", "[爱你]", "[NO]", "[OK]",
            "[爱情]", "[飞吻]", "[跳跳]", "[发抖]", "[怄火]",
            "[转圈]", "[磕头]", "[回头]", "[跳绳]", "[挥手]",
            "[激动]", "[街舞]", "[献吻]", "[左太极]", "[右太极]"
        )
    }

    fun getSelectedEmoji(): String {
        return if (replyEmojiIndex in PRESET_EMOJIS.indices) {
            PRESET_EMOJIS[replyEmojiIndex]
        } else {
            PRESET_EMOJIS[0]
        }
    }

    fun getReplyContent(): String {
        return when (replyMode) {
            REPLY_MODE_EMOJI -> getSelectedEmoji()
            else -> replyText
        }
    }

    fun shouldGrab(senderName: String, messageContent: String): Boolean {
        if (keywordFilterEnabled && filterKeywords.isNotEmpty()) {
            for (keyword in filterKeywords) {
                if (messageContent.contains(keyword)) {
                    return false
                }
            }
        }

        return when (listFilterMode) {
            FILTER_MODE_WHITELIST -> whitelist.contains(senderName)
            FILTER_MODE_BLACKLIST -> !blacklist.contains(senderName)
            else -> true
        }
    }

    fun getActualDelayTime(): Long {
        return if (antiDetectEnabled && delayGrabEnabled) {
            delayTimeMs + (0..200).random()
        } else if (delayGrabEnabled) {
            delayTimeMs
        } else {
            0
        }
    }
}
