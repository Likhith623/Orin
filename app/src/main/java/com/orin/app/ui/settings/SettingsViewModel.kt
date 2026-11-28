package com.orin.app.ui.settings

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orin.app.data.db.dao.RawMessageStagingDao
import com.orin.app.data.engine.WhatsAppExportParser
import com.orin.app.data.repository.MemoryRepository
import com.orin.app.notification.ExtractionForegroundService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import android.net.Uri
import javax.inject.Inject

private const val TAG = "SettingsViewModel"

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val memoryRepository: MemoryRepository,
    private val stagingDao: RawMessageStagingDao,
    private val whatsAppExportParser: WhatsAppExportParser,
) : ViewModel() {



    /** Live backlog count — polled every 5 seconds so it stays fresh. */
    private val _backlogSize = MutableStateFlow(0)
    val backlogSize: StateFlow<Int> = _backlogSize.asStateFlow()

    /** True while "Sync Now" is in flight. */
    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    /** True while a WhatsApp export is being parsed. */
    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    /** One-shot user message (empty string = no message). */
    private val _userMessage = MutableStateFlow("")
    val userMessage: StateFlow<String> = _userMessage.asStateFlow()

    init {
        pollBacklog()
    }

    // ── Actions ──────────────────────────────────────────────────────────────

    /** Process a shared or selected WhatsApp export .txt file. */
    fun processWhatsAppExport(uri: Uri) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            _userMessage.value = "Importing WhatsApp export… this may take a moment."
            try {
                val count = whatsAppExportParser.parseAndStage(uri)
                _userMessage.value = if (count > 0)
                    "Imported $count messages. Tap \"Sync Now\" to extract facts."
                else
                    "No messages found. Make sure you exported the correct .txt file."
            } catch (e: Exception) {
                Log.e(TAG, "WhatsApp import failed", e)
                _userMessage.value = "Import failed: ${e.localizedMessage}"
            } finally {
                _isImporting.value = false
            }
        }
    }

    /**
     * Manual Sync Now — starts the ExtractionForegroundService directly,
     * bypassing the WorkManager charging constraint (OEM reliability fallback).
     * Capped at [ExtractionForegroundService.MANUAL_BATCH_CAP] messages.
     */
    fun triggerSyncNow() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            val backlog = stagingDao.getExtractionBacklogSize()
            if (backlog == 0) {
                _userMessage.value = "No messages to process."
                return@launch
            }
            _isSyncing.value = true
            try {
                val intent = ExtractionForegroundService.startIntent(context, manual = true)
                context.startForegroundService(intent)
                _userMessage.value = "Sync started — processing up to 20 messages."
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start ExtractionForegroundService", e)
                _userMessage.value = "Sync failed to start. Check notification permissions."
            } finally {
                // Reset syncing flag after a short delay
                delay(3_000)
                _isSyncing.value = false
            }
        }
    }

    /** Wipe all memory attributes — triggered by "Delete all memory". */
    fun deleteAllMemory() {
        viewModelScope.launch {
            memoryRepository.deleteAllAttributes()
            _userMessage.value = "All memory has been deleted."
        }
    }

    fun clearMessage() { _userMessage.value = "" }

    // ── Private ──────────────────────────────────────────────────────────────

    private fun pollBacklog() {
        viewModelScope.launch {
            while (true) {
                _backlogSize.value = stagingDao.getExtractionBacklogSize()
                delay(5_000)
            }
        }
    }
}
