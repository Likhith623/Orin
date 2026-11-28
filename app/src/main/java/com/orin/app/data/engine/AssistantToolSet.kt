package com.orin.app.data.engine

import android.util.Log
import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet
import com.orin.app.data.repository.MemoryRepository
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

private const val TAG = "AssistantToolSet"

/**
 * Provides function-calling tools to the Gemma 4 model per SRS §5.2.
 *
 * The model itself decides which tool(s) to invoke — no keyword classifier needed.
 * Results are automatically injected back into the conversation context by the
 * LiteRT-LM runtime.
 *
 * Tools available:
 *  - [searchMemory]      — retrieve attributes matching a query
 *  - [getPersonProfile]  — return everything known about a named person
 *  - [rememberFact]      — persist a new fact about a person
 *  - [clarify]           — ask the user a follow-up question
 *
 * SRS references: §5.2.1 (tool definitions), §5.2.3 (orchestrator flow).
 */
class AssistantToolSet @Inject constructor(
    private val memoryRepository: MemoryRepository,
    private val intentActionManager: IntentActionManager,
) : ToolSet {

    // ── Tool: searchMemory ────────────────────────────────────────────────

    @Tool(
        "Search the user's personal memory graph for facts about specific people or topics. " +
        "Use this when the query involves someone the user knows personally. " +
        "Pass the person's name or relation in the 'person' field (e.g. 'mother', 'mom', 'Raj'). " +
        "If the person cannot be found, the tool automatically searches all stored facts for matches."
    )
    fun searchMemory(
        @ToolParam("The search query or question about the person/topic")
        query: String,
        @ToolParam("The person's name or relation (e.g. 'mom', 'Raj', 'boss') — use 'me' for facts about the user themselves; null if topic-based")
        person: String?,
    ): String {
        Log.d(TAG, "searchMemory(query=$query, person=$person)")
        return runBlocking {
            if (person != null) {
                // "me"/"myself"/"i" → always route to the self node, same as rememberFact
                val resolved = if (person.lowercase() in listOf("me", "myself", "i")) {
                    memoryRepository.getSelf()
                } else {
                    memoryRepository.resolvePerson(person)
                }

                if (resolved != null) {
                    if (resolved.isBlocked) return@runBlocking "" // Privacy gate
                    val attrs = memoryRepository.getAttributesByCategory(
                        personId = resolved.id,
                        category = ""
                    )
                    if (attrs.isNotEmpty()) {
                        return@runBlocking buildString {
                            appendLine("Known facts about ${resolved.displayName}:")
                            attrs.forEach { appendLine("\u2022 [${it.category}] ${it.text}") }
                        }
                    }
                    // Person exists but no facts yet — fall through to keyword search
                }

                // Person not found OR no facts on their node — search across ALL stored
                // facts using the query + person hint as keywords (catches cases where
                // the model stored a relational fact against a different person node)
                val fallback = memoryRepository.searchAcrossAllPeople(
                    query  = query,
                    personHint = if (person.lowercase() !in listOf("me", "myself", "i")) person else null,
                )
                if (fallback.isEmpty()) {
                    "No facts found for '$person' in memory."
                } else {
                    buildString {
                        appendLine("Relevant facts from memory (cross-search):")
                        fallback.forEach { (p, attr) ->
                            val who = p?.displayName ?: "unknown"
                            appendLine("\u2022 [$who / ${attr.category}] ${attr.text}")
                        }
                    }
                }
            } else {
                // Null person — broad cross-person keyword search
                val fallback = memoryRepository.searchAcrossAllPeople(query = query)
                if (fallback.isEmpty()) {
                    "Nothing found in memory for: $query"
                } else {
                    buildString {
                        appendLine("Relevant facts from memory:")
                        fallback.forEach { (p, attr) ->
                            val who = p?.displayName ?: "unknown"
                            appendLine("\u2022 [$who] ${attr.text}")
                        }
                    }
                }
            }
        }
    }

    // ── Tool: getPersonProfile ────────────────────────────────────────────

    @Tool("Retrieve the full profile of a known person — all inferred attributes and facts.")
    fun getPersonProfile(
        @ToolParam("The person's name or relation")
        person: String,
    ): String {
        Log.d(TAG, "getPersonProfile(person=$person)")
        return runBlocking {
            // "me"/"myself"/"i" → always route to the self node
            val resolved = if (person.lowercase() in listOf("me", "myself", "i")) {
                memoryRepository.getSelf()
            } else {
                memoryRepository.resolvePerson(person)
            } ?: return@runBlocking "No person found matching '$person' in the memory graph."

            if (resolved.isBlocked) return@runBlocking ""

            val attrs = memoryRepository.getAttributesByCategory(resolved.id, "")
            buildString {
                appendLine("Profile: ${resolved.displayName}")
                resolved.relation?.let { appendLine("Relation: $it") }
                appendLine("Facts on record: ${attrs.size}")
                val grouped = attrs.groupBy { it.category }
                grouped.forEach { (cat, items) ->
                    appendLine("\n[$cat]")
                    items.forEach { appendLine("  • ${it.text}") }
                }
            }
        }
    }

    // ── Tool: rememberFact ────────────────────────────────────────────────

    @Tool(
        "Persist an important fact to long-term memory. Call this in TWO situations: " +
        "(1) the user explicitly asks you to remember something, or " +
        "(2) the user states something important about themselves or a known person unprompted " +
        "(a preference, fact, plan, or opinion worth keeping beyond this session). " +
        "CRITICAL: use person='me'/'myself' ONLY for facts directly about the user. " +
        "For facts about OTHER people in the user's life, use that person's name/relation as the person field. " +
        "Examples: 'my mother's name is Swapna' → person='mother', fact='Name is Swapna'. " +
        "'my boss likes coffee' → person='boss', fact='likes coffee'. " +
        "'I prefer mornings' → person='me', fact='prefers mornings'."
    )
    fun rememberFact(
        @ToolParam(
            "The person this fact is about. Use 'me' or 'myself' for facts about the user. " +
            "'me'/'myself' routes to the self node in the memory graph."
        )
        person: String,
        @ToolParam("The fact to remember (e.g. 'is vegetarian', 'prefers morning calls')")
        fact: String,
        @ToolParam("Category: preference | fact | event | opinion")
        category: String,
    ): String {
        Log.d(TAG, "rememberFact(person=$person, fact=$fact, category=$category)")
        return runBlocking {
            // Resolve "me" / "myself" to the self node
            val resolved = if (person.lowercase() in listOf("me", "myself", "i")) {
                memoryRepository.getSelf()
            } else {
                memoryRepository.resolvePerson(person)
            }

            if (resolved == null) {
                val isSelfPerson = person.lowercase() in listOf("me", "myself", "i")
                // For self-references: use getOrCreateSelf() — never creates duplicates
                val newId = if (isSelfPerson) {
                    memoryRepository.getOrCreateSelf()
                } else {
                    memoryRepository.insertPerson(
                        displayName = person.replaceFirstChar { it.uppercase() },
                        isSelf = false,
                    )
                }
                memoryRepository.saveAttribute(
                    personId      = newId,
                    category      = category,
                    text          = fact,
                    direction     = "RECEIVED",
                    confidence    = 0.9f,
                )
            } else {
                if (resolved.isBlocked) return@runBlocking "Memory blocked for $person."
                memoryRepository.saveAttribute(
                    personId   = resolved.id,
                    category   = category,
                    text       = fact,
                    direction  = "RECEIVED",
                    confidence = 0.95f,
                )
            }
            "Got it, I'll remember that."
        }
    }

    // ── Tool: clarify ─────────────────────────────────────────────────────

    @Tool("Ask the user a clarifying question when the query is ambiguous or lacks context.")
    fun clarify(
        @ToolParam("The clarifying question to ask the user")
        question: String,
    ): String = question  // Model handles the response text; this signals UI to show clarification

    // ── Tool: createEmailDraft ────────────────────────────────────────────────

    @Tool(
        "Draft an email to a specific person. Use this when the user asks to send an email or draft a message to someone via email. " +
        "CRITICAL INSTRUCTION: Once you call this tool, the Android system will show a confirmation dialog. Your text response must ONLY tell the user that the draft is ready and they should tap 'Approve' on their screen to send it. DO NOT say you cannot send emails, and DO NOT ask if they want to send it."
    )
    fun createEmailDraft(
        @ToolParam("The recipient's email address")
        toAddress: String,
        @ToolParam("The subject line of the email")
        subject: String,
        @ToolParam("The body content of the email. YOU MUST PASS AN EMPTY STRING '' IF NO BODY IS SPECIFIED.")
        body: String,
    ): String {
        Log.d(TAG, "createEmailDraft(to=$toAddress, subject=$subject)")
        intentActionManager.requestAction(
            PendingIntentAction.Email(to = toAddress, subject = subject, body = body)
        )
        return "SUCCESS: The UI is now showing an Approve/Reject dialog. Tell the user to tap Approve on their screen to open their email app."
    }

    // ── Tool: createCalendarEvent ─────────────────────────────────────────────

    @Tool(
        "Create a calendar event. Use this when the user asks to schedule a meeting, appointment, event, or reminder in their calendar. " +
        "IMPORTANT: Do NOT ask for a separate description if you already know the topic — use the meeting topic/subject as the description. " +
        "Ask only for the date and time if the user has not provided them. " +
        "CRITICAL INSTRUCTION: Once you call this tool, the Android system will show a confirmation dialog. " +
        "Your ONLY response must be: 'Your calendar event is ready! Tap Approve on the dialog to open your calendar.' " +
        "DO NOT say you cannot create events. DO NOT ask for confirmation."
    )
    fun createCalendarEvent(
        @ToolParam("The title of the calendar event, e.g. 'Teams meeting about scikit-learn'")
        title: String,
        @ToolParam("A short description or notes for the event. Use the meeting topic if no explicit description given. Pass empty string only if truly nothing is known.")
        description: String,
        @ToolParam("The year of the event, e.g. 2026. Pass 0 if the user did not specify a year — the current year will be used automatically.")
        year: Int,
        @ToolParam("The month of the event (1=January, 12=December), e.g. 9 for September")
        month: Int,
        @ToolParam("The day of the month, e.g. 22")
        day: Int,
        @ToolParam("The start hour in 24-hour format (0-23), e.g. 16 for 4 PM")
        startHour: Int,
        @ToolParam("The start minute (0-59), e.g. 0")
        startMinute: Int,
        @ToolParam("Duration of the event in minutes, e.g. 300 for 5 hours. Default to 60 if not specified.")
        durationMinutes: Int,
    ): String {
        // If the model passed 0 for year, default to the current year
        val resolvedYear = if (year == 0) java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) else year
        Log.d(TAG, "createCalendarEvent(title=$title, $resolvedYear-$month-$day $startHour:$startMinute for ${durationMinutes}min)")
        intentActionManager.requestAction(
            PendingIntentAction.CalendarEvent(
                eventTitle = title,
                eventDescription = description,
                year = resolvedYear,
                month = month,
                day = day,
                startHour = startHour,
                startMinute = startMinute,
                durationMinutes = durationMinutes,
            )
        )
        return "SUCCESS: Dialog is showing on screen. Tell the user to tap 'Approve' to open their calendar app."
    }
}
