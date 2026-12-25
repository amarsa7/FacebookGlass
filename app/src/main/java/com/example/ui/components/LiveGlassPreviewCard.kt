package com.example.ui.components

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OndemandVideo
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.config.GlassConfig
import com.example.glass.LiquidGlassCapsuleView
import com.example.glass.LiquidGlassShader
import com.example.ui.theme.MetaBlue
import kotlin.math.abs

private data class PreviewTab(
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
)

private val previewTabs = listOf(
    PreviewTab("الرئيسية", Icons.Filled.Home, Icons.Outlined.Home),
    PreviewTab("فيديو", Icons.Filled.OndemandVideo, Icons.Outlined.OndemandVideo),
    PreviewTab("المتجر", Icons.Filled.Storefront, Icons.Outlined.Storefront),
    PreviewTab("الإشعارات", Icons.Filled.Notifications, Icons.Outlined.Notifications),
    PreviewTab("القائمة", Icons.Filled.Menu, Icons.Outlined.Menu),
)

/**
 * Interactive miniature Facebook feed powered by the real [LiquidGlassCapsuleView]
 * (GPU RenderNode + Gaussian blur + AGSL RuntimeShader refraction on Android 13–14+,
 * frosted gradient fallback on older versions).
 *
 * Scrolling the preview feed exercises real-time backdrop blur & auto-hide,
 * and tapping tabs animates the physics-based spring pill indicator.
 */
