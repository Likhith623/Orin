package com.orin.app.ui.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orin.app.ui.theme.OrinOnSurface
import com.orin.app.ui.theme.OrinOnSurfaceVariant
import com.orin.app.ui.theme.OrinPrimary
import com.orin.app.ui.theme.OrinPureBlack
import com.orin.app.ui.theme.OrinSurfaceContainer
import com.orin.app.ui.theme.OrinSurfaceContainerHigh

import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

/**
 * Home Dashboard Screen — displays chat history as a grid of cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    onNewChat: (String) -> Unit = {},
    onOpenSession: (String) -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val chatSessions by viewModel.sessions.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    Scaffold(
        containerColor = OrinPureBlack,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text       = "Conversations",
                            style      = MaterialTheme.typography.headlineLarge,
                            color      = OrinOnSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text     = if (chatSessions.isEmpty()) "0 people remembered" else "${chatSessions.size} people remembered",
                            style    = MaterialTheme.typography.labelMedium,
                            color    = OrinOnSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor         = OrinPureBlack,
                    scrolledContainerColor = OrinPureBlack,
                ),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector        = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint               = OrinOnSurfaceVariant,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick        = {
                    viewModel.startNewSession { newSessionId ->
                        onNewChat(newSessionId)
                    }
                },
                containerColor = OrinSurfaceContainerHigh,
                contentColor   = OrinPrimary,
                shape          = CircleShape,
                elevation      = FloatingActionButtonDefaults.elevation(0.dp, 0.dp),
            ) {
                Icon(
                    imageVector        = Icons.Outlined.Add,
                    contentDescription = "New Chat",
                    modifier           = Modifier.size(24.dp),
                )
            }
        },
    ) { innerPadding ->
        if (chatSessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                EmptyState()
            }
        } else {
            LazyVerticalGrid(
                columns               = GridCells.Fixed(2),
                contentPadding        = PaddingValues(
                    start  = 20.dp,
                    end    = 20.dp,
                    top    = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 96.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement   = Arrangement.spacedBy(12.dp),
                modifier              = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text     = "RECENT",
                        style    = MaterialTheme.typography.labelMedium,
                        color    = OrinOnSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }

                items(chatSessions.size) { index ->
                    val session = chatSessions[index]
                    val preview = session.preview?.ifBlank { "No messages yet" } ?: "No messages yet"
                    // Calculate time label
                    val timeLabel = android.text.format.DateUtils.getRelativeTimeSpanString(
                        session.updatedAt,
                        System.currentTimeMillis(),
                        android.text.format.DateUtils.MINUTE_IN_MILLIS
                    ).toString()

                    ConversationCard(
                        title     = session.title ?: "New Chat",
                        preview   = preview,
                        timeLabel = timeLabel,
                        onClick   = { onOpenSession(session.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState() {
    val infiniteTransition = rememberInfiniteTransition(label = "float")
    val offsetY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -10f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000), // 4 seconds up, 4s down
            repeatMode = RepeatMode.Reverse
        ),
        label = "offsetY"
    )
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Floating Orb
        Box(
            modifier = Modifier
                .width(160.dp)
                .aspectRatio(0.67f)
                .offset(y = offsetY.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = com.orin.app.R.drawable.ic_orin_logo),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(Modifier.height(48.dp))

        Text(
            text = "Nothing here yet.",
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 32.sp,
                letterSpacing = (-0.5).sp,
            ),
            color = OrinOnSurface,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(16.dp))

        Text(
            text = "Conversations you start will appear here.",
            style = MaterialTheme.typography.bodyMedium,
            color = OrinOnSurfaceVariant.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}

@Composable
private fun ConversationCard(
    title: String,
    preview: String,
    timeLabel: String,
    onClick: () -> Unit,
) {
    Card(
        onClick  = onClick,
        colors   = CardDefaults.cardColors(containerColor = OrinSurfaceContainer),
        shape    = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp),
    ) {
        Column(
            modifier            = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text       = title,
                    style      = MaterialTheme.typography.bodyLarge,
                    color      = OrinOnSurface,
                    fontWeight = FontWeight.Medium,
                    maxLines   = 1,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text       = preview,
                    style      = MaterialTheme.typography.bodySmall,
                    color      = OrinOnSurfaceVariant,
                    maxLines   = 3,
                    lineHeight = 16.sp,
                )
            }
            Text(
                text  = timeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = OrinOnSurfaceVariant.copy(alpha = 0.6f),
            )
        }
    }
}
