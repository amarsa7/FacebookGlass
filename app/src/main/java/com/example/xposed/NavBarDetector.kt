package com.example.xposed

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.ListView
import android.widget.ScrollView
import kotlin.math.abs
import kotlin.math.max

/**
 * Result of dynamic bottom navigation bar discovery without hardcoded resource IDs.
 */
data class NavBarCandidate(
    val container: ViewGroup,
    val tabViews: List<View>,
    val score: Int,
    val boundsInRoot: Rect,
)

/**
 * Heuristic view-tree detector that locates Facebook's bottom navigation bar
 * (`com.facebook.katana`) dynamically across app versions without relying on
 * obfuscated resource IDs or `X.*` internal class names.
 */
object NavBarDetector {

    private const val MIN_SCORE = 55
    private const val MIN_TABS = 3
    private const val MAX_TABS = 7

    private val EXCLUDED_CLASS_FRAGMENTS = listOf(
        "RecyclerView",
        "ViewPager",
        "WebView",
        "EditText",
        "TextInput",
        "Keyboard",
        "Composer",
        "VideoPlayer",
        "SurfaceView",
        "TextureView",
    )

    fun findBestCandidate(root: ViewGroup, density: Float): NavBarCandidate? {
        val rootWidth = root.width
        val rootHeight = root.height
        if (rootWidth <= 0 || rootHeight <= 0) return null

        val candidates = ArrayList<NavBarCandidate>()

        traverse(
            view = root,
            depth = 0,
            root = root,
            rootWidth = rootWidth,
            rootHeight = rootHeight,
            density = density,
            out = candidates,
        )

        return candidates.maxWithOrNull(
            compareBy<NavBarCandidate>({ it.score }, { it.tabViews.size }),
        )
    }

    private fun traverse(
        view: View,
        depth: Int,
        root: ViewGroup,
        rootWidth: Int,
        rootHeight: Int,
        density: Float,
        out: MutableList<NavBarCandidate>,
    ) {
        if (depth > 18) return
        if (view.visibility != View.VISIBLE || view.alpha < 0.15f) return
        if (view !is ViewGroup) return
        if (isExcludedContainer(view)) return

        val candidate = evaluateContainer(view, root, rootWidth, rootHeight, density)
        if (candidate != null && candidate.score >= MIN_SCORE) {
            out.add(candidate)
        }

        val childCount = view.childCount
        for (i in 0 until childCount) {
            val child = view.getChildAt(i) ?: continue
            traverse(child, depth + 1, root, rootWidth, rootHeight, density, out)
        }
    }

    internal fun evaluateContainer(
        group: ViewGroup,
        root: ViewGroup,
        rootWidth: Int,
        rootHeight: Int,
        density: Float,
    ): NavBarCandidate? {
        val w = group.width
        val h = group.height
        if (w <= 0 || h <= 0) return null

        val minHeightPx = (38f * density).toInt()
        val maxHeightPx = (104f * density).toInt()
        if (h < minHeightPx || h > maxHeightPx) return null

        val widthRatio = w.toFloat() / rootWidth.toFloat()
        if (widthRatio < 0.72f) return null

        val loc = IntArray(2)
        getRelativeLocation(group, root, loc)
        val top = loc[1]
        val bottom = top + h
        val left = loc[0]
        val bounds = Rect(left, top, left + w, bottom)

        // Must sit in the bottom band of the screen (allowing for gesture/nav bar insets).
        val topRatio = top.toFloat() / rootHeight.toFloat()
        val distFromBottom = rootHeight - bottom
        val maxBottomInsetPx = (96f * density).toInt()
        if (topRatio < 0.70f || distFromBottom > maxBottomInsetPx || distFromBottom < -8) {
            return null
        }

        val visibleChildren = buildList {
            for (i in 0 until group.childCount) {
                val c = group.getChildAt(i) ?: continue
                if (c.visibility == View.VISIBLE && c.width > 0 && c.height > 0) {
                    add(c)
                }
            }
        }

        if (visibleChildren.size !in MIN_TABS..MAX_TABS) return null

        val geometry = analyzeHorizontalRow(visibleChildren, group, group.width, density) ?: return null

        var score = 0
        // Width spans nearly full viewport
        score += when {
            widthRatio >= 0.92f -> 20
            widthRatio >= 0.82f -> 14
            else -> 8
        }

        // Standard bottom bar height (48dp–72dp ideal)
        val heightDp = h / density
        score += when {
            heightDp in 46f..78f -> 20
            heightDp in 40f..92f -> 12
            else -> 4
        }

        // Close to viewport bottom
        val bottomGapDp = distFromBottom / density
        score += when {
            bottomGapDp in 0f..48f -> 18
            bottomGapDp in 48f..72f -> 10
            else -> 4
        }

        // Uniform horizontal tabs (Facebook typically has 5 or 6 tabs)
        if (geometry.isUniform) score += 16
        if (visibleChildren.size in 4..6) score += 10 else score += 4

        // Semantic/interactive child signals
        val interactiveCount = visibleChildren.count { isLikelyTabItem(it) }
        if (interactiveCount >= visibleChildren.size - 1) score += 16
        else if (interactiveCount >= 2) score += 8

        val iconCount = visibleChildren.count { containsIcon(it) }
        if (iconCount >= visibleChildren.size - 1) score += 12
        else if (iconCount >= 2) score += 6

        val selectedCount = visibleChildren.count { it.isSelected }
        if (selectedCount == 1) score += 12

        val className = group.javaClass.name
        if (className.contains("TabBar", ignoreCase = true) ||
            className.contains("BottomNav", ignoreCase = true) ||
            className.contains("Navigation", ignoreCase = true)
        ) {
            score += 14
        } else if (className.contains("ComponentHost")) {
            // Meta Litho container — slightly conservative bonus only when geometry already matches
            score += 6
        }

        return NavBarCandidate(
            container = group,
            tabViews = visibleChildren.sortedBy { child ->
                val cl = IntArray(2)
                getRelativeLocation(child, group, cl)
                cl[0]
            },
            score = score,
            boundsInRoot = bounds,
        )
    }

