package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SplashSlideHint(
    val badge: String,
    val title: String,
    val subtitle: String,
    val accentColor: Color
)

private val SplashHints = listOf(
    SplashSlideHint(
        badge = "PDF STUDIO",
        title = "Split, Merge & Extract Offline",
        subtitle = "Inspect metadata, compress, and convert documents privately",
        accentColor = Color(0xFFFF6B57)
    ),
    SplashSlideHint(
        badge = "PHOTO STUDIO",
        title = "Pro Multi-Layer Image Editor",
        subtitle = "Retouch with masks, blend modes, filters, and clean EXIF export",
        accentColor = Color(0xFF4EDBA9)
    ),
    SplashSlideHint(
        badge = "VIDEO STUDIO",
        title = "Smart Proxy & Quality Engine",
        subtitle = "Edit offline with 14-point quality checks and custom folder export",
        accentColor = Color(0xFFC06BFF)
    )
)

/**
 * Smooth ~1.85s professional launch overlay featuring the app logo, ambient glow,
 * and a sliding 3-studio capability guide before transitioning cleanly into the workspace.
 */
@Composable
fun StudioSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSlide by remember { mutableIntStateOf(0) }
    var contentVisible by remember { mutableStateOf(false) }
    val logoScale = remember { Animatable(0.72f) }
    val logoAlpha = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }

    val pulseTransition = rememberInfiniteTransition(label = "splash_glow_pulse")
    val glowScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_scale"
    )

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        contentVisible = true
        launch {
            logoAlpha.animateTo(1f, animationSpec = tween(320, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            progress.animateTo(1f, animationSpec = tween(1850, easing = LinearEasing))
        }

        // Slide smoothly through all 3 brief studio tips within ~1.85 seconds
        delay(600L)
        activeSlide = 1
        delay(600L)
        activeSlide = 2
        delay(650L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(320, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0B0F17),
                            Color(0xFF121826),
                            Color(0xFF0A0D14)
                        )
                    )
                )
                .testTag("studio_splash_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // App Logo with soft pulsing luminous halo
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .scale(glowScale)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        SplashHints[activeSlide].accentColor.copy(alpha = 0.28f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        color = Color(0xFF10141C),
                        shadowElevation = 14.dp,
                        modifier = Modifier
                            .size(106.dp)
                            .graphicsLayer {
                                scaleX = logoScale.value
                                scaleY = logoScale.value
                                alpha = logoAlpha.value
                            }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_smart_studio_logo),
                            contentDescription = stringResource(id = R.string.cd_app_brand_logo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // App Name + Tagline
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.alpha(if (contentVisible) logoAlpha.value else 0f)
                ) {
                    Text(
                        text = stringResource(id = R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "All-in-One Offline Creative Suite",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFA8B3C7)
                    )
                }

                // Sliding Studio Capability Hint Card
                AnimatedContent(
                    targetState = activeSlide,
                    transitionSpec = {
                        (slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { width -> width / 2 } +
                            fadeIn(tween(260))) togetherWith
                            (slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { width -> -width / 2 } +
                                fadeOut(tween(220)))
                    },
                    label = "splash_slide_hints"
                ) { slideIndex ->
                    val hint = SplashHints[slideIndex]
                    Surface(
                        color = Color(0xFF161D2C),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, hint.accentColor.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = hint.badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = hint.accentColor
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = hint.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = hint.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB8C2D4),
                                textAlign = TextAlign.Center,
                                maxLines = 2
                            )
                        }
                    }
                }

                // Active slide indicator dots + smooth loading progress bar
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(0.68f)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SplashHints.indices.forEach { idx ->
                            val isSelected = idx == activeSlide
                            Box(
                                modifier = Modifier
                                    .height(5.dp)
                                    .width(if (isSelected) 22.dp else 7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) SplashHints[activeSlide].accentColor else Color(0x44FFFFFF)
                                    )
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress.value },
                        color = SplashHints[activeSlide].accentColor,
                        trackColor = Color(0x28FFFFFF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }
    }
}
