package com.orin.app.ui.memory

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orin.app.ui.theme.OrinOnSurface
import com.orin.app.ui.theme.OrinOnSurfaceVariant
import com.orin.app.ui.theme.OrinOutlineVariant
import com.orin.app.ui.theme.OrinPrimary
import com.orin.app.ui.theme.OrinPureBlack
import com.orin.app.ui.theme.OrinSurfaceContainer
import com.orin.app.ui.theme.OrinSurfaceContainerHigh
import com.orin.app.ui.theme.OrinSurfaceContainerLow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PersonDetailScreen(
    onBack: () -> Unit,
    viewModel: PersonDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val attributes by viewModel.attributes.collectAsStateWithLifecycle()
    val aliases by viewModel.aliases.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Show snackbar on messages
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        containerColor = OrinPureBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = uiState.person?.displayName ?: "…",
                            style = MaterialTheme.typography.headlineLarge,
                            color = OrinOnSurface,
                        )
                        Text(
                            text = if (uiState.person?.isSelf == true) "You" else "Person",
                            style = MaterialTheme.typography.labelMedium,
                            color = OrinOnSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = OrinOnSurface,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.showRenameDialog() }) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Rename",
                            tint = OrinPrimary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = OrinPureBlack),
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.fillMaxSize(),
        ) {

            // ── Avatar + name hero ────────────────────────────────────────
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(OrinPrimary.copy(alpha = if (uiState.person?.isSelf == true) 0.9f else 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = uiState.person?.displayName?.firstOrNull()?.uppercase() ?: "?",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.person?.isSelf == true) OrinPureBlack else OrinPrimary,
                        )
                    }
                    Column {
                        Text(
                            text = uiState.person?.displayName ?: "Loading…",
                            style = MaterialTheme.typography.titleLarge,
                            color = OrinOnSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                        uiState.person?.relation?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = OrinOnSurfaceVariant,
                            )
                        }
                        Text(
                            text = "${attributes.size} facts stored",
                            style = MaterialTheme.typography.labelMedium,
                            color = OrinOnSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                }
            }

            // ── Aliases section ───────────────────────────────────────────
            item {
                SectionLabel("ALIASES / NICKNAMES")
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    aliases.forEach { alias ->
                        AliasChip(
                            label = alias.alias,
                            onRemove = { viewModel.removeAlias(alias.id) }
                        )
                    }
                    // Add alias button chip
                    IconButton(
                        onClick = { viewModel.showAddAliasDialog() },
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(OrinSurfaceContainerLow)
                            .size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Add alias",
                            tint = OrinPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // ── Facts by category ─────────────────────────────────────────
            val grouped = attributes.groupBy { it.category.ifBlank { "general" } }
            if (grouped.isEmpty()) {
                item {
                    Text(
                        text = "No facts stored yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = OrinOnSurfaceVariant,
                    )
                }
            } else {
                grouped.forEach { (category, facts) ->
                    item {
                        SectionLabel(category.uppercase())
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            facts.forEach { attr ->
                                FactRow(
                                    text = attr.text,
                                    direction = attr.direction,
                                    onDelete = { viewModel.deleteAttribute(attr.id) }
                                )
                            }
                        }
                    }
                }
            }

            // ── Danger zone ───────────────────────────────────────────────
            item {
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.HorizontalDivider(color = OrinOutlineVariant.copy(alpha = 0.3f), thickness = 0.5.dp)
                Spacer(Modifier.height(16.dp))
                SectionLabel("DANGER ZONE")
                Spacer(Modifier.height(8.dp))
                
                Button(
                    onClick = { viewModel.blockPerson { onBack() } },
                    colors = ButtonDefaults.buttonColors(containerColor = OrinSurfaceContainerLow, contentColor = OrinPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    Icon(imageVector = Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Disable Tracking & Purge Memory")
                }
                Text(
                    text = "This will delete all stored facts for this person and prevent Orin from extracting any future notifications from them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = OrinOnSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }

    // ── Rename dialog ─────────────────────────────────────────────────────
    if (uiState.showRenameDialog) {
        var textValue by remember { mutableStateOf(uiState.person?.displayName ?: "") }
        AlertDialog(
            onDismissRequest = { viewModel.hideRenameDialog() },
            title = { Text("Rename person", color = OrinOnSurface) },
            text = {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrinPrimary,
                        focusedLabelColor = OrinPrimary,
                        cursorColor = OrinPrimary,
                        focusedTextColor = OrinOnSurface,
                        unfocusedTextColor = OrinOnSurface,
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.rename(textValue) }) {
                    Text("Save", color = OrinPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.hideRenameDialog() }) {
                    Text("Cancel", color = OrinOnSurfaceVariant)
                }
            },
            containerColor = OrinSurfaceContainerHigh,
        )
    }

    // ── Add alias dialog ──────────────────────────────────────────────────
    if (uiState.showAddAliasDialog) {
        var aliasText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { viewModel.hideAddAliasDialog() },
            title = { Text("Add alias / nickname", color = OrinOnSurface) },
            text = {
                Column {
                    Text(
                        text = "Aliases let Orin recognise different names for the same person (e.g. \"Mom\", \"Amma\").",
                        style = MaterialTheme.typography.bodySmall,
                        color = OrinOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = aliasText,
                        onValueChange = { aliasText = it },
                        label = { Text("Alias / nickname") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = OrinPrimary,
                            focusedLabelColor = OrinPrimary,
                            cursorColor = OrinPrimary,
                            focusedTextColor = OrinOnSurface,
                            unfocusedTextColor = OrinOnSurface,
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.addAlias(aliasText) }) {
                    Text("Add", color = OrinPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.hideAddAliasDialog() }) {
                    Text("Cancel", color = OrinOnSurfaceVariant)
                }
            },
            containerColor = OrinSurfaceContainerHigh,
        )
    }
}

// ── Reusable sub-composables ──────────────────────────────────────────────────

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = OrinOnSurfaceVariant,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun AliasChip(label: String, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(OrinSurfaceContainerLow)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = OrinOnSurface,
        )
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onRemove, modifier = Modifier.size(20.dp)) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Remove alias",
                tint = OrinOnSurfaceVariant,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun FactRow(text: String, direction: String, onDelete: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(OrinSurfaceContainerLow)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = if (direction == "SENT") "↑" else "↓",
                style = MaterialTheme.typography.labelMedium,
                color = if (direction == "SENT") OrinPrimary else OrinOnSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = OrinOnSurface.copy(alpha = 0.9f),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = "Delete fact",
                tint = OrinOutlineVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
