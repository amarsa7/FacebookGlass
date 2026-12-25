package com.example

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.test.core.app.ApplicationProvider
import com.example.config.GlassConfig
import com.example.config.GlassConfigStore
import com.example.xposed.NavBarDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavBarDetectorRobolectricTest {

    private fun layoutTree(root: ViewGroup, w: Int = 1080, h: Int = 2400) {
        val ws = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
        val hs = View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        root.measure(ws, hs)
        root.layout(0, 0, w, h)
    }

    @Test
    fun `detects realistic five-tab bottom bar without hardcoded resource ids`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = FrameLayout(context)

        val feedScroll = ScrollView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        root.addView(feedScroll)

        val bottomBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                168,
                android.view.Gravity.BOTTOM,
            )
        }
        repeat(5) { idx ->
            val tab = FrameLayout(context).apply {
                isClickable = true
                isSelected = idx == 2
                contentDescription = "Tab $idx"
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
            tab.addView(ImageView(context))
            bottomBar.addView(tab)
        }
        root.addView(bottomBar)

        layoutTree(root)

        val candidate = NavBarDetector.findBestCandidate(root, density = 3.0f)
        assertNotNull("Expected detector to find bottom navigation bar", candidate)
        assertEquals(bottomBar, candidate!!.container)
        assertEquals(5, candidate.tabViews.size)
        assertEquals(2, NavBarDetector.detectSelectedIndex(candidate.tabViews))
    }

    @Test
    fun `ignores top toolbar even with five clickable icon buttons`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = FrameLayout(context)

        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                168,
                android.view.Gravity.TOP,
            )
        }
        repeat(5) {
            val tab = FrameLayout(context).apply {
                isClickable = true
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            }
            tab.addView(ImageView(context))
            topBar.addView(tab)
        }
        root.addView(topBar)
        layoutTree(root)

        val candidate = NavBarDetector.findBestCandidate(root, density = 3.0f)
        assertNull("Top navigation bar must not be mistaken for bottom bar", candidate)
    }

    @Test
    fun `config store saves loads and resets preferences cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = GlassConfigStore(context)
        val custom = GlassConfig(
            enabled = true,
            blurRadius = 42f,
            opacity = 0.71f,
            refractionStrength = 0.88f,
            chromaticDispersion = 0.55f,
            rimHighlightStrength = 0.90f,
            tintColorHex = 0xFF1877F2L,
            animationSpeed = 1.45f,
            capsuleScale = 1.08f,
            showIndicator = false,
            hideOnScroll = false,
        )
        store.save(custom)
        assertEquals(custom, store.load())

        val reset = store.reset()
        assertEquals(GlassConfig(), reset)
        assertEquals(GlassConfig(), store.load())
    }
}
