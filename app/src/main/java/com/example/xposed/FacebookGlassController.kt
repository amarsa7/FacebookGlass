package com.example.xposed

import android.app.Activity
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ActionMode
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.SearchEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.RelativeLayout
import com.example.config.GlassConfig
import com.example.glass.LiquidGlassCapsuleView
import com.example.glass.LiquidGlassDrawable
import de.robv.android.xposed.XposedBridge
import java.lang.ref.WeakReference

/**
 * Manages attaching the real Liquid Glass capsule directly onto the live
 * `com.facebook.katana` bottom navigation bar without altering Facebook's
 * business logic, overriding View.OnTouchListener, or corrupting layout order.
 *
 * Attachment strategy:
 * - For `FrameLayout` / `RelativeLayout` parents: inserts [LiquidGlassCapsuleView]
 *   immediately behind the detected navigation bar in z-order.
 * - For `LinearLayout` / `ConstraintLayout` / `CoordinatorLayout` / Litho `ComponentHost`:
 *   attaches [LiquidGlassDrawable] as `navBar.background` so Android draws the glass
 *   strictly beneath Facebook's original icons with zero child-order disruption.
 *
 * Touch observation uses a pass-through [Window.Callback] wrapper so Facebook's
 * original click, long-press, ripple, and Litho touch listeners remain 100% untouched.
 */
