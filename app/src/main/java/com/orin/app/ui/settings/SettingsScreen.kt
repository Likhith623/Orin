package com.orin.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import com.orin.app.ui.theme.*

/**
 * Privacy Control Room — matches Stitch design "settinggs" screen.
 *
 * Sections:
 *  1. Apps Orin Listens To — WhatsApp toggle
 *  2. People — block/unblock per-person toggles
 *  3. Model & Performance — Sync Now + backlog count
 *  4. Export & Delete
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
) {
    val backlogSize  by viewModel.backlogSize.collectAsStateWithLifecycle()
    val isSyncing    by viewModel.isSyncing.collectAsStateWithLifecycle()
    val isImporting  by viewModel.isImporting.collectAsStateWithLifecycle()
    val userMessage  by viewModel.userMessage.collectAsStateWithLifecycle()

    // Delete confirmation dialog state
    var showDeleteDialog by remember { mutableStateOf(false) }

    // Snackbar
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(userMessage) {
        if (userMessage.isNotEmpty()) {
            snackbarHostState.showSnackbar(userMessage)
            viewModel.clearMessage()
        }
    }

    if (showDeleteDialog) {
        DeleteMemoryDialog(
            onConfirm = {
                viewModel.deleteAllMemory()
                showDeleteDialog = false
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    Scaffold(
        containerColor = OrinPureBlack,
        snackbarHost   = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector        = Icons.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint               = OrinPrimary,
                        )
                    }
                },
                title = {
                    Text(
                        text       = "Your data, your rules",
                        style      = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color      = OrinPrimary,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor         = OrinPureBlack,
                    scrolledContainerColor = OrinPureBlack,
                ),
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier            = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding      = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // ── Subtitle ─────────────────────────────────────────────────────
            item {
                Text(
                    text     = "Everything below controls what Orin is allowed to remember.",
                    style    = MaterialTheme.typography.bodyMedium,
                    color    = OrinOnSurfaceVariant,
                    modifier = Modifier.padding(bottom = 32.dp),
                )
            }

            // ── Section 1: Apps ───────────────────────────────────────────────
            item { SectionLabel("Apps Orin Listens To") }
            item {
                AppToggleRow(
                    appName = "WhatsApp",
                    enabled = true, // TODO: wire to DataStore preference
                    onToggle = { /* TODO: persist */ },
                )
            }

            item { SectionDivider() }

            // ── Section 2: WhatsApp Export ─────────────────────────────────────────────
            item { SectionLabel("WhatsApp Export") }
            item {
                WhatsAppExportSection(
                    isImporting    = isImporting,
                    onFileSelected = { uri -> viewModel.processWhatsAppExport(uri) }
                )
            }

            item { SectionDivider() }

            // ── Section 3: Model & Performance ───────────────────────────────
            item { SectionLabel("Model & Performance") }
            item {
                ModelPerformanceRow(
                    backlogSize = backlogSize,
                    isSyncing   = isSyncing,
                    onSyncNow   = { viewModel.triggerSyncNow() },
                )
            }

            item { SectionDivider() }

            // ── Section 4: Export & Delete ────────────────────────────────────
            item { SectionLabel("Export & Delete") }
            item {
                ExportDeleteSection(
                    onExport = { /* TODO: export memory to JSON */ },
                    onDelete = { showDeleteDialog = true },
                )
                Spacer(modifier = Modifier.height(40.dp))
            }
        }
    }
}

// ── Sub-composables ───────────────────────────────────────────────────────────

@Composable
private fun SectionLabel(text: String) {
    Text(
        text     = text.uppercase(),
        style    = MaterialTheme.typography.labelSmall,
        color    = OrinOnSurfaceVariant,
        fontWeight = FontWeight.Medium,
        letterSpacing = 2.sp,
        modifier = Modifier
            .alpha(0.6f)
            .padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun SectionDivider() {
    Spacer(modifier = Modifier.height(24.dp))
    HorizontalDivider(
        color     = OrinOutlineVariant.copy(alpha = 0.3f),
        thickness = 1.dp,
    )
    Spacer(modifier = Modifier.height(4.dp))
}

@Composable
private fun AppToggleRow(
    appName: String,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier          = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier          = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(OrinSurfaceContainerHigh),
                contentAlignment  = Alignment.Center,
            ) {
                Icon(
                    imageVector        = Icons.Outlined.Chat,
                    contentDescription = null,
                    tint               = OrinPrimary,
                    modifier           = Modifier.size(20.dp),
                )
            }
            Text(
                text  = appName,
                style = MaterialTheme.typography.bodyMedium,
                color = OrinOnSurface,
            )
        }
        Switch(
            checked         = enabled,
            onCheckedChange = onToggle,
            colors          = SwitchDefaults.colors(
                checkedThumbColor       = OrinPureBlack,
                checkedTrackColor       = OrinPrimary,
                uncheckedThumbColor     = OrinPureBlack,
                uncheckedTrackColor     = OrinSurfaceContainerHigh,
            )
        )
    }
}