    private fun getRelativeLocation(view: View, ancestor: ViewGroup, out: IntArray) {
        var x = 0
        var y = 0
        var current: View? = view
        while (current != null && current !== ancestor) {
            x += current.left - current.scrollX + current.translationX.toInt()
            y += current.top - current.scrollY + current.translationY.toInt()
            current = current.parent as? View
        }
        out[0] = x
        out[1] = y
    }

    private data class RowGeometry(val isUniform: Boolean)

    private fun analyzeHorizontalRow(
        children: List<View>,
        parent: ViewGroup,
        parentWidth: Int,
        density: Float,
    ): RowGeometry? {
        val widths = children.map { it.width.toFloat() }
        val minW = widths.minOrNull() ?: return null
        val maxW = widths.maxOrNull() ?: return null
        val totalW = widths.sum()
        if (totalW < parentWidth * 0.65f) return null

        val centersY = children.map { child ->
            val cl = IntArray(2)
            getRelativeLocation(child, parent, cl)
            cl[1] + child.height * 0.5f
        }
        val spreadY = (centersY.maxOrNull() ?: 0f) - (centersY.minOrNull() ?: 0f)
        if (spreadY > 20f * density) return null

        val widthSpreadRatio = maxW / max(minW, 1f)
        if (widthSpreadRatio > 2.2f) return null

        val centerXs = children.map { child ->
            val cl = IntArray(2)
            getRelativeLocation(child, parent, cl)
            cl[0] + child.width * 0.5f
        }.sorted()
        val overlaps = centerXs.zipWithNext().any { (a, b) -> abs(b - a) < (16f * density) }
        if (overlaps) return null

        return RowGeometry(isUniform = widthSpreadRatio <= 1.38f)
    }

    private fun isExcludedContainer(view: ViewGroup): Boolean {
        if (view is ScrollView || view is HorizontalScrollView || view is ListView || view is WebView) {
            return true
        }
        val name = view.javaClass.name
        return EXCLUDED_CLASS_FRAGMENTS.any { name.contains(it, ignoreCase = true) }
    }

    private fun isLikelyTabItem(view: View): Boolean {
        if (view is EditText) return false
        return view.isClickable ||
            view.isFocusable ||
            !view.contentDescription.isNullOrBlank() ||
            view.javaClass.simpleName.contains("Tab", ignoreCase = true) ||
            (view is ViewGroup && (0 until view.childCount).any { idx ->
                val child = view.getChildAt(idx)
                child != null && (child.isClickable || !child.contentDescription.isNullOrBlank())
            })
    }

    private fun containsIcon(view: View): Boolean {
        if (view is ImageView) return true
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val child = view.getChildAt(i) ?: continue
                if (containsIcon(child)) return true
            }
        }
        return false
    }

    fun detectSelectedIndex(tabViews: List<View>): Int {
        val explicit = tabViews.indexOfFirst { it.isSelected }
        if (explicit >= 0) return explicit
        val activated = tabViews.indexOfFirst { it.isActivated }
        if (activated >= 0) return activated
        val descSelected = tabViews.indexOfFirst { view ->
            val desc = view.contentDescription?.toString()?.lowercase().orEmpty()
            desc.contains("selected") || desc.contains("محدد") || desc.contains("active")
        }
        return if (descSelected >= 0) descSelected else 0
    }
}