class FacebookGlassController(
    activity: Activity,
    private val logSink: (String) -> Unit = { msg -> runCatching { XposedBridge.log(msg) } },
    private val configProvider: () -> GlassConfig,
) {
    private enum class AttachmentMode { NONE, OVERLAY_VIEW, BACKGROUND_DRAWABLE }

    private val activityRef = WeakReference(activity)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var config: GlassConfig = configProvider()
    private var attachedNavBar: WeakReference<ViewGroup>? = null
    private var attachmentMode: AttachmentMode = AttachmentMode.NONE
    private var originalNavBackground: Drawable? = null
    private var originalNavElevation: Float = 0f
    private var originalNavClipChildren: Boolean = true
    private var originalNavClipToPadding: Boolean = true
    private var originalWindowCallback: Window.Callback? = null
    private var installedCallbackProxy: SafeTouchObserverCallback? = null
    private var attachedTabViews: List<WeakReference<View>> = emptyList()
    private var glassView: LiquidGlassCapsuleView? = null
    private var glassDrawable: LiquidGlassDrawable? = null
    private var backdropSourceRef: WeakReference<ViewGroup>? = null
    private var lastSelectedTab = 0
    private var isBarHiddenByScroll = false
    private var lastScrollY = -1
    private var scrollDeltaAccumulator = 0
    private var isDestroyed = false

    private val tempRect = Rect()
    private val layoutDebounceRunnable = Runnable {
        if (!isDestroyed) evaluateAndAttach()
    }

    private val globalLayoutListener = ViewTreeObserver.OnGlobalLayoutListener {
        if (isDestroyed) return@OnGlobalLayoutListener
        mainHandler.removeCallbacks(layoutDebounceRunnable)
        mainHandler.postDelayed(layoutDebounceRunnable, 120L)
    }

    private val scrollChangedListener = ViewTreeObserver.OnScrollChangedListener {
        if (isDestroyed) return@OnScrollChangedListener
        handleFeedScroll()
    }

    fun onResume() {
        config = configProvider()
        val activity = activityRef.get() ?: return
        val decor = activity.window?.decorView as? ViewGroup ?: return

        runCatching {
            decor.viewTreeObserver.removeOnGlobalLayoutListener(globalLayoutListener)
            decor.viewTreeObserver.addOnGlobalLayoutListener(globalLayoutListener)
            decor.viewTreeObserver.removeOnScrollChangedListener(scrollChangedListener)
            decor.viewTreeObserver.addOnScrollChangedListener(scrollChangedListener)
        }

        glassView?.updateConfig(config)
        glassDrawable?.updateConfig(config)
        if (!config.enabled) {
            restoreOriginalNavBar()
            return
        }
        mainHandler.postDelayed(layoutDebounceRunnable, 180L)
    }

    fun onPause() {
        mainHandler.removeCallbacks(layoutDebounceRunnable)
    }

    fun onDestroy() {
        isDestroyed = true
        mainHandler.removeCallbacks(layoutDebounceRunnable)
        activityRef.get()?.window?.decorView?.let { decor ->
            runCatching {
                decor.viewTreeObserver.removeOnGlobalLayoutListener(globalLayoutListener)
                decor.viewTreeObserver.removeOnScrollChangedListener(scrollChangedListener)
            }
        }
        restoreOriginalNavBar()
    }

    private fun evaluateAndAttach() {
        val activity = activityRef.get() ?: return
        val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content) ?: return

        val latest = configProvider()
        if (latest != config) {
            config = latest
            glassView?.updateConfig(config)
            glassDrawable?.updateConfig(config)
        }

        if (!config.enabled || isKeyboardVisible(contentRoot)) {
            glassView?.visibility = View.GONE
            if (!config.enabled) restoreOriginalNavBar()
            return
        }

        val density = activity.resources.displayMetrics.density
        val candidate = NavBarDetector.findBestCandidate(contentRoot, density)
        if (candidate == null) {
            glassView?.visibility = View.GONE
            return
        }

        val currentNav = attachedNavBar?.get()
        if (currentNav !== candidate.container) {
            restoreOriginalNavBar()
            attachToCandidate(activity, contentRoot, candidate, density)
        } else {
            updateAttachedState(contentRoot, candidate, density)
        }
    }

    private fun attachToCandidate(
        activity: Activity,
        contentRoot: ViewGroup,
        candidate: NavBarCandidate,
        density: Float,
    ) {
        val navBar = candidate.container
        runCatching {
            attachedNavBar = WeakReference(navBar)
            originalNavBackground = navBar.background
            originalNavElevation = navBar.elevation
            originalNavClipChildren = navBar.clipChildren
            originalNavClipToPadding = navBar.clipToPadding

            val source = findBackdropSource(contentRoot, navBar)
            backdropSourceRef = WeakReference(source)
            val initialIndex = NavBarDetector.detectSelectedIndex(candidate.tabViews)
            lastSelectedTab = initialIndex
            attachedTabViews = candidate.tabViews.map { WeakReference(it) }

            navBar.clipChildren = false
            navBar.clipToPadding = false

            val parent = navBar.parent
            if (parent is FrameLayout || parent is RelativeLayout) {
                val navIndex = parent.indexOfChild(navBar).coerceAtLeast(0)
                navBar.setBackgroundColor(Color.TRANSPARENT)
                navBar.elevation = 0f

                val capsule = LiquidGlassCapsuleView(
                    context = navBar.context,
                    excludedFromCaptureProvider = { listOfNotNull(attachedNavBar?.get()) },
                    errorLogger = logSink,
                    backdropSourceProvider = { backdropSourceRef?.get() },
                ).apply {
                    updateConfig(config)
                    setTabCount(candidate.tabViews.size)
                    selectTab(initialIndex, animate = false)
                }

                val params = when (parent) {
                    is FrameLayout -> FrameLayout.LayoutParams(
                        candidate.boundsInRoot.width(),
                        candidate.boundsInRoot.height(),
                        Gravity.TOP or Gravity.START,
                    )
                    is RelativeLayout -> RelativeLayout.LayoutParams(
                        candidate.boundsInRoot.width(),
                        candidate.boundsInRoot.height(),
                    )
                    else -> ViewGroup.LayoutParams(
                        candidate.boundsInRoot.width(),
                        candidate.boundsInRoot.height(),
                    )
                }
                parent.addView(capsule, navIndex, params)
                glassView = capsule
                attachmentMode = AttachmentMode.OVERLAY_VIEW
            } else {
                // Layout-safe path for LinearLayout / ConstraintLayout / Litho ComponentHost:
                // render the real Liquid Glass backdrop directly as navBar.background
                // without reordering children or adding extra layout slots.
                val drawable = LiquidGlassDrawable(
                    hostView = navBar,
                    errorLogger = logSink,
                    backdropSourceProvider = { backdropSourceRef?.get() },
                ).apply {
                    updateConfig(config)
                    setTabCount(candidate.tabViews.size)
                    selectTab(initialIndex, animate = false)
                }
                navBar.background = drawable
                glassDrawable = drawable
                attachmentMode = AttachmentMode.BACKGROUND_DRAWABLE
            }

            installWindowTouchObserver(activity)
            updateAttachedState(contentRoot, candidate, density)
            logSink(
                "FacebookGlass [Ammar Sahloul]: Attached mode=$attachmentMode " +
                    "tabs=${candidate.tabViews.size} score=${candidate.score} " +
                    "host=${navBar.javaClass.simpleName} parent=${parent?.javaClass?.simpleName}",
            )
        }.onFailure { error ->
            logSink("FacebookGlass: Failed to attach capsule cleanly: ${error.message}")
            restoreOriginalNavBar()
        }
    }

    private fun updateAttachedState(
        contentRoot: ViewGroup,
        candidate: NavBarCandidate,
        density: Float,
    ) {
        val navBar = candidate.container
        attachedTabViews = candidate.tabViews.map { WeakReference(it) }

        val selectedNow = NavBarDetector.detectSelectedIndex(candidate.tabViews)
        val tabChanged = selectedNow != lastSelectedTab
        if (tabChanged) lastSelectedTab = selectedNow

        when (attachmentMode) {
            AttachmentMode.OVERLAY_VIEW -> {
                val capsule = glassView ?: return
                val parentView = capsule.parent as? View ?: return
                val marginH = (12f * density).toInt()
                val baseHeight = candidate.boundsInRoot.height().coerceAtLeast((52f * density).toInt())
                val scaledHeight = (baseHeight * config.capsuleScale).toInt().coerceIn(
                    (46f * density).toInt(),
                    (84f * density).toInt(),
                )
                val scaledWidth = ((candidate.boundsInRoot.width() - marginH * 2) *
                    config.capsuleScale.coerceAtMost(1.0f)).toInt().coerceAtLeast((200f * density).toInt())

                val parentLoc = IntArray(2)
                parentView.getLocationOnScreen(parentLoc)
                val navLoc = IntArray(2)
                navBar.getLocationOnScreen(navLoc)
                val leftInParent = (navLoc[0] - parentLoc[0]) + (navBar.width - scaledWidth) / 2
                val topInParent = (navLoc[1] - parentLoc[1]) + (navBar.height - scaledHeight) / 2

                val lp = capsule.layoutParams as? ViewGroup.MarginLayoutParams
                if (lp != null) {
                    lp.width = scaledWidth
                    lp.height = scaledHeight
                    lp.leftMargin = leftInParent.coerceAtLeast(0)
                    lp.topMargin = topInParent.coerceAtLeast(0)
                    capsule.layoutParams = lp
                }
                capsule.visibility = View.VISIBLE
                capsule.setTabCount(candidate.tabViews.size)
                capsule.updateConfig(config)
                if (tabChanged) capsule.selectTab(selectedNow, animate = true)
                capsule.refreshBackdrop()
            }
            AttachmentMode.BACKGROUND_DRAWABLE -> {
                val drawable = glassDrawable ?: return
                drawable.setTabCount(candidate.tabViews.size)
                drawable.updateConfig(config)
                if (tabChanged) drawable.selectTab(selectedNow, animate = true)
                drawable.refreshBackdrop()
            }
            AttachmentMode.NONE -> Unit
        }
    }

    /**
     * Wraps `activity.window.callback` purely to observe which tab rect receives
     * a finger press/release, then immediately delegates the exact [MotionEvent]
     * untouched to Facebook's original callback.
     */
    private fun installWindowTouchObserver(activity: Activity) {
        val window = activity.window ?: return
        val current = window.callback ?: return
        if (current is SafeTouchObserverCallback) return
        val proxy = SafeTouchObserverCallback(current) { event ->
            observeTabTouch(event)
        }
        originalWindowCallback = current
        installedCallbackProxy = proxy
        window.callback = proxy
    }

    private fun observeTabTouch(event: MotionEvent) {
        if (event.actionMasked != MotionEvent.ACTION_DOWN &&
            event.actionMasked != MotionEvent.ACTION_UP
        ) return
        val rawX = event.rawX.toInt()
        val rawY = event.rawY.toInt()
        attachedTabViews.forEachIndexed { index, ref ->
            val tab = ref.get() ?: return@forEachIndexed
            if (tab.visibility != View.VISIBLE) return@forEachIndexed
            if (tab.getGlobalVisibleRect(tempRect) && tempRect.contains(rawX, rawY)) {
                lastSelectedTab = index
                glassView?.selectTab(index, animate = true)
                glassDrawable?.selectTab(index, animate = true)
                if (isBarHiddenByScroll) showNavBarAnimated()
                return
            }
        }
    }

    private fun handleFeedScroll() {
        glassView?.refreshBackdrop()
        glassDrawable?.refreshBackdrop()
        if (!config.hideOnScroll || !config.enabled) {
            if (isBarHiddenByScroll) showNavBarAnimated()
            return
        }

        val source = backdropSourceRef?.get() ?: return
        val currentY = findDominantScrollOffset(source) ?: return
        if (lastScrollY < 0) {
            lastScrollY = currentY
            return
        }

        val dy = currentY - lastScrollY
        lastScrollY = currentY
        if (dy == 0) return

        scrollDeltaAccumulator += dy
        val density = source.resources.displayMetrics.density
        val threshold = (48f * density).toInt()
        if (scrollDeltaAccumulator > threshold && !isBarHiddenByScroll) {
            hideNavBarAnimated()
            scrollDeltaAccumulator = 0
        } else if (scrollDeltaAccumulator < -threshold / 2 && isBarHiddenByScroll) {
            showNavBarAnimated()
            scrollDeltaAccumulator = 0
        }
    }

    private fun hideNavBarAnimated() {
        isBarHiddenByScroll = true
        val nav = attachedNavBar?.get() ?: return
        val shift = nav.height.toFloat() + 36f * nav.resources.displayMetrics.density
        val duration = (260f / config.animationSpeed).toLong().coerceIn(130L, 480L)
        glassView?.animate()?.translationY(shift)?.alpha(0.15f)?.setDuration(duration)
            ?.setInterpolator(DecelerateInterpolator())?.start()
        nav.animate().translationY(shift).alpha(0.15f).setDuration(duration)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    private fun showNavBarAnimated() {
        isBarHiddenByScroll = false
        val nav = attachedNavBar?.get() ?: return
        val duration = (260f / config.animationSpeed).toLong().coerceIn(130L, 480L)
        glassView?.animate()?.translationY(0f)?.alpha(1f)?.setDuration(duration)
            ?.setInterpolator(DecelerateInterpolator())?.start()
        nav.animate().translationY(0f).alpha(1f).setDuration(duration)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    private fun restoreOriginalNavBar() {
        activityRef.get()?.window?.let { window ->
            val current = window.callback
            if (current === installedCallbackProxy && originalWindowCallback != null) {
                window.callback = originalWindowCallback
            }
        }
        installedCallbackProxy = null
        originalWindowCallback = null

        attachedNavBar?.get()?.let { nav ->
            runCatching {
                nav.background = originalNavBackground
                nav.elevation = originalNavElevation
                nav.clipChildren = originalNavClipChildren
                nav.clipToPadding = originalNavClipToPadding
                nav.translationY = 0f
                nav.alpha = 1f
            }
        }
        glassDrawable?.release()
        glassDrawable = null
        glassView?.let { gv ->
            runCatching { (gv.parent as? ViewGroup)?.removeView(gv) }
        }
        glassView = null
        attachedTabViews = emptyList()
        attachedNavBar = null
        backdropSourceRef = null
        originalNavBackground = null
        attachmentMode = AttachmentMode.NONE
        isBarHiddenByScroll = false
    }

    private fun findBackdropSource(contentRoot: ViewGroup, navBar: ViewGroup): ViewGroup {
        val navParent = navBar.parent as? ViewGroup ?: return contentRoot
        return if (navParent.childCount >= 2) navParent else contentRoot
    }

    private fun findDominantScrollOffset(root: ViewGroup): Int? {
        if (root.scrollY != 0) return root.scrollY
        val stack = ArrayDeque<View>()
        stack.add(root)
        var inspected = 0
        while (stack.isNotEmpty() && inspected < 40) {
            val view = stack.removeFirst()
            inspected++
            if (view.scrollY > 0) return view.scrollY
            val verticalOffset = runCatching {
                val method = view.javaClass.getMethod("computeVerticalScrollOffset")
                (method.invoke(view) as? Int) ?: 0
            }.getOrDefault(0)
            if (verticalOffset > 0) return verticalOffset
            if (view is ViewGroup && view.visibility == View.VISIBLE) {
                for (i in 0 until view.childCount) {
                    view.getChildAt(i)?.let { stack.add(it) }
                }
            }
        }
        return null
    }

    private fun isKeyboardVisible(root: View): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            root.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
        } else {
            val r = Rect()
            root.getWindowVisibleDisplayFrame(r)
            val screenHeight = root.rootView.height
            screenHeight > 0 && (screenHeight - r.bottom) > screenHeight * 0.18f
        }
    }

    /**
     * Pass-through [Window.Callback] observer that monitors touch events without ever
     * replacing Facebook's `OnTouchListener`, `OnClickListener`, or Litho handlers.
     */
    private class SafeTouchObserverCallback(
        private val delegate: Window.Callback,
        private val onObserveTouch: (MotionEvent) -> Unit,
    ) : Window.Callback {
        override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
            if (event != null) {
                runCatching { onObserveTouch(event) }
            }
            return delegate.dispatchTouchEvent(event)
        }

        override fun dispatchKeyEvent(event: KeyEvent?): Boolean = delegate.dispatchKeyEvent(event)
        override fun dispatchKeyShortcutEvent(event: KeyEvent?): Boolean = delegate.dispatchKeyShortcutEvent(event)
        override fun dispatchTrackballEvent(event: MotionEvent?): Boolean = delegate.dispatchTrackballEvent(event)
        override fun dispatchGenericMotionEvent(event: MotionEvent?): Boolean = delegate.dispatchGenericMotionEvent(event)
        override fun dispatchPopulateAccessibilityEvent(event: AccessibilityEvent?): Boolean = delegate.dispatchPopulateAccessibilityEvent(event)
        override fun onCreatePanelView(featureId: Int): View? = delegate.onCreatePanelView(featureId)
        override fun onCreatePanelMenu(featureId: Int, menu: Menu): Boolean = delegate.onCreatePanelMenu(featureId, menu)
        override fun onPreparePanel(featureId: Int, view: View?, menu: Menu): Boolean = delegate.onPreparePanel(featureId, view, menu)
        override fun onMenuOpened(featureId: Int, menu: Menu): Boolean = delegate.onMenuOpened(featureId, menu)
        override fun onMenuItemSelected(featureId: Int, item: MenuItem): Boolean = delegate.onMenuItemSelected(featureId, item)
        override fun onWindowAttributesChanged(attrs: WindowManager.LayoutParams?) = delegate.onWindowAttributesChanged(attrs)
        override fun onContentChanged() = delegate.onContentChanged()
        override fun onWindowFocusChanged(hasFocus: Boolean) = delegate.onWindowFocusChanged(hasFocus)
        override fun onAttachedToWindow() = delegate.onAttachedToWindow()
        override fun onDetachedFromWindow() = delegate.onDetachedFromWindow()
        override fun onPanelClosed(featureId: Int, menu: Menu) = delegate.onPanelClosed(featureId, menu)
        override fun onSearchRequested(): Boolean = delegate.onSearchRequested()
        override fun onSearchRequested(searchEvent: SearchEvent?): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) delegate.onSearchRequested(searchEvent) else false
        override fun onWindowStartingActionMode(callback: ActionMode.Callback?): ActionMode? = delegate.onWindowStartingActionMode(callback)
        override fun onWindowStartingActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) delegate.onWindowStartingActionMode(callback, type) else null
        override fun onActionModeStarted(mode: ActionMode?) = delegate.onActionModeStarted(mode)
        override fun onActionModeFinished(mode: ActionMode?) = delegate.onActionModeFinished(mode)
    }
}