@Composable
fun LiveGlassPreviewCard(
    config: GlassConfig,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    var lastScroll by remember { mutableIntStateOf(0) }
    var barHidden by remember { mutableStateOf(false) }
    val scrollOffset = remember { derivedStateOf { scrollState.value } }

    LaunchedEffect(scrollOffset.value, config.hideOnScroll, config.enabled) {
        if (!config.hideOnScroll || !config.enabled) {
            barHidden = false
            lastScroll = scrollOffset.value
            return@LaunchedEffect
        }
        val delta = scrollOffset.value - lastScroll
        if (abs(delta) > 22) {
            barHidden = delta > 0 && scrollOffset.value > 60
            lastScroll = scrollOffset.value
        }
    }

    val engineBadge = when {
        LiquidGlassShader.supportsFullAgsl() -> "AGSL + Blur"
        LiquidGlassShader.supportsHardwareBlur() -> "Blur (API 31+)"
        else -> "Fallback Frosted"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.section_preview),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = engineBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.preview_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))

            // Viewport hosting real scrollable native Android feed + real LiquidGlassCapsuleView
            // so the GPU RenderNode captures the live pixels directly behind the capsule!
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(276.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0E1420)),
            ) {
                NativeLiquidGlassPreviewHost(
                    config = config,
                    selectedTab = selectedTab,
                    barHidden = barHidden,
                    onSelectTab = onSelectTab,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun NativeLiquidGlassPreviewHost(
    config: GlassConfig,
    selectedTab: Int,
    barHidden: Boolean,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    var glassViewRef by remember { mutableStateOf<LiquidGlassCapsuleView?>(null) }
    var barContainerRef by remember { mutableStateOf<FrameLayout?>(null) }
    var hiddenByNativeScroll by remember { mutableStateOf(false) }

    val effectiveHidden = (barHidden || hiddenByNativeScroll) && config.hideOnScroll && config.enabled
    val capsuleHeightDp = (58f * config.capsuleScale).coerceIn(48f, 68f).dp
    val barTranslateY by animateDpAsState(
        targetValue = if (effectiveHidden) 86.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "preview_bar_shift",
    )
    val barAlpha by animateFloatAsState(
        targetValue = if (effectiveHidden) 0.12f else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "preview_bar_alpha",
    )

    val isTintDark = Color((config.tintColorHex and 0xFFFFFFFFL).toInt()).luminance() < 0.48f
    val activeIconColor = if (config.enabled) MetaBlue else Color(0xFF1877F2)
    val inactiveIconColor = when {
        !config.enabled -> Color(0xFF65676B)
        isTintDark -> Color(0xFFE2E8F0)
        else -> Color(0xFF1E293B)
    }

    // Use real AndroidView hierarchy so LiquidGlassCapsuleView's RenderNode captures live feed pixels!
    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                val root = FrameLayout(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }

                // 1) Scrollable mock Facebook feed (real Android views captured by RenderNode)
                val scrollView = ScrollView(ctx).apply {
                    isVerticalScrollBarEnabled = false
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.parseColor("#EEF2F7"))
                }
                val feedColumn = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    val pad = (10 * density).toInt()
                    setPadding(pad, pad, pad, (96 * density).toInt())
                }
                feedColumn.addView(buildPreviewTopHeader(ctx, density))
                feedColumn.addView(
                    buildPreviewPostCard(
                        ctx = ctx,
                        density = density,
                        author = "سفر وتصوير",
                        meta = "قبل ساعتين · عام",
                        caption = "إطلالة ساحلية رائعة لاختبار ضبابية الزجاج وانكسار الألوان مباشرة!",
                        imageRes = R.drawable.preview_feed_coastal_1798169165677,
                        avatarColor = android.graphics.Color.parseColor("#0EA5E9"),
                    ),
                )
                feedColumn.addView(
                    buildPreviewPostCard(
                        ctx = ctx,
                        density = density,
                        author = "العمارة الحديثة",
                        meta = "قبل 5 ساعات · عام",
                        caption = "أضواء المدينة ليلاً تبرز تشتت الألوان وحواف الكبسولة الزجاجية.",
                        imageRes = R.drawable.preview_feed_neon_1798169149290,
                        avatarColor = android.graphics.Color.parseColor("#6366F1"),
                    ),
                )
                feedColumn.addView(
                    buildPreviewPostCard(
                        ctx = ctx,
                        density = density,
                        author = "مجتمع Android",
                        meta = "أمس · عام",
                        caption = "مرّر للأعلى أو للأسفل لاختبار الإخفاء التلقائي والعودة السلسة.",
                        imageRes = R.drawable.preview_feed_coastal_1798169165677,
                        avatarColor = android.graphics.Color.parseColor("#1877F2"),
                    ),
                )
                scrollView.addView(feedColumn)
                root.addView(scrollView)

                // 2) Real LiquidGlassCapsuleView floating over the feed
                val capsule = LiquidGlassCapsuleView(
                    context = ctx,
                    backdropSourceProvider = { scrollView },
                ).apply {
                    setTabCount(previewTabs.size)
                    selectTab(selectedTab, animate = false)
                    updateConfig(config)
                }
                val capsuleContainer = FrameLayout(ctx).apply {
                    clipChildren = false
                    clipToPadding = false
                }
                capsuleContainer.addView(
                    capsule,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    ),
                )
                val barLp = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    (58f * config.capsuleScale * density).toInt(),
                    Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
                ).apply {
                    leftMargin = (14 * density).toInt()
                    rightMargin = (14 * density).toInt()
                    bottomMargin = (12 * density).toInt()
                }
                root.addView(capsuleContainer, barLp)

                // Real-time backdrop redraw & scroll-aware auto-hide
                var prevY = 0
                scrollView.viewTreeObserver.addOnScrollChangedListener {
                    capsule.refreshBackdrop()
                    val curY = scrollView.scrollY
                    val dy = curY - prevY
                    if (abs(dy) > (18 * density).toInt()) {
                        hiddenByNativeScroll = dy > 0 && curY > (36 * density).toInt()
                        prevY = curY
                    }
                }

                glassViewRef = capsule
                barContainerRef = capsuleContainer
                root
            },
            update = {
                val capsule = glassViewRef ?: return@AndroidView
                capsule.updateConfig(config)
                capsule.selectTab(selectedTab, animate = true)
                capsule.refreshBackdrop()

                val container = barContainerRef ?: return@AndroidView
                val lp = container.layoutParams as? FrameLayout.LayoutParams
                if (lp != null) {
                    val hPx = (58f * config.capsuleScale.coerceIn(0.84f, 1.16f) * density).toInt()
                    val mH = if (config.enabled) (14 * density).toInt() else 0
                    val mB = if (config.enabled) (12 * density).toInt() else 0
                    if (lp.height != hPx || lp.leftMargin != mH || lp.bottomMargin != mB) {
                        lp.height = hPx
                        lp.leftMargin = mH
                        lp.rightMargin = mH
                        lp.bottomMargin = mB
                        container.layoutParams = lp
                    }
                }
                container.translationY = barTranslateY.value * density
                container.alpha = barAlpha
            },
            modifier = Modifier.fillMaxSize(),
        )

        // 3) Interactive Facebook-style tab icons layered over the live capsule
        val horizontalMargin = if (config.enabled) 14.dp else 0.dp
        val bottomMargin = if (config.enabled) 12.dp else 0.dp
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = horizontalMargin)
                .padding(bottom = bottomMargin)
                .offset(y = barTranslateY)
                .alpha(barAlpha)
                .height(capsuleHeightDp)
                .clip(if (config.enabled) RoundedCornerShape(50) else RoundedCornerShape(0.dp))
                .background(if (config.enabled) Color.Transparent else Color.White.copy(alpha = 0.96f)),
        ) {
            // Keep preview tab order LTR so indices match LiquidGlassCapsuleView slot geometry
            androidx.compose.runtime.CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Ltr,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    previewTabs.forEachIndexed { index, tab ->
                        val isSelected = index == selectedTab
                        val interactionSource = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .semantics { contentDescription = tab.label }
                                .testTag("preview_tab_$index")
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(bounded = false, radius = 24.dp),
                                ) {
                                    hiddenByNativeScroll = false
                                    onSelectTab(index)
                                    glassViewRef?.selectTab(index, animate = true)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isSelected) tab.activeIcon else tab.inactiveIcon,
                                contentDescription = tab.label,
                                tint = if (isSelected) activeIconColor else inactiveIconColor,
                                modifier = Modifier.size(if (isSelected) 25.dp else 23.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildPreviewTopHeader(ctx: android.content.Context, density: Float): LinearLayout {
    return LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padH = (6 * density).toInt()
        val padV = (4 * density).toInt()
        setPadding(padH, padV, padH, (10 * density).toInt())

        addView(
            TextView(ctx).apply {
                text = "facebook"
                textSize = 19f
                setTextColor(android.graphics.Color.parseColor("#1877F2"))
                setTypeface(null, android.graphics.Typeface.BOLD)
            },
        )
    }
}

private fun buildPreviewPostCard(
    ctx: android.content.Context,
    density: Float,
    author: String,
    meta: String,
    caption: String,
    imageRes: Int,
    avatarColor: Int,
): LinearLayout {
    return LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(android.graphics.Color.WHITE)
            cornerRadius = 16f * density
        }
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = (10 * density).toInt()
        }
        layoutParams = lp
        clipToOutline = true

        // Author header
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val p = (10 * density).toInt()
            setPadding(p, p, p, (6 * density).toInt())

            addView(
                View(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(avatarColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        (30 * density).toInt(),
                        (30 * density).toInt(),
                    )
                },
            )
            addView(
                LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
                    addView(
                        TextView(ctx).apply {
                            text = author
                            textSize = 13f
                            setTextColor(android.graphics.Color.parseColor("#0F172A"))
                            setTypeface(null, android.graphics.Typeface.BOLD)
                        },
                    )
                    addView(
                        TextView(ctx).apply {
                            text = meta
                            textSize = 10.5f
                            setTextColor(android.graphics.Color.parseColor("#64748B"))
                        },
                    )
                },
            )
        }
        addView(header)

        // Caption
        addView(
            TextView(ctx).apply {
                text = caption
                textSize = 12f
                setTextColor(android.graphics.Color.parseColor("#1E293B"))
                setPadding(
                    (10 * density).toInt(),
                    0,
                    (10 * density).toInt(),
                    (8 * density).toInt(),
                )
            },
        )

        // High-contrast photo showing off real AGSL blur + refraction underneath capsule
        addView(
            ImageView(ctx).apply {
                setImageResource(imageRes)
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (138 * density).toInt(),
                )
            },
        )

        // Simple reaction bar
        addView(
            LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val p = (10 * density).toInt()
                setPadding(p, (8 * density).toInt(), p, (8 * density).toInt())
                addView(
                    TextView(ctx).apply {
                        text = "إعجاب   ·   تعليق   ·   مشاركة"
                        textSize = 11f
                        setTextColor(android.graphics.Color.parseColor("#475569"))
                    },
                )
            },
        )
    }
}
