package com.iww.module.xposed

import android.content.res.Resources
import android.content.res.XModuleResources
import android.graphics.drawable.Drawable
import android.util.Log
import com.iww.module.core.constants.Constants
import de.robv.android.xposed.IXposedHookInitPackageResources
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.callbacks.XC_InitPackageResources

class ResourceInjector : IXposedHookInitPackageResources, IXposedHookZygoteInit {

    private val TAG = "Iww-Xposed"

    private var modulePath: String? = null

    override fun initZygote(sparam: IXposedHookZygoteInit.StartupParam?) {
        modulePath = sparam?.modulePath
    }

    override fun handleInitPackageResources(resparam: XC_InitPackageResources.InitPackageResourcesParam?) {
        if (resparam == null) return

        val packageName = resparam.packageName

        if (packageName != Constants.PACKAGE_NAME_WECHAT) {
            return
        }

        try {
            val activityThreadClass = Class.forName("android.app.ActivityThread")
            val currentActivityThreadMethod = activityThreadClass.getMethod("currentActivityThread")
            val activityThread = currentActivityThreadMethod.invoke(null)
            val getProcessNameMethod = activityThreadClass.getMethod("getProcessName")
            val currentProcess = getProcessNameMethod.invoke(activityThread) as? String
            if (currentProcess != null && currentProcess != Constants.PACKAGE_NAME_WECHAT) {
                return
            }
        } catch (_: Exception) {}

        try {
            val moduleRes = XModuleResources.createInstance(modulePath, resparam.res)

            ResourceInjectorHolder.setWeChatResources(resparam.res)

            val resourcesToInject = listOf(
                "icon_setting",
                "icon_setting1",
                "icon_chat",
                "icon_regard",
                "icon_collect",
                "icon_game",
                "icon_extend",
                "icon_order",
                "icon_edit",
                "icon_right",
                "user_avatar",
                "redpacket",
                "logo",
                "bg"
            )

            val injectedIds = mutableMapOf<String, Int>()

            resourcesToInject.forEach { name ->
                try {
                    val moduleResId = moduleRes.getIdentifier(name, "drawable", "com.iww.module")
                    if (moduleResId == 0) {
                        return@forEach
                    }

                    val fakeResId = resparam.res.addResource(moduleRes, moduleResId)

                    injectedIds[name] = fakeResId
                } catch (_: Exception) {}
            }

            ResourceInjectorHolder.setInjectedIds(injectedIds)

        } catch (e: Exception) {
            Log.e(TAG, "❌ 资源注入失败: ${e.message}")
        }
    }
}

object ResourceInjectorHolder {
    private val injectedIds = mutableMapOf<String, Int>()
    private var weChatResources: Resources? = null

    fun setInjectedIds(ids: Map<String, Int>) {
        injectedIds.clear()
        injectedIds.putAll(ids)
    }

    fun setWeChatResources(resources: Resources) {
        weChatResources = resources
    }

    fun getInjectedId(name: String): Int {
        return injectedIds[name] ?: 0
    }

    fun getAllInjectedIds(): Map<String, Int> {
        return injectedIds.toMap()
    }

    fun getInjectedDrawable(name: String): Drawable? {
        val injectedId = getInjectedId(name)
        if (injectedId == 0) {
            return null
        }

        val resources = weChatResources ?: return null

        return try {
            resources.getDrawable(injectedId, null)
        } catch (_: Exception) {
            null
        }
    }
}
