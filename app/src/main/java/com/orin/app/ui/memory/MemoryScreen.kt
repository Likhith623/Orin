package com.orin.app.ui.memory

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.orin.app.ui.theme.OrinOnSurface
import com.orin.app.ui.theme.OrinOnSurfaceVariant
import com.orin.app.ui.theme.OrinOutlineVariant
import com.orin.app.ui.theme.OrinPrimary
import com.orin.app.ui.theme.OrinPureBlack
import com.orin.app.ui.theme.OrinSurfaceContainerLow

import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.material3.IconButton

/**
 * Memory Screen — shows the person-centric memory graph.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(
    onPersonClick: (Long) -> Unit = {},
    viewModel: MemoryViewModel = hiltViewModel()
) {
    val people by viewModel.activePeople.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = OrinPureBlack,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text  = "Memory",
                            style = MaterialTheme.typography.headlineLarge,
                            color = OrinOnSurface,
                        )
                        Text(
                            text  = "What Orin knows",
                            style = MaterialTheme.typography.labelMedium,
                            color = OrinOnSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.forceSync() }) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = "Force Sync",
                            tint = OrinOnSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = OrinPureBlack,
                ),
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start  = 20.dp,
                end    = 20.dp,
                top    = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            // Graph Visualization Section
            if (people.isNotEmpty()) {
                item {
                    Text(
                        text     = "RELATIONSHIP GRAPH",
                        style    = MaterialTheme.typography.labelMedium,
                        color    = OrinOnSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }

                item {
                    MemoryGraphCanvas(
                        people = people,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .padding(bottom = 24.dp)
                    )
                }
            }

            // Section header
            item {
                Text(
                    text     = "PEOPLE",
                    style    = MaterialTheme.typography.labelMedium,
                    color    = OrinOnSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }

            items(people.size) { index ->
                val person = people[index]
                PersonRow(
                    name      = person.displayName,
                    relation  = if (person.isSelf) "You" else "Person",
                    isBlocked = person.isBlocked,
                    onBlockClick = { viewModel.blockPerson(person.id) },
                    onClick      = { onPersonClick(person.id) },
                )
                if (index < people.size - 1) {
                    HorizontalDivider(
                        color     = OrinOutlineVariant.copy(alpha = 0.3f),
                        thickness = 0.5.dp,
                        modifier  = Modifier.padding(start = 60.dp),
                    )
                }
            }
            
            if (people.isEmpty()) {
                item {
                    Text(
                        text = "No people in memory yet.",
                        color = OrinOnSurfaceVariant,
                        modifier = Modifier.padding(top = 20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonRow(
    name: String,
    relation: String,
    isBlocked: Boolean,
    onBlockClick: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment     = Alignment.CenterVertically,
        ) {
            // Avatar placeholder
            Box(
                modifier          = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(OrinSurfaceContainerLow),
                contentAlignment  = Alignment.Center,
            ) {
                Text(
                    text  = name.firstOrNull()?.toString() ?: "?",
                    style = MaterialTheme.typography.labelLarge,
                    color = OrinPrimary,
                )
            }

            Column {
                Text(
                    text  = name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isBlocked) OrinOnSurfaceVariant else OrinOnSurface,
                )
                Text(
                    text  = relation,
                    style = MaterialTheme.typography.labelMedium,
                    color = OrinOnSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }

        IconButton(onClick = onBlockClick) {
            Icon(
                imageVector        = Icons.Outlined.Block,
                contentDescription = if (isBlocked) "Unblock" else "Block",
                tint               = if (isBlocked) OrinPrimary else OrinOnSurfaceVariant.copy(alpha = 0.4f),
                modifier           = Modifier.size(18.dp),
            )
        }
    }
}
