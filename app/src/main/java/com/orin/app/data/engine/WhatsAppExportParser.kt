package com.orin.app.data.engine

import android.content.Context
import android.net.Uri
import android.util.Log
import com.orin.app.data.db.dao.RawMessageStagingDao
import com.orin.app.data.db.entity.RawMessageStagingEntity
import com.orin.app.data.repository.MemoryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "WhatsAppExportParser"

@Singleton
class WhatsAppExportParser @Inject constructor(
    @ApplicationContext private val context: Context,
    private val memoryRepository: MemoryRepository,
    private val stagingDao: RawMessageStagingDao,
) {
    /**
     * Parses a WhatsApp .txt export and stages the messages.
     */
    suspend fun parseAndStage(uri: Uri): Int = withContext(Dispatchers.IO) {
        var count = 0
        try {
            val selfNode = memoryRepository.getSelf()
            val selfName = selfNode?.displayName?.lowercase() ?: "me"

            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                BufferedReader(InputStreamReader(inputStream)).use { reader ->
                    var currentSender: String? = null
                    var currentMessage: StringBuilder? = null

                    // Regex to match WhatsApp export date prefixes
                    val prefixRegex = Regex("^(?:\\[\\d{1,2}/\\d{1,2}/\\d{2,4}, \\d{1,2}:\\d{2}:\\d{2}\\]|\\d{1,2}/\\d{1,2}/\\d{2,4}, \\d{1,2}:\\d{2}\\s*-)\\s*([^:]+):\\s*(.*)")

                    var line = reader.readLine()
                    while (line != null) {
                        val match = prefixRegex.find(line)
                        if (match != null) {
                            if (currentSender != null && currentMessage != null) {
                                saveMessage(currentSender, currentMessage.toString(), selfName)
                                count++
                            }
                            
                            currentSender = match.groupValues[1].trim()
                            currentMessage = java.lang.StringBuilder(match.groupValues[2])
                        } else {
                            currentMessage?.append("\n")?.append(line)
                        }
                        line = reader.readLine()
                    }
                    
                    if (currentSender != null && currentMessage != null) {
                        saveMessage(currentSender, currentMessage.toString(), selfName)
                        count++
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing WhatsApp export", e)
        }
        return@withContext count
    }

    private suspend fun saveMessage(sender: String, message: String, selfName: String) {
        // Skip system messages and media-only entries
        if (message.isBlank()) return
        val lower = message.lowercase()
        if (lower.contains("<media omitted>") ||
            lower.contains("this message was deleted") ||
            lower.contains("messages and calls are end-to-end encrypted")) return

        // In a WhatsApp export file, messages you sent appear under your own display name.
        // Messages from the contact appear under their name.
        // → SENT  if sender matches the self node name
        // → RECEIVED otherwise (contact's messages or group members)
        val direction = if (sender.trim().lowercase() == selfName.trim().lowercase()) "SENT" else "RECEIVED"

        stagingDao.insert(
            RawMessageStagingEntity(
                sourceApp   = "WhatsApp",
                senderName  = sender.trim(),
                messageText = message.trim(),
                timestamp   = System.currentTimeMillis(),
                direction   = direction
            )
        )
    }
}

