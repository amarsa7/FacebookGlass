package com.example.xposed

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import com.example.BuildConfig
import com.example.config.GlassConfig
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.util.WeakHashMap

/**
 * Primary LSPosed / Xposed entry point registered in `assets/xposed_init`.
 * Author: Ammar Sahloul
 *
 * Strictly scoped to:
 * 1. Companion app ([BuildConfig.APPLICATION_ID]) — hooks [ModuleStatusBridge] so the
 *    settings UI accurately reports live LSPosed activation status.
 * 2. Official Facebook app (`com.facebook.katana`) — attaches [FacebookGlassController]
 *    via Android Activity lifecycle hooks without depending on obfuscated `X.*` classes.
 */
class FacebookGlassEntry : IXposedHookLoadPackage {

    private val controllers = WeakHashMap<Activity, FacebookGlassController>()
    private var cachedPrefs: XSharedPreferences? = null
    private var cachedConfig: GlassConfig = GlassConfig()
    private var loggedFacebookVersion = false

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        when (lpparam.packageName) {
            BuildConfig.APPLICATION_ID -> hookSelfStatus(lpparam)
            GlassConfig.TARGET_PACKAGE -> hookFacebook(lpparam)
        }
    }

    private fun hookSelfStatus(lpparam: XC_LoadPackage.LoadPackageParam) {
        runCatching {
            val clazz = XposedHelpers.findClass(
                ModuleStatusBridge::class.java.name,
                lpparam.classLoader,
            )
            XposedHelpers.findAndHookMethod(
                clazz,
                "isModuleActive",
                XC_MethodReplacement.returnConstant(true),
            )
            XposedHelpers.findAndHookMethod(
                clazz,
                "hookedFrameworkVersion",
                XC_MethodReplacement.returnConstant(XposedBridge.getXposedVersion()),
            )
            XposedBridge.log(
                "FacebookGlass by $AUTHOR: Self-check bridge active (Xposed API ${XposedBridge.getXposedVersion()})",
            )
        }.onFailure { error ->
            XposedBridge.log("FacebookGlass: Self-check hook failed: ${error.message}")
        }
    }

    private fun hookFacebook(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.processName != GlassConfig.TARGET_PACKAGE) return
        XposedBridge.log(
            "FacebookGlass by $AUTHOR: Initializing inside ${lpparam.packageName} " +
                "(API ${XposedBridge.getXposedVersion()}, SDK ${Build.VERSION.SDK_INT})",
        )

        runCatching {
            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onResume",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        if (!loggedFacebookVersion) {
                            loggedFacebookVersion = true
                            logDetectedFacebookVersion(activity)
                        }
                        if (!shouldAttachToActivity(activity)) return
                        runCatching {
                            val controller = controllers.getOrPut(activity) {
                                FacebookGlassController(activity) { loadRemoteConfig() }
                            }
                            controller.onResume()
                        }.onFailure { e ->
                            XposedBridge.log("FacebookGlass: onResume error: ${e.message}")
                        }
                    }
                },
            )

            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onWindowFocusChanged",
                Boolean::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val hasFocus = param.args.firstOrNull() as? Boolean ?: return
                        if (!hasFocus) return
                        val activity = param.thisObject as? Activity ?: return
                        runCatching { controllers[activity]?.onResume() }
                    }
                },
            )

            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onPause",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        runCatching { controllers[activity]?.onPause() }
                    }
                },
            )

            XposedHelpers.findAndHookMethod(
                Activity::class.java,
                "onDestroy",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        runCatching { controllers.remove(activity)?.onDestroy() }
                    }
                },
            )
        }.onFailure { error ->
            XposedBridge.log("FacebookGlass: Failed hooking Activity lifecycle: ${error.message}")
        }
    }

    private fun logDetectedFacebookVersion(activity: Activity) {
        runCatching {
            val pm = activity.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    GlassConfig.TARGET_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(GlassConfig.TARGET_PACKAGE, 0)
            }
            val versionName = info.versionName ?: "unknown"
            val matched = versionName == GlassConfig.TARGET_VERSION_HINT
            XposedBridge.log(
                "FacebookGlass: Detected Facebook $versionName (code=${info.longVersionCode}, " +
                    "exactTargetMatch=$matched)",
            )
        }
    }

    private fun shouldAttachToActivity(activity: Activity): Boolean {
        if (activity.isFinishing || activity.isDestroyed) return false
        val name = activity.javaClass.name
        val excluded = listOf("Login", "Splash", "Camera", "Story", "Auth", "Browser", "Dialog")
        return excluded.none { name.contains(it, ignoreCase = true) }
    }

    private fun loadRemoteConfig(): GlassConfig {
        return runCatching {
            val prefs = cachedPrefs ?: XSharedPreferences(
                BuildConfig.APPLICATION_ID,
                GlassConfig.PREFS_NAME,
            ).also { cachedPrefs = it }

            if (prefs.hasFileChanged()) {
                prefs.reload()
                if (prefs.file.canRead()) {
                    cachedConfig = GlassConfig.fromPreferences(prefs)
                }
            }
            cachedConfig
        }.getOrElse { error ->
            XposedBridge.log("FacebookGlass: Falling back to default config: ${error.message}")
            cachedConfig
        }
    }

    companion object {
        const val AUTHOR = "Ammar Sahloul"
    }
}
