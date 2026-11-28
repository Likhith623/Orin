package com.orin.app.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orin.app.R
import com.orin.app.ui.theme.OrinOnSurface
import com.orin.app.ui.theme.OrinPureBlack
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onSplashComplete: () -> Unit
) {
    val rotationAnim = remember { Animatable(0f) }
    val alphaAnim = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        // Wait 0.2s before starting the animation
        delay(0)
        
        // Spin 360 degrees smoothly
        rotationAnim.animateTo(
            targetValue = 360f,
            animationSpec = tween(durationMillis = 2000, easing = FastOutSlowInEasing)
        )
        
        // Add a slight delay
        delay(0)

        // Fade out the entire splash screen
        alphaAnim.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 600, easing = LinearEasing)
        )
        
        onSplashComplete()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OrinPureBlack)
            .graphicsLayer { alpha = alphaAnim.value },
        contentAlignment = Alignment.Center
    ) {
        // Radial Vignette Background Effect (like Presence Showcase)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        radius = 800f
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.ic_orin_logo),
                contentDescription = "Orin Splash Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(280.dp)
                    .graphicsLayer {
                        rotationZ = rotationAnim.value
                    }
            )
        }
    }
}
