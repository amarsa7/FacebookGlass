package com.example.config

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences

/**
 * Immutable configuration shared between the companion settings app and the
 * LSPosed hook injected into `com.facebook.katana`.
 */
data class GlassConfig(
    val enabled: Boolean = true,
    val blurRadius: Float = 26f,
    val opacity: Float = 0.56f,
    val refractionStrength: Float = 0.65f,
    val chromaticDispersion: Float = 0.35f,
    val rimHighlightStrength: Float = 0.78f,
    val tintColorHex: Long = 0xFFFFFFFFL,
    val animationSpeed: Float = 1.0f,
    val capsuleScale: Float = 1.0f,
    val showIndicator: Boolean = true,
    val hideOnScroll: Boolean = true,
) {
    /** Returns a copy with every numeric parameter clamped to its supported bounds. */
    fun sanitized(): GlassConfig = copy(
        blurRadius = blurRadius.coerceIn(MIN_BLUR, MAX_BLUR),
        opacity = opacity.coerceIn(MIN_OPACITY, MAX_OPACITY),
        refractionStrength = refractionStrength.coerceIn(0f, 1f),
        chromaticDispersion = chromaticDispersion.coerceIn(0f, 1f),
        rimHighlightStrength = rimHighlightStrength.coerceIn(0f, 1f),
        tintColorHex = tintColorHex or 0xFF000000L,
        animationSpeed = animationSpeed.coerceIn(MIN_SPEED, MAX_SPEED),
        capsuleScale = capsuleScale.coerceIn(MIN_SCALE, MAX_SCALE),
    )

    fun writeTo(prefs: SharedPreferences): Boolean {
        val clean = sanitized()
        return prefs.edit()
            .putBoolean(KEY_ENABLED, clean.enabled)
            .putFloat(KEY_BLUR_RADIUS, clean.blurRadius)
            .putFloat(KEY_OPACITY, clean.opacity)
            .putFloat(KEY_REFRACTION, clean.refractionStrength)
            .putFloat(KEY_DISPERSION, clean.chromaticDispersion)
            .putFloat(KEY_RIM_HIGHLIGHT, clean.rimHighlightStrength)
            .putLong(KEY_TINT_COLOR, clean.tintColorHex)
            .putFloat(KEY_ANIM_SPEED, clean.animationSpeed)
            .putFloat(KEY_CAPSULE_SCALE, clean.capsuleScale)
            .putBoolean(KEY_SHOW_INDICATOR, clean.showIndicator)
            .putBoolean(KEY_HIDE_ON_SCROLL, clean.hideOnScroll)
            .commit()
    }

    companion object {
        const val PREFS_NAME = "facebook_glass_prefs"
        const val TARGET_PACKAGE = "com.facebook.katana"
        const val TARGET_VERSION_HINT = "591.1.0.61.56"

        const val MIN_BLUR = 0f
        const val MAX_BLUR = 60f
        const val MIN_OPACITY = 0.08f
        const val MAX_OPACITY = 0.95f
        const val MIN_SPEED = 0.4f
        const val MAX_SPEED = 2.0f
        const val MIN_SCALE = 0.84f
        const val MAX_SCALE = 1.16f

        const val KEY_ENABLED = "enabled"
        const val KEY_BLUR_RADIUS = "blur_radius"
        const val KEY_OPACITY = "opacity"
        const val KEY_REFRACTION = "refraction_strength"
        const val KEY_DISPERSION = "chromatic_dispersion"
        const val KEY_RIM_HIGHLIGHT = "rim_highlight_strength"
        const val KEY_TINT_COLOR = "tint_color_hex"
        const val KEY_ANIM_SPEED = "animation_speed"
        const val KEY_CAPSULE_SCALE = "capsule_scale"
        const val KEY_SHOW_INDICATOR = "show_indicator"
        const val KEY_HIDE_ON_SCROLL = "hide_on_scroll"

        fun fromPreferences(prefs: SharedPreferences): GlassConfig {
            return GlassConfig(
                enabled = prefs.getBoolean(KEY_ENABLED, true),
                blurRadius = prefs.getFloat(KEY_BLUR_RADIUS, 26f),
                opacity = prefs.getFloat(KEY_OPACITY, 0.56f),
                refractionStrength = prefs.getFloat(KEY_REFRACTION, 0.65f),
                chromaticDispersion = prefs.getFloat(KEY_DISPERSION, 0.35f),
                rimHighlightStrength = prefs.getFloat(KEY_RIM_HIGHLIGHT, 0.78f),
                tintColorHex = prefs.getLong(KEY_TINT_COLOR, 0xFFFFFFFFL),
                animationSpeed = prefs.getFloat(KEY_ANIM_SPEED, 1.0f),
                capsuleScale = prefs.getFloat(KEY_CAPSULE_SCALE, 1.0f),
                showIndicator = prefs.getBoolean(KEY_SHOW_INDICATOR, true),
                hideOnScroll = prefs.getBoolean(KEY_HIDE_ON_SCROLL, true),
            ).sanitized()
        }
    }
}

