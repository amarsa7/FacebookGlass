package com.example.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import com.example.config.GlassConfig
import kotlin.math.min

/**
 * Shared real-time Liquid Glass renderer backing both [LiquidGlassCapsuleView]
 * (for FrameLayout/RelativeLayout hosts and live previews) and [LiquidGlassDrawable]
 * (for LinearLayout/ConstraintLayout/Litho hosts where adding child views would alter layout).
 */
class LiquidGlassRenderer(
    private val density: Float,
    private val hostBoundsProvider: () -> RectF,
    private val hostLocationOnScreenProvider: (IntArray) -> Unit,
    private val backdropSourceProvider: () -> ViewGroup?,
    private val excludedFromCaptureProvider: () -> List<View>,
    private val invalidateHost: () -> Unit,
    private val errorLogger: (String) -> Unit = {},
) : Choreographer.FrameCallback {

    private var config: GlassConfig = GlassConfig()
    private var tabCount: Int = 5
    private var selectedIndex: Int = 0
    private var isCapturingBackdrop: Boolean = false
    private var isAnimating: Boolean = false
    private var lastFrameNanos: Long = 0L
    private var loggedCaptureFailure: Boolean = false

    private val spring = SpringSolver(initialPosition = 0f)
    private val clipPath = Path()
    private val capsuleRect = RectF()
    private val indicatorRect = RectF()
    private val locationOnScreenSelf = IntArray(2)
    private val locationOnScreenSource = IntArray(2)

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fallbackFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.25f)
    }
    private val innerHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.9f)
    }
    private val indicatorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val indicatorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.0f)
    }

    private var backdropNode: RenderNode? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        RenderNode("FacebookGlassBackdrop")
    } else {
        null
    }

    fun updateConfig(newConfig: GlassConfig) {
        config = newConfig.sanitized()
        invalidateHost()
    }

    fun setTabCount(count: Int) {
        val safeCount = count.coerceIn(1, 8)
        if (tabCount != safeCount) {
            tabCount = safeCount
            if (selectedIndex >= safeCount) {
                selectedIndex = safeCount - 1
                spring.snapTo(selectedIndex.toFloat())
            }
            invalidateHost()
        }
    }

    fun selectTab(index: Int, animate: Boolean = true, allowChoreographer: Boolean = true) {
        val safe = index.coerceIn(0, (tabCount - 1).coerceAtLeast(0))
        selectedIndex = safe
        if (animate && config.showIndicator && allowChoreographer) {
            spring.setTarget(safe.toFloat())
            startAnimationLoop()
        } else {
            spring.snapTo(safe.toFloat())
            invalidateHost()
        }
    }

    fun refreshBackdrop() {
        if (!isCapturingBackdrop) {
            invalidateHost()
        }
    }

    fun release() {
        stopAnimationLoop()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            backdropNode?.discardDisplayList()
        }
    }

    fun snapIndicator() {
        spring.snapTo(selectedIndex.toFloat())
    }

    private fun startAnimationLoop() {
        if (!isAnimating) {
            isAnimating = true
            lastFrameNanos = 0L
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun stopAnimationLoop() {
        if (isAnimating) {
            isAnimating = false
            Choreographer.getInstance().removeFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isAnimating) return
        val dt = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat()
        }
        lastFrameNanos = frameTimeNanos

        val active = spring.step(dt, config.animationSpeed)
        invalidateHost()
        if (active) {
            Choreographer.getInstance().postFrameCallback(this)
        } else {
            isAnimating = false
        }
    }

    fun draw(canvas: Canvas) {
        if (!config.enabled || isCapturingBackdrop) return
        val raw = hostBoundsProvider()
        if (raw.width() <= 2f || raw.height() <= 2f) return

        capsuleRect.set(raw)
        val cornerRadius = capsuleRect.height() * 0.5f

        drawAmbientShadow(canvas, cornerRadius)

        val renderedHardwareGlass = drawHardwareBackdrop(canvas, cornerRadius)
        if (!renderedHardwareGlass) {
            drawFallbackFrostedCapsule(canvas, cornerRadius)
        }

        if (config.showIndicator && tabCount > 0) {
            drawSlidingIndicator(canvas)
        }

        drawSpecularBorders(canvas, cornerRadius)
    }

    private fun drawAmbientShadow(canvas: Canvas, cornerRadius: Float) {
        shadowPaint.color = Color.argb(38, 0, 0, 0)
        shadowPaint.setShadowLayer(dp(12f), 0f, dp(4f), Color.argb(64, 10, 22, 46))
        canvas.save()
        canvas.drawRoundRect(capsuleRect, cornerRadius, cornerRadius, shadowPaint)
        canvas.restore()
    }

    private fun drawHardwareBackdrop(canvas: Canvas, cornerRadius: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        if (!canvas.isHardwareAccelerated) return false
        val node = backdropNode ?: return false
        val source = backdropSourceProvider() ?: return false
        if (isCapturingBackdrop || source.width <= 0 || source.height <= 0) return false

        return runCatching {
            val w = capsuleRect.width().toInt().coerceAtLeast(1)
            val h = capsuleRect.height().toInt().coerceAtLeast(1)
            val effect = LiquidGlassShader.buildRenderEffect(
                widthPx = w.toFloat(),
                heightPx = h.toFloat(),
                cornerRadiusPx = cornerRadius,
                config = config,
            ) ?: return false

            hostLocationOnScreenProvider(locationOnScreenSelf)
            source.getLocationOnScreen(locationOnScreenSource)
            val dx = (locationOnScreenSource[0] - locationOnScreenSelf[0]).toFloat() - capsuleRect.left
            val dy = (locationOnScreenSource[1] - locationOnScreenSelf[1]).toFloat() - capsuleRect.top

            val excluded = excludedFromCaptureProvider()
            val prevVisibilities = excluded.map { it to it.visibility }

            isCapturingBackdrop = true
            try {
                // Temporarily hide foreground tab bar icons so they never smear into the glass blur
                prevVisibilities.forEach { (view, _) -> view.visibility = View.INVISIBLE }
                node.setPosition(0, 0, w, h)
                node.setRenderEffect(effect)
                val rc = node.beginRecording(w, h)
                rc.translate(dx, dy)
                source.draw(rc)
                node.endRecording()
            } finally {
                prevVisibilities.forEach { (view, vis) -> view.visibility = vis }
                isCapturingBackdrop = false
            }

            clipPath.reset()
            clipPath.addRoundRect(capsuleRect, cornerRadius, cornerRadius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.translate(capsuleRect.left, capsuleRect.top)
            canvas.drawRenderNode(node)
            canvas.restore()
            true
        }.onFailure { err ->
            if (!loggedCaptureFailure) {
                loggedCaptureFailure = true
                errorLogger("FacebookGlass: RenderNode/AGSL backdrop capture fallback: ${err.javaClass.simpleName}: ${err.message}")
            }
        }.getOrDefault(false)
    }

    private fun drawFallbackFrostedCapsule(canvas: Canvas, cornerRadius: Float) {
        val tintInt = (config.tintColorHex and 0xFFFFFFFFL).toInt()
        val r = Color.red(tintInt)
        val g = Color.green(tintInt)
        val b = Color.blue(tintInt)
        val topAlpha = (config.opacity * 215f).toInt().coerceIn(32, 230)
        val bottomAlpha = (config.opacity * 170f).toInt().coerceIn(22, 210)

        fallbackFillPaint.shader = LinearGradient(
            capsuleRect.left,
            capsuleRect.top,
            capsuleRect.left,
            capsuleRect.bottom,
            Color.argb(topAlpha, r, g, b),
            Color.argb(bottomAlpha, r, g, b),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(capsuleRect, cornerRadius, cornerRadius, fallbackFillPaint)
    }

    private fun drawSlidingIndicator(canvas: Canvas) {
        val innerPad = dp(4.5f)
        val usableWidth = (capsuleRect.width() - innerPad * 2f).coerceAtLeast(1f)
        val slotWidth = usableWidth / tabCount
        val stretch = spring.stretchFactor(maxStretch = 0.24f)
        val pillWidth = min(slotWidth * stretch, usableWidth)

        val centerX = capsuleRect.left + innerPad + (spring.position + 0.5f) * slotWidth
        var left = centerX - pillWidth * 0.5f
        var right = centerX + pillWidth * 0.5f

        val minLeft = capsuleRect.left + innerPad
        val maxRight = capsuleRect.right - innerPad
        if (left < minLeft) {
            right += (minLeft - left)
            left = minLeft
        }
        if (right > maxRight) {
            left -= (right - maxRight)
            right = maxRight
        }

        indicatorRect.set(
            left.coerceAtLeast(minLeft),
            capsuleRect.top + innerPad,
            right.coerceAtMost(maxRight),
            capsuleRect.bottom - innerPad,
        )
        val pillRadius = indicatorRect.height() * 0.5f
        val darkTint = isColorDark(config.tintColorHex)

        indicatorFillPaint.shader = LinearGradient(
            indicatorRect.left,
            indicatorRect.top,
            indicatorRect.left,
            indicatorRect.bottom,
            if (darkTint) Color.argb(72, 255, 255, 255) else Color.argb(122, 255, 255, 255),
            if (darkTint) Color.argb(28, 255, 255, 255) else Color.argb(60, 224, 236, 255),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(indicatorRect, pillRadius, pillRadius, indicatorFillPaint)

        indicatorStrokePaint.shader = LinearGradient(
            indicatorRect.left,
            indicatorRect.top,
            indicatorRect.right,
            indicatorRect.bottom,
            Color.argb((170 * config.rimHighlightStrength).toInt(), 255, 255, 255),
            Color.argb((70 * config.rimHighlightStrength).toInt(), 24, 119, 242),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(indicatorRect, pillRadius, pillRadius, indicatorStrokePaint)
    }

    private fun drawSpecularBorders(canvas: Canvas, cornerRadius: Float) {
        val rimAlphaTop = (205 * config.rimHighlightStrength).toInt().coerceIn(0, 240)
        val rimAlphaMid = (55 * config.rimHighlightStrength).toInt().coerceIn(0, 140)
        val rimAlphaBottom = (120 * config.rimHighlightStrength).toInt().coerceIn(0, 190)

        rimStrokePaint.shader = LinearGradient(
            capsuleRect.left,
            capsuleRect.top,
            capsuleRect.right,
            capsuleRect.bottom,
            intArrayOf(
                Color.argb(rimAlphaTop, 255, 255, 255),
                Color.argb(rimAlphaMid, 200, 220, 255),
                Color.argb(rimAlphaBottom, 255, 255, 255),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(capsuleRect, cornerRadius, cornerRadius, rimStrokePaint)

        innerHighlightPaint.color = Color.argb((65 * config.rimHighlightStrength).toInt(), 255, 255, 255)
        val inset = dp(1.4f)
        canvas.drawRoundRect(
            capsuleRect.left + inset,
            capsuleRect.top + inset,
            capsuleRect.right - inset,
            capsuleRect.bottom - inset,
            (cornerRadius - inset).coerceAtLeast(1f),
            (cornerRadius - inset).coerceAtLeast(1f),
            innerHighlightPaint,
        )
    }

    private fun isColorDark(argbHex: Long): Boolean {
        val colorInt = (argbHex and 0xFFFFFFFFL).toInt()
        val luma = (0.299 * Color.red(colorInt) +
            0.587 * Color.green(colorInt) +
            0.114 * Color.blue(colorInt)) / 255.0
        return luma < 0.48
    }

    private fun dp(value: Float): Float = value * density
}

/**
 * Floating Liquid Glass [View] rendered directly behind Facebook's tab icons inside
 * FrameLayout/RelativeLayout containers (and inside the companion app's live preview).
 *
 * Always non-clickable and returns `false` from [onTouchEvent] so every tap and scroll
 * gesture passes directly to Facebook's original views.
 */
class LiquidGlassCapsuleView(
    context: Context,
    private val excludedFromCaptureProvider: () -> List<View> = { emptyList() },
    private val errorLogger: (String) -> Unit = {},
    private val backdropSourceProvider: () -> ViewGroup?,
) : View(context) {

    private val drawBounds = RectF()
    private val renderer = LiquidGlassRenderer(
        density = resources.displayMetrics.density,
        hostBoundsProvider = {
            val pad = 2f * resources.displayMetrics.density
            drawBounds.set(pad, pad, width - pad, height - pad)
            drawBounds
        },
        hostLocationOnScreenProvider = { out -> getLocationOnScreen(out) },
        backdropSourceProvider = backdropSourceProvider,
        excludedFromCaptureProvider = { listOf(this) + excludedFromCaptureProvider() },
        invalidateHost = { invalidate() },
        errorLogger = errorLogger,
    )

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setWillNotDraw(false)
    }

    fun updateConfig(newConfig: GlassConfig) = renderer.updateConfig(newConfig)
    fun setTabCount(count: Int) = renderer.setTabCount(count)
    fun selectTab(index: Int, animate: Boolean = true) =
        renderer.selectTab(index, animate, allowChoreographer = isAttachedToWindow)
    fun refreshBackdrop() = renderer.refreshBackdrop()

    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        renderer.snapIndicator()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        renderer.release()
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        renderer.draw(canvas)
    }
}

/**
 * Background [Drawable] variant of the exact same Liquid Glass renderer.
 * Used when Facebook's bottom bar is nested inside a `LinearLayout`, `ConstraintLayout`,
 * `CoordinatorLayout`, or Litho `ComponentHost`, where inserting a sibling/child View
 * could break layout order or constraints. Android always renders a View's `background`
 * strictly underneath its children (Facebook's real original tab buttons).
 */
class LiquidGlassDrawable(
    private val hostView: ViewGroup,
    private val errorLogger: (String) -> Unit = {},
    backdropSourceProvider: () -> ViewGroup?,
) : Drawable() {

    private var scale: Float = 1.0f
    private val drawBounds = RectF()
    private val renderer = LiquidGlassRenderer(
        density = hostView.resources.displayMetrics.density,
        hostBoundsProvider = {
            val b: Rect = bounds
            val d = hostView.resources.displayMetrics.density
            val insetH = 10f * d
            val insetV = 4f * d
            val rawW = (b.width() - insetH * 2f).coerceAtLeast(1f)
            val rawH = (b.height() - insetV * 2f).coerceAtLeast(1f)
            val scaledW = (rawW * scale.coerceAtMost(1.0f)).coerceAtLeast(1f)
            val scaledH = (rawH * scale).coerceIn(44f * d, (b.height() + 8f * d).coerceAtLeast(44f * d))
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            drawBounds.set(
                cx - scaledW * 0.5f,
                cy - scaledH * 0.5f,
                cx + scaledW * 0.5f,
                cy + scaledH * 0.5f,
            )
            drawBounds
        },
        hostLocationOnScreenProvider = { out -> hostView.getLocationOnScreen(out) },
        backdropSourceProvider = backdropSourceProvider,
        excludedFromCaptureProvider = { listOf(hostView) },
        invalidateHost = { hostView.postInvalidateOnAnimation() },
        errorLogger = errorLogger,
    )

    fun updateConfig(newConfig: GlassConfig) {
        scale = newConfig.sanitized().capsuleScale
        renderer.updateConfig(newConfig)
    }

    fun setTabCount(count: Int) = renderer.setTabCount(count)

    fun selectTab(index: Int, animate: Boolean = true) =
        renderer.selectTab(index, animate, allowChoreographer = hostView.isAttachedToWindow)

    fun refreshBackdrop() = renderer.refreshBackdrop()

    fun release() = renderer.release()

    override fun draw(canvas: Canvas) {
        renderer.draw(canvas)
    }

    override fun setAlpha(alpha: Int) {
        // Opacity is controlled through GlassConfig
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        // Tinting is controlled through GlassConfig
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