@Composable
private fun WhatsAppExportSection(
    isImporting: Boolean,
    onFileSelected: (Uri) -> Unit
) {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) onFileSelected(uri)
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text  = "Export a WhatsApp chat (without media) as .txt, then upload it here. " +
                    "Orin will learn from both sides of the conversation — messages you sent and received.",
            style = MaterialTheme.typography.bodyMedium,
            color = OrinOnSurfaceVariant
        )
        Text(
            text  = "How to export: WhatsApp → Open chat → ⋮ menu → More → Export chat → Without media.",
            style = MaterialTheme.typography.labelSmall,
            color = OrinOnSurfaceVariant.copy(alpha = 0.6f)
        )

        OutlinedButton(
            onClick  = { launcher.launch("text/plain") },
            enabled  = !isImporting,
            shape    = RoundedCornerShape(50),
            colors   = ButtonDefaults.outlinedButtonColors(contentColor = OrinPrimary),
            border   = ButtonDefaults.outlinedButtonBorder
        ) {
            if (isImporting) {
                CircularProgressIndicator(
                    modifier    = Modifier.size(14.dp),
                    color       = OrinPrimary,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector        = Icons.Outlined.UploadFile,
                    contentDescription = null,
                    modifier           = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text  = if (isImporting) "Importing…" else "Select .txt Export",
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun ModelPerformanceRow(
    backlogSize: Int,
    isSyncing:   Boolean,
    onSyncNow:   () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier      = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text       = "Running on: GPU",
                    style      = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color      = OrinPrimary,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text     = "Gemma 4 · EmbeddingGemma 300M",
                    style    = MaterialTheme.typography.labelSmall,
                    color    = OrinOnSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .alpha(0.6f),
                )
            }

            OutlinedButton(
                onClick = onSyncNow,
                enabled = !isSyncing,
                shape   = RoundedCornerShape(50),
                colors  = ButtonDefaults.outlinedButtonColors(
                    contentColor         = OrinOnSurface,
                    disabledContentColor = OrinOnSurfaceVariant,
                ),
                border  = ButtonDefaults.outlinedButtonBorder,
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier  = Modifier.size(14.dp),
                        color     = OrinPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector        = Icons.Outlined.Sync,
                        contentDescription = null,
                        modifier           = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text("Sync Now", style = MaterialTheme.typography.labelMedium)
            }
        }

        if (backlogSize > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Icon(
                    imageVector        = Icons.Outlined.Memory,
                    contentDescription = null,
                    tint               = OrinOnSurfaceVariant,
                    modifier           = Modifier.size(14.dp),
                )
                Text(
                    text     = "$backlogSize message${if (backlogSize != 1) "s" else ""} waiting to be processed",
                    style    = MaterialTheme.typography.labelSmall,
                    color    = OrinOnSurfaceVariant,
                    modifier = Modifier.alpha(0.7f),
                )
            }
        }
    }
}

@Composable
private fun ExportDeleteSection(
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier            = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TextButton(
            onClick = onExport,
            colors  = ButtonDefaults.textButtonColors(contentColor = OrinPrimary),
        ) {
            Icon(
                imageVector        = Icons.Outlined.Download,
                contentDescription = null,
                modifier           = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text  = "Export my memory",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        TextButton(
            onClick = onDelete,
            colors  = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
            ),
        ) {
            Icon(
                imageVector        = Icons.Outlined.Delete,
                contentDescription = null,
                modifier           = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text  = "Delete all memory",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun DeleteMemoryDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor   = OrinSurfaceContainer,
        title = {
            Text(
                text  = "Delete all memory?",
                color = OrinOnSurface,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Text(
                text  = "This will permanently erase everything Orin has learned. This action cannot be undone.",
                color = OrinOnSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors  = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) { Text("Delete") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = OrinOnSurface)
            }
        },
    )
}
