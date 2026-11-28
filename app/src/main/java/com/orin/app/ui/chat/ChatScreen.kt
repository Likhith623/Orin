package com.orin.app.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.orin.app.R
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orin.app.ui.theme.OrinOnSurface
import com.orin.app.ui.theme.OrinOnSurfaceVariant
import com.orin.app.ui.theme.OrinPrimary
import com.orin.app.ui.theme.OrinPureBlack
import com.orin.app.ui.theme.OrinSurfaceContainer
import com.orin.app.ui.theme.OrinSurfaceContainerHigh
import com.orin.app.ui.theme.OrinSurfaceContainerLow

/**
 * Chat Screen — the core Orin conversation UI.
 * Connects to [ChatViewModel] to stream tokens from the on-device LiteRT-LM engine.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel = hiltViewModel(),
) {
    val listState   = rememberLazyListState()
    var inputText   by remember { mutableStateOf(TextFieldValue("")) }

    val messages    by viewModel.messages.collectAsStateWithLifecycle()
    val uiState     by viewModel.uiState.collectAsStateWithLifecycle()

    // Auto-scroll to bottom when new messages or streaming tokens arrive
    LaunchedEffect(messages.size, uiState.streamingText) {
        if (messages.isNotEmpty() || uiState.streamingText.isNotEmpty()) {
            listState.animateScrollToItem(
                index = messages.size + (if (uiState.isGenerating) 1 else 0)
            )
        }
    }

    Scaffold(
        containerColor = OrinPureBlack,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text  = "ORIN",
                                style = MaterialTheme.typography.headlineLarge,
                                color = OrinPrimary,
                                letterSpacing = (-0.02).sp,
                            )
                            Text(
                                text  = if (uiState.engineLoading) "Loading model…"
                                        else if (uiState.modelMissing) "Model not found"
                                        else "Working offline",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.modelMissing) MaterialTheme.colorScheme.error
                                        else OrinOnSurfaceVariant.copy(alpha = 0.6f),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
                )
                // Engine loading progress bar
                if (uiState.engineLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color    = OrinPrimary,
                        trackColor = OrinSurfaceContainerLow,
                    )
                }
                // Error banner
                AnimatedVisibility(
                    visible = uiState.error != null,
                    enter   = fadeIn(),
                    exit    = fadeOut(),
                ) {
                    uiState.error?.let { errMsg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector        = Icons.Outlined.Warning,
                                contentDescription = null,
                                tint               = MaterialTheme.colorScheme.onErrorContainer,
                                modifier           = Modifier.size(16.dp),
                            )
                            Text(
                                text  = errMsg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {

            // ── Message list ──────────────────────────────────────────────
            LazyColumn(
                state           = listState,
                contentPadding  = androidx.compose.foundation.layout.PaddingValues(
                    start  = 20.dp,
                    end    = 20.dp,
                    top    = innerPadding.calculateTopPadding() + 16.dp,
                    bottom = 160.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Persisted messages
                items(messages.size) { index ->
                    val msg = messages[index]
                    if (msg.role == "user") {
                        UserMessageBubble(text = msg.content)
                    } else {
                        AssistantMessageBubble(
                            text           = msg.content,
                            showMemoryChip = false,
                            showSavedChip  = false,
                        )
                    }
                }

                // Live streaming bubble (typewriter effect)
                if (uiState.isGenerating) {
                    item {
                        AssistantMessageBubble(
                            text           = uiState.streamingText,
                            showMemoryChip = uiState.showMemoryChip,
                            showSavedChip  = uiState.showSavedChip,
                            isStreaming    = true,
                        )
                    }
                }
            }

            // ── Bottom gradient + input bar ───────────────────────────────
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                // Fade gradient
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, OrinPureBlack))
                        )
                )

                // Input row
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(OrinPureBlack)
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(OrinSurfaceContainerLow)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicTextField(
                            value         = inputText,
                            onValueChange = { inputText = it },
                            modifier      = Modifier.weight(1f),
                            enabled       = !uiState.isGenerating && !uiState.modelMissing,
                            textStyle     = MaterialTheme.typography.bodyLarge.copy(
                                color = OrinOnSurface,
                            ),
                            cursorBrush   = SolidColor(OrinPrimary),
                            decorationBox = { inner ->
                                if (inputText.text.isEmpty()) {
                                    Text(
                                        text  = if (uiState.engineLoading) "Loading…"
                                                else if (uiState.modelMissing) "Push model via adb first"
                                                else "Ask Orin anything…",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = OrinOnSurfaceVariant.copy(alpha = 0.5f),
                                    )
                                }
                                inner()
                            }
                        )
                        Spacer(Modifier.width(12.dp))
                        IconButton(
                            onClick  = {
                                val text = inputText.text
                                if (text.isNotBlank() && !uiState.isGenerating) {
                                    viewModel.sendMessage(text)
                                    inputText = TextFieldValue("")
                                }
                            },
                            enabled  = !uiState.isGenerating && !uiState.modelMissing
                                       && !uiState.engineLoading,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (!uiState.isGenerating) OrinPrimary
                                    else OrinSurfaceContainerHigh
                                ),
                        ) {
                            Icon(
                                imageVector        = Icons.Outlined.ArrowUpward,
                                contentDescription = "Send",
                                tint               = OrinPureBlack,
                                modifier           = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // ── Intent Confirmation Dialog ─────────────────────────────────────────
    uiState.pendingAction?.let { action ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingAction() },
            title = {
                Text(
                    text = action.title,
                    color = OrinOnSurface
                )
            },
            text = {
                Text(
                    text = action.description,
                    color = OrinOnSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmPendingAction(action) }) {
                    Text("Approve", color = OrinPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPendingAction() }) {
                    Text("Reject", color = OrinOnSurfaceVariant)
                }
            },
            containerColor = OrinSurfaceContainerHigh,
            textContentColor = OrinOnSurfaceVariant,
            titleContentColor = OrinOnSurface
        )
    }
}

// ── Message bubble composables ─────────────────────────────────────────────

@Composable
private fun UserMessageBubble(text: String) {
    Row(
        modifier              = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart    = 16.dp,
                        topEnd      = 4.dp,
                        bottomStart = 16.dp,
                        bottomEnd   = 16.dp,
                    )
                )
                .background(OrinSurfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text  = text,
                style = MaterialTheme.typography.bodyLarge,
                color = OrinOnSurface,
            )
        }
    }
}

@Composable
private fun AssistantMessageBubble(
    text: String,
    showMemoryChip: Boolean = false,
    showSavedChip: Boolean = false,
    isStreaming: Boolean = false,
) {
    // Blinking cursor alpha for streaming state
    val infiniteTransition = rememberInfiniteTransition(label = "cursor")
    val cursorAlpha by infiniteTransition.animateFloat(
        initialValue   = 1f,
        targetValue    = 0f,
        animationSpec  = infiniteRepeatable(
            animation  = tween(durationMillis = 500),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "cursorAlpha",
    )

    // Floating animation for the orb
    val floatTransition = rememberInfiniteTransition(label = "orb_float")
    val floatOffset by floatTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_float_anim"
    )

    Column(
        modifier            = Modifier.fillMaxWidth(0.9f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment     = Alignment.Top,
        ) {
            // Orin logo avatar
            Image(
                painter = painterResource(R.drawable.ic_orin_logo),
                contentDescription = "Orin",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(28.dp)
                    .graphicsLayer {
                        translationY = floatOffset
                    }
            )

            Box(
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            topStart    = 4.dp,
                            topEnd      = 16.dp,
                            bottomStart = 16.dp,
                            bottomEnd   = 16.dp,
                        )
                    )
                    .background(OrinSurfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (text.isEmpty() && isStreaming) {
                    // Thinking dots placeholder when no tokens yet
                    ThinkingDots()
                } else {
                    Row {
                        Text(
                            text  = text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = OrinOnSurface.copy(alpha = 0.85f),
                        )
                        // Blinking cursor during streaming
                        if (isStreaming) {
                            Text(
                                text     = "▌",
                                style    = MaterialTheme.typography.bodyLarge,
                                color    = OrinPrimary,
                                modifier = Modifier.alpha(cursorAlpha),
                            )
                        }
                    }
                }
            }
        }

        // Tool disclosure chips (SRS §7.3 — unconditional disclosure)
        if (showMemoryChip || showSavedChip) {
            Row(
                modifier              = Modifier.padding(start = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showMemoryChip) ToolChip(label = "🧠 Based on inferred context")
                if (showSavedChip)  ToolChip(label = "💾 Saved to memory")
            }
        }
    }
}

@Composable
private fun ThinkingDots() {
    val infiniteTransition = rememberInfiniteTransition(label = "dots")
    val offset by infiniteTransition.animateFloat(
        initialValue  = 0f,
        targetValue   = 1f,
        animationSpec = infiniteRepeatable(
            animation  = tween(1200),
            repeatMode = RepeatMode.Restart,
        ),
        label = "dotsOffset",
    )
    val dots = when {
        offset < 0.33f -> "●○○"
        offset < 0.66f -> "○●○"
        else            -> "○○●"
    }
    Text(
        text  = dots,
        style = MaterialTheme.typography.bodyLarge,
        color = OrinOnSurfaceVariant.copy(alpha = 0.6f),
    )
}

@Composable
private fun ToolChip(label: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(OrinSurfaceContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text  = label,
            style = MaterialTheme.typography.labelSmall,
            color = OrinOnSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}
