package com.example

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.test.core.app.ApplicationProvider
import com.example.config.GlassConfig
import com.example.glass.LiquidGlassCapsuleView
import com.example.glass.LiquidGlassDrawable
import com.example.xposed.FacebookGlassController
import com.example.xposed.FacebookGlassEntry
import com.example.xposed.NavBarDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp-xxhdpi")
class TechnicalAuditRobolectricTest {

    private fun layoutTree(root: ViewGroup, w: Int = 1080, h: Int = 2400) {
        val ws = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
        val hs = View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        root.measure(ws, hs)
        root.layout(0, 0, w, h)
    }

    @Test
    fun `xposed_init points to valid FacebookGlassEntry implementing IXposedHookLoadPackage`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val entryName = context.assets.open("xposed_init").bufferedReader().readText().trim()
        assertEquals(FacebookGlassEntry::class.java.name, entryName)
        assertEquals("Ammar Sahloul", FacebookGlassEntry.AUTHOR)
        val loaded = Class.forName(entryName)
        assertTrue(loaded.interfaces.any { it.name == "de.robv.android.xposed.IXposedHookLoadPackage" })
    }

    @Test
    fun `manifest declares required LSPosed metadata flags`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName,
            android.content.pm.PackageManager.GET_META_DATA,
        )
        val meta = appInfo.metaData
        assertNotNull(meta)
        assertTrue(meta.getBoolean("xposedmodule", false))
        assertTrue(meta.getBoolean("xposedsharedprefs", false))
        assertTrue(meta.getInt("xposedminversion", 0) >= 93)
        assertEquals(R.array.xposed_scope, meta.getInt("xposedscope"))
    }

    @Test
    fun `liquid glass capsule never consumes touch events`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val capsule = LiquidGlassCapsuleView(context) { null }
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 50f, 50f, 0)
        val up = MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_UP, 50f, 50f, 0)
        try {
            assertFalse(capsule.isClickable)
            assertFalse(capsule.isFocusable)
            assertFalse(capsule.onTouchEvent(down))
            assertFalse(capsule.onTouchEvent(up))
        } finally {
            down.recycle()
            up.recycle()
        }
    }

    @Test
    fun `controller attaches overlay behind FrameLayout navBar preserves click listener and restores`() {
        val controllerActivity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(controllerActivity)
        val feed = ScrollView(controllerActivity)
        root.addView(
            feed,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        val originalBg = ColorDrawable(Color.WHITE)
        val navBar = LinearLayout(controllerActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            background = originalBg
        }
        var clickedTab = -1
        var originalTouchCalled = false
        repeat(5) { idx ->
            val tab = FrameLayout(controllerActivity).apply {
                isClickable = true
                isSelected = idx == 0
                contentDescription = "Tab $idx"
                setOnClickListener { clickedTab = idx }
                setOnTouchListener { _, _ ->
                    originalTouchCalled = true
                    false
                }
            }
            tab.addView(ImageView(controllerActivity))
            navBar.addView(
                tab,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f),
            )
        }
        root.addView(
            navBar,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                168,
                Gravity.BOTTOM,
            ),
        )
        controllerActivity.setContentView(root)
        layoutTree(root)

        val glassController = FacebookGlassController(controllerActivity) { GlassConfig(enabled = true) }
        glassController.onResume()
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)

        // Glass view inserted strictly BEFORE navBar in FrameLayout z-order
        assertEquals(3, root.childCount)
        assertTrue(root.getChildAt(1) is LiquidGlassCapsuleView)
        assertSame(navBar, root.getChildAt(2))

        // Verify original click and touch listeners were NOT overwritten
        val tab3 = navBar.getChildAt(3)
        tab3.performClick()
        assertEquals(3, clickedTab)
        val ev = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 10f, 10f, 0)
        try {
            tab3.dispatchTouchEvent(ev)
        } finally {
            ev.recycle()
        }
        assertTrue("Original Facebook OnTouchListener must remain intact", originalTouchCalled)

        // Verify clean restoration on destroy
        glassController.onDestroy()
        assertEquals(2, root.childCount)
        assertSame(originalBg, navBar.background)
    }

    @Test
    fun `controller uses LiquidGlassDrawable on non-FrameLayout parent without reordering children`() {
        val controllerActivity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val verticalParent = LinearLayout(controllerActivity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val feed = ScrollView(controllerActivity)
        verticalParent.addView(feed, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 2232))

        val originalBg = ColorDrawable(Color.WHITE)
        val navBar = LinearLayout(controllerActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            background = originalBg
        }
        repeat(5) { idx ->
            val tab = FrameLayout(controllerActivity).apply {
                isClickable = true
                isSelected = idx == 1
                contentDescription = "Tab $idx"
            }
            tab.addView(ImageView(controllerActivity))
            navBar.addView(tab, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        verticalParent.addView(navBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 168))
        controllerActivity.setContentView(verticalParent)
        layoutTree(verticalParent)

        val candidate = NavBarDetector.findBestCandidate(verticalParent, density = 3.0f)
        assertNotNull(candidate)

        val glassController = FacebookGlassController(controllerActivity) { GlassConfig(enabled = true) }
        glassController.onResume()
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)

        // Must NOT add extra child to LinearLayout or reorder feed/navBar
        assertEquals(2, verticalParent.childCount)
        assertSame(feed, verticalParent.getChildAt(0))
        assertSame(navBar, verticalParent.getChildAt(1))
        assertTrue("Expected LiquidGlassDrawable attached as navBar background", navBar.background is LiquidGlassDrawable)

        // Clean restoration
        glassController.onDestroy()
        assertSame(originalBg, navBar.background)
    }

    @Test
    fun `toggling Liquid Glass off restores original Facebook bar and toggling on re-attaches`() {
        val controllerActivity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(controllerActivity)
        root.addView(
            ScrollView(controllerActivity),
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        val originalBg = ColorDrawable(Color.WHITE)
        val navBar = LinearLayout(controllerActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            background = originalBg
        }
        repeat(5) { idx ->
            val tab = FrameLayout(controllerActivity).apply {
                isClickable = true
                isSelected = idx == 0
                contentDescription = "Tab $idx"
            }
            tab.addView(ImageView(controllerActivity))
            navBar.addView(tab, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        root.addView(navBar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 168, Gravity.BOTTOM))
        controllerActivity.setContentView(root)
        layoutTree(root)

        var enabled = true
        val glassController = FacebookGlassController(controllerActivity) {
            GlassConfig(enabled = enabled)
        }

        // ON
        glassController.onResume()
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)
        assertEquals(3, root.childCount)
        assertTrue(root.getChildAt(1) is LiquidGlassCapsuleView)

        // OFF
        enabled = false
        glassController.onResume()
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)
        assertEquals(2, root.childCount)
        assertSame(originalBg, navBar.background)

        // ON again
        enabled = true
        glassController.onResume()
        shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS)
        assertEquals(3, root.childCount)
        assertTrue(root.getChildAt(1) is LiquidGlassCapsuleView)

        glassController.onDestroy()
    }
}