data class GlassTintSwatch(
    val id: String,
    val labelAr: String,
    val colorHex: Long,
)

data class GlassPreset(
    val id: String,
    val labelAr: String,
    val config: GlassConfig,
)

object GlassCatalog {
    val tintSwatches = listOf(
        GlassTintSwatch("frost_white", "ثلجي", 0xFFFFFFFFL),
        GlassTintSwatch("meta_blue", "أزرق ميتا", 0xFF1877F2L),
        GlassTintSwatch("ice_cyan", "سماوي", 0xFF5CE1E6L),
        GlassTintSwatch("obsidian", "دخاني داكن", 0xFF101828L),
        GlassTintSwatch("rose_mist", "وردي شفاف", 0xFFF2A6C6L),
        GlassTintSwatch("mint_glass", "زمردي", 0xFF5AE4A8L),
    )

    val presets = listOf(
        GlassPreset(
            id = "ios_crystal",
            labelAr = "كريستال نقي",
            config = GlassConfig(
                enabled = true,
                blurRadius = 26f,
                opacity = 0.52f,
                refractionStrength = 0.70f,
                chromaticDispersion = 0.38f,
                rimHighlightStrength = 0.85f,
                tintColorHex = 0xFFFFFFFFL,
                animationSpeed = 1.0f,
                capsuleScale = 1.0f,
                showIndicator = true,
                hideOnScroll = true,
            ),
        ),
        GlassPreset(
            id = "dark_smoke",
            labelAr = "زجاج داكن",
            config = GlassConfig(
                enabled = true,
                blurRadius = 34f,
                opacity = 0.62f,
                refractionStrength = 0.58f,
                chromaticDispersion = 0.25f,
                rimHighlightStrength = 0.72f,
                tintColorHex = 0xFF101828L,
                animationSpeed = 1.0f,
                capsuleScale = 1.0f,
                showIndicator = true,
                hideOnScroll = true,
            ),
        ),
        GlassPreset(
            id = "meta_ice",
            labelAr = "جليد أزرق",
            config = GlassConfig(
                enabled = true,
                blurRadius = 22f,
                opacity = 0.44f,
                refractionStrength = 0.80f,
                chromaticDispersion = 0.45f,
                rimHighlightStrength = 0.90f,
                tintColorHex = 0xFF1877F2L,
                animationSpeed = 1.15f,
                capsuleScale = 1.02f,
                showIndicator = true,
                hideOnScroll = true,
            ),
        ),
        GlassPreset(
            id = "vivid_prism",
            labelAr = "منشور حيوي",
            config = GlassConfig(
                enabled = true,
                blurRadius = 18f,
                opacity = 0.34f,
                refractionStrength = 0.95f,
                chromaticDispersion = 0.85f,
                rimHighlightStrength = 0.96f,
                tintColorHex = 0xFF5CE1E6L,
                animationSpeed = 1.35f,
                capsuleScale = 1.04f,
                showIndicator = true,
                hideOnScroll = true,
            ),
        ),
    )
}

/**
 * Manages SharedPreferences persistence with LSPosed New XSharedPreferences support.
 * When LSPosed hooks this app (`xposedsharedprefs=true`), `MODE_WORLD_READABLE` succeeds
 * and settings are immediately visible inside `com.facebook.katana`.
 */
class GlassConfigStore(private val context: Context) {

    data class StorageHandle(
        val prefs: SharedPreferences,
        val isWorldReadable: Boolean,
    )

    @Suppress("DEPRECATION")
    @SuppressLint("WorldReadableFiles")
    private fun openPreferences(): StorageHandle {
        return try {
            val prefs = context.getSharedPreferences(
                GlassConfig.PREFS_NAME,
                Context.MODE_WORLD_READABLE,
            )
            StorageHandle(prefs = prefs, isWorldReadable = true)
        } catch (_: SecurityException) {
            val prefs = context.getSharedPreferences(
                GlassConfig.PREFS_NAME,
                Context.MODE_PRIVATE,
            )
            StorageHandle(prefs = prefs, isWorldReadable = false)
        }
    }

    private val handle: StorageHandle = openPreferences()

    val isWorldReadable: Boolean
        get() = handle.isWorldReadable

    fun load(): GlassConfig = GlassConfig.fromPreferences(handle.prefs)

    fun save(config: GlassConfig): Boolean = config.writeTo(handle.prefs)

    fun reset(): GlassConfig {
        val defaults = GlassConfig()
        save(defaults)
        return defaults
    }
}
