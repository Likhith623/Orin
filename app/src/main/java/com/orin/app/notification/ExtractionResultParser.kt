package com.orin.app.notification

import android.util.Log
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val TAG = "ExtractionResultParser"

/**
 * Parsed representation of a single fact extracted from a WhatsApp message.
 *
 * @param person   Who the fact is about ("sender" is resolved to the actual sender name upstream).
 * @param fact     The fact in third-person form.
 * @param category One of: preference, fact, event, opinion.
 */
@Serializable
data class ExtractedFact(
    val person: String,
    val fact: String,
    val category: String = "fact",
)

/**
 * Parses the JSON array emitted by Gemma 4 (2B) during fact extraction.
 *
 * Handles:
 * - Preamble/postamble text around the JSON array (model sometimes adds explanation)
 * - Truncated arrays (closes any unclosed brackets and retries)
 * - Missing or extra fields (lenient decoder)
 */
object ExtractionResultParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient         = true
        coerceInputValues = true
    }

    /**
     * Parse Gemma's raw response into a list of [ExtractedFact].
     * Returns an empty list on any failure.
     *
     * @param rawResponse  Full text response from the LLM.
     * @param senderName   Actual sender name — used to resolve "sender" references.
     */
    fun parse(rawResponse: String, senderName: String): List<ExtractedFact> {
        val jsonArray = extractJsonArray(rawResponse) ?: return emptyList()
        return try {
            val facts = json.decodeFromString<List<ExtractedFact>>(jsonArray)
            facts
                .filter { it.fact.isNotBlank() && it.person.isNotBlank() }
                .map { fact ->
                    // Resolve "sender" → actual sender name
                    val resolvedPerson = if (
                        fact.person.equals("sender", ignoreCase = true) ||
                        fact.person.equals("me", ignoreCase = true)
                    ) senderName else fact.person
                    fact.copy(person = resolvedPerson)
                }
        } catch (e: Exception) {
            Log.w(TAG, "JSON parse failed — raw: ${jsonArray.take(200)}", e)
            emptyList()
        }
    }

    /**
     * Extracts the first JSON array substring from [text].
     * Handles preamble and attempts to close a truncated array.
     */
    private fun extractJsonArray(text: String): String? {
        val start = text.indexOf('[')
        if (start == -1) return null

        val end = text.lastIndexOf(']')
        if (end != -1 && end > start) {
            return text.substring(start, end + 1)
        }

        // Truncated — try to close it
        val partial = text.substring(start)
        val recovered = "$partial]"
        return if (recovered.contains('{')) recovered else null
    }
}
