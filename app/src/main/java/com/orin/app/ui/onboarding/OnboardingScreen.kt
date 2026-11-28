package com.orin.app.ui.onboarding

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.orin.app.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orin.app.ui.theme.OrinOnSurface
import com.orin.app.ui.theme.OrinOnSurfaceMuted
import com.orin.app.ui.theme.OrinOnSurfaceVariant
import com.orin.app.ui.theme.OrinOutlineVariant
import com.orin.app.ui.theme.OrinPrimary
import com.orin.app.ui.theme.OrinPureBlack
import com.orin.app.ui.theme.OrinSurfaceContainer
import com.orin.app.ui.theme.OrinSurfaceContainerHigh
import com.orin.app.ui.theme.OrinSurfaceContainerLow

/**
 * Top-level onboarding host — manages the 4-step flow:
 * Welcome → What Orin Does → Notification Access → Setting Up Orin
 */
@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel = hiltViewModel(),
    onOnboardingComplete: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.isComplete) {
        if (uiState.isComplete) onOnboardingComplete()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OrinPureBlack)
    ) {
        AnimatedContent(
            targetState = uiState.currentStep,
            transitionSpec = {
                (slideInHorizontally(tween(400)) { it } + fadeIn(tween(400))) togetherWith
                        (slideOutHorizontally(tween(400)) { -it } + fadeOut(tween(400)))
            },
            label = "onboarding_step"
        ) { step ->
            when (step) {
                OnboardingStep.WELCOME -> WelcomeStep(
                    onContinue = { viewModel.goToNextStep() }
                )
                OnboardingStep.USER_NAME -> UserNameStep(
                    name = uiState.userName,
                    onNameChange = { viewModel.updateUserName(it) },
                    onContinue = { viewModel.goToNextStep() }
                )
                OnboardingStep.WHAT_ORIN_DOES -> WhatOrinDoesStep(
                    onContinue = { viewModel.goToNextStep() }
                )
                OnboardingStep.NOTIFICATION_ACCESS -> NotificationAccessStep(
                    hasAccess = uiState.hasNotificationAccess,
                    onOpenSettings = { viewModel.openNotificationAccessSettings() },
                    onContinue = { viewModel.goToNextStep() },
                    onRefresh = { viewModel.refreshNotificationAccessState() }
                )
                OnboardingStep.SETTING_UP -> SettingUpStep(
                    onFinish = { viewModel.completeOnboarding() }
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Step 1: Welcome
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun WelcomeStep(onContinue: () -> Unit) {
    val infiniteTransition = rememberInfiniteTransition(label = "float")
    val offsetY by infiniteTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "offsetY"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.height(1.dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp)
            ) {
                // Ambient background glow behind the orb
                Box(
                    modifier = Modifier
                        .size(280.dp)
                        .blur(80.dp)
                        .background(OrinSurfaceContainerHigh.copy(alpha = 0.3f), CircleShape)
                )
                
                // Orin logo (250px) with radial fade mask (like Presence Showcase)
                Image(
                    painter = painterResource(R.drawable.ic_orin_logo),
                    contentDescription = "Orin",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(250.dp)
                        .offset(y = offsetY.dp)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithCache {
                            val brush = Brush.radialGradient(
                                0.0f to Color.Black,
                                0.5f to Color.Black,
                                0.7f to Color.Transparent,
                                1.0f to Color.Transparent,
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = size.minDimension / 2
                            )
                            onDrawWithContent {
                                drawContent()
                                drawRect(
                                    brush = brush,
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "An AI that actually knows your life — and keeps it to itself.",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 40.sp,
                    lineHeight = 44.sp,
                    letterSpacing = (-0.8).sp,
                ),
                color = OrinOnSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Orin runs entirely on your phone. Nothing you tell it ever leaves this device.",
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.3.sp,
                    lineHeight = 25.6.sp
                ),
                color = OrinOnSurfaceMuted,
                textAlign = TextAlign.Center,
                lineHeight = 26.sp,
            )
        }

        ObsidianButton(
            text = "Get started",
            onClick = onContinue,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Step 2: User Name
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun UserNameStep(
    name: String,
    onNameChange: (String) -> Unit,
    onContinue: () -> Unit,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "float")
    val offsetY by infiniteTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "offsetY"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Orin logo (small)
            Image(
                painter = painterResource(R.drawable.ic_orin_logo),
                contentDescription = "Orin",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(96.dp)
                    .offset(y = offsetY.dp)
            )

            Spacer(Modifier.height(48.dp))

            Text(
                text = "What should I call you?",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 32.sp,
                    letterSpacing = (-0.3).sp,
                ),
                color = OrinOnSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(32.dp))

            androidx.compose.material3.OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                placeholder = {
                    Text(
                        "Your name",
                        color = OrinOnSurfaceMuted
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = OrinOnSurface,
                    unfocusedTextColor = OrinOnSurface,
                    focusedContainerColor = OrinSurfaceContainerLow,
                    unfocusedContainerColor = OrinSurfaceContainerLow,
                    focusedBorderColor = OrinPrimary.copy(alpha = 0.5f),
                    unfocusedBorderColor = OrinOutlineVariant.copy(alpha = 0.5f),
                    cursorColor = OrinPrimary,
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        ObsidianButton(
            text = "Continue",
            onClick = onContinue,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Step 3: What Orin Does
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun WhatOrinDoesStep(onContinue: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Here's exactly what Orin does.",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 32.sp,
                    letterSpacing = (-0.5).sp,
                ),
                color = OrinOnSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(48.dp))

            FeatureRow(
                icon = Icons.AutoMirrored.Filled.Chat,
                text = "Orin reads message notifications from WhatsApp to learn who's who in your life."
            )
            FeatureDivider()
            FeatureRow(
                icon = Icons.Filled.Lock,
                text = "Everything it learns stays only on your phone — never uploaded, never shared."
            )
            FeatureDivider()
            FeatureRow(
                icon = Icons.Filled.PersonSearch,
                text = "You can see, edit, or delete anything Orin remembers, at any time."
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ObsidianButton(text = "Continue", onClick = onContinue)
            
            Text(
                text = "How this works",
                style = MaterialTheme.typography.labelLarge,
                color = OrinOnSurfaceMuted,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(OrinSurfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OrinPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = OrinOnSurfaceVariant,
            lineHeight = 22.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FeatureDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OrinOutlineVariant.copy(alpha = 0.4f))
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Step 4: Notification Access
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun NotificationAccessStep(
    hasAccess: Boolean,
    onOpenSettings: () -> Unit,
    onContinue: () -> Unit,
    onRefresh: () -> Unit,
) {
    // Refresh permission state when the user comes back from Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) onRefresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "float")
    val offsetY by infiniteTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "offsetY"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Orin logo (small)
            Image(
                painter = painterResource(R.drawable.ic_orin_logo),
                contentDescription = "Orin",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(96.dp)
                    .offset(y = offsetY.dp)
            )

            Spacer(Modifier.height(48.dp))

            Text(
                text = "Turn on notification access.",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 32.sp,
                    letterSpacing = (-0.3).sp,
                ),
                color = OrinOnSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = "This lets Orin learn from WhatsApp messages. You're in control of exactly who gets remembered — you can block any person at any time from Settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = OrinOnSurfaceMuted,
                textAlign = TextAlign.Center,
                lineHeight = 22.sp,
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (hasAccess) {
                // Already granted — show success state and continue button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50.dp))
                        .background(OrinSurfaceContainerLow)
                        .border(1.dp, OrinPrimary.copy(alpha = 0.3f), RoundedCornerShape(50.dp))
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "✓ Notification access granted",
                        style = MaterialTheme.typography.labelLarge,
                        color = OrinPrimary,
                    )
                }
                ObsidianButton(text = "Continue", onClick = onContinue)
            } else {
                ObsidianButton(
                    text = "Open Settings",
                    onClick = onOpenSettings,
                    trailingArrow = true,
                )
                OutlinedButton(
                    onClick = onContinue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = OrinOnSurfaceMuted,
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, OrinOutlineVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(50.dp),
                ) {
                    Text(
                        "Skip for now",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Step 5: Setting Up Orin
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun SettingUpStep(onFinish: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Setting things up.",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 40.sp,
                    letterSpacing = (-0.5).sp,
                    lineHeight = 44.sp,
                ),
                color = OrinOnSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(48.dp))

            // Progress Indicators
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(32.dp)
            ) {
                DownloadProgressItem(
                    title = "Language model",
                    size = "(1.5 GB)",
                    progress = 0.62f
                )
                
                DownloadProgressItem(
                    title = "Memory search",
                    size = "(150 MB)",
                    progress = 0.62f
                )
            }

            Spacer(Modifier.height(48.dp))

            // Status Logs
            Text(
                text = "> Optimizing for your device...",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = OrinPrimary.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )
            
            Spacer(Modifier.height(8.dp))

            Text(
                text = "This only happens once — Orin works fully offline after this.",
                style = MaterialTheme.typography.bodyMedium,
                color = OrinOnSurfaceMuted.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
            )
        }

        // Using a disabled look for the button as it simulates downloading
        Button(
            onClick = onFinish,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = OrinSurfaceContainerLow,
                contentColor = OrinOnSurfaceMuted,
            ),
            shape = RoundedCornerShape(50.dp),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                OrinOutlineVariant.copy(alpha = 0.5f),
            ),
        ) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Start chatting",
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun DownloadProgressItem(title: String, size: String, progress: Float) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = OrinOnSurface, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(4.dp))
            Text(size, color = OrinOnSurfaceMuted, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${(progress * 100).toInt()}%", 
                color = OrinPrimary, 
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape),
            color = OrinPrimary,
            trackColor = OrinSurfaceContainerHigh
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared UI components
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun ObsidianButton(
    text: String,
    onClick: () -> Unit,
    trailingArrow: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1E2020), // surface-container
                        Color(0xFF0D0F0F)  // surface-container-lowest
                    )
                ),
                shape = RoundedCornerShape(50.dp)
            )
            .border(
                1.dp,
                Color(0xFF4C4546), // outline-variant
                RoundedCornerShape(50.dp)
            ),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = OrinOnSurface,
        ),
        shape = RoundedCornerShape(50.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
            )
            if (trailingArrow) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
