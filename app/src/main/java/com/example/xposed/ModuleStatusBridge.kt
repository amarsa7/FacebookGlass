package com.example.xposed

/**
 * Self-check bridge hooked by [FacebookGlassEntry] when LSPosed is active for this app.
 * Returns false in normal execution and true when hooked by LSPosed.
 */
object ModuleStatusBridge {
    @JvmStatic
    fun isModuleActive(): Boolean = false

    @JvmStatic
    fun hookedFrameworkVersion(): Int = -1
}
