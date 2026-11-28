# Orin — Software Requirements Specification
### On-Device Personal AI Assistant for Android
**Version:** 1.4 (Phase 1 Prototype)
**Date:** July 2026
**Status:** Draft — Pending Implementation

---

## Table of Contents
1. [Project Overview](#1-project-overview)
2. [Goals & Non-Goals](#2-goals--non-goals)
3. [System Architecture](#3-system-architecture)
4. [Technology Stack](#4-technology-stack)
5. [Core Modules](#5-core-modules)
   - 5.1 [LiteRT-LM Inference Engine](#51-litertlm-inference-engine)
   - 5.2 [Orchestrator (Function-Calling Agent)](#52-orchestrator-function-calling-agent)
   - 5.3 [Memory Engine (Person-Centric GraphRAG)](#53-memory-engine-person-centric-graphrag)
   - 5.4 [Notification Ingestion Pipeline](#54-notification-ingestion-pipeline)
   - 5.5 [Conversation Memory Manager](#55-conversation-memory-manager)
6. [Data Schema](#6-data-schema)
7. [UI / UX Specification](#7-ui--ux-specification)
8. [Privacy & Consent Design](#8-privacy--consent-design)
9. [Phase Roadmap](#9-phase-roadmap)
10. [Open Questions & Risks](#10-open-questions--risks)

---

## 1. Project Overview

**Orin** is a fully offline, on-device AI personal assistant for Android that is aware of the user's personal world — their relationships, preferences, and conversations — while keeping all data private on the device, never leaving it.

Unlike cloud assistants, Orin:
- Runs entirely on the user's hardware (GPU/NPU/CPU) using **LiteRT-LM + Gemma 4 E2B/E4B**
- Builds a **person-centric memory graph** from the user's notifications and messages
- Uses **native function-calling** (not a classifier) to route queries intelligently
- Surfaces a **beautiful card-based dashboard** and animated chat UI built with Jetpack Compose

**Core value proposition:**  
> *"An AI that actually knows your life — and keeps it to itself."*

---

## 2. Goals & Non-Goals

### ✅ Goals (Phase 1)
| # | Goal |
|---|------|
| G1 | Fully offline inference using LiteRT-LM + Gemma 4 E2B or E4B |
| G2 | Backend fallback chain: NPU → GPU → CPU with graceful degradation |
| G3 | Personal memory graph built from **received** WhatsApp messages via NotificationListenerService (sent-message capture deferred to Phase 2 export parser) |
| G4 | Native function-calling orchestrator (ToolSet API) replacing a standalone classifier |
| G5 | Person-centric SQLite schema with on-device embeddings |
| G6 | In-conversation sliding window memory |
| G7 | Card-based chat history dashboard (Home screen) |
| G8 | Animated, premium chat UI in Jetpack Compose |
| G9 | Person blocklist — user selects who to exclude from memory collection |
| G10 | Memory editor UI — users can view/delete what the AI knows |
| G11 | Target Android 14+ (minSdk 35) — Phase 1 ships to modern devices only |

### ❌ Non-Goals (Phase 1, deferred to Phase 2+)
- Voice input/output (STT/TTS)
- Cross-device sync
- WhatsApp `.txt` export parsing
- Full multi-hop graph traversal
- Cloud backup of memory graph
- Multi-user profiles

---

## 3. System Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                         Orin Android App                        │
│                                                                 │
│  ┌─────────────────────┐    ┌───────────────────────────────┐  │
│  │     Chat Screen     │    │   Dashboard (Home Screen)     │  │
│  │  (Animated Compose) │    │  (Card-based Chat History)    │  │
│  └──────────┬──────────┘    └──────────────┬────────────────┘  │
│             │                              │                    │
│  ┌──────────▼──────────────────────────────▼────────────────┐  │
│  │                  ViewModel / UI State Layer                │  │
│  └──────────────────────────┬─────────────────────────────┘   │
│                             │                                   │
│  ┌──────────────────────────▼─────────────────────────────┐   │
│  │              Orchestrator (AssistantAgent)              │   │
│  │                                                         │   │
│  │  Input: user message + conversation context             │   │
│  │  Process: Invoke Gemma 4 with ToolSet registered        │   │
│  │  Output: text response + optional tool calls            │   │
│  │                                                         │   │
│  │  Tools: searchMemory | getPersonProfile | clarify | rememberFact │   │
│  └────────────────────────┬────────────────────────────────┘   │
│              ┌────────────┼────────────────┐                   │
│   ┌──────────▼──────┐  ┌──▼──────────────┐ │                   │
│   │  LiteRT-LM      │  │  Memory Engine  │ │                   │
│   │  Inference      │  │                 │ │                   │
│   │  Engine         │  │  ┌────────────┐ │ │                   │
│   │                 │  │  │  People DB │ │ │                   │
│   │  NPU → GPU →    │  │  │  (SQLite)  │ │ │                   │
│   │  CPU fallback   │  │  └─────┬──────┘ │ │                   │
│   │                 │  │        │        │ │                   │
│   │  Gemma 4 E2B    │  │  ┌─────▼──────┐ │ │                   │
│   │  or E4B model   │  │  │ Attributes │ │ │                   │
│   │  (.litertlm)    │  │  │ + Embeddings│ │ │                   │
│   └─────────────────┘  │  └────────────┘ │ │                   │
│                         └────────────────┘ │                   │
│                                            │                   │
│  ┌─────────────────────────────────────────▼────────────────┐  │
│  │          Notification Ingestion Pipeline                  │  │
│  │  NotificationListenerService → Parser → Entity Extractor  │  │
│  │  → People Resolver → Attribute Writer                     │  │
│  └──────────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────┘
```

---

## 4. Technology Stack

| Layer | Technology | Notes |
|-------|-----------|-------|
| **Language** | Kotlin | 100% Kotlin, coroutines throughout |
| **UI Framework** | Jetpack Compose | Material 3, custom animations |
| **Architecture** | MVVM + Clean Architecture | ViewModel, UseCases, Repositories |
| **DI** | Hilt | All injection via Hilt |
| **LLM Runtime** | **LiteRT-LM** | Google's on-device LLM inference library; `Engine` / `Conversation` / `ToolSet` API |
| **Model** | **Gemma 4 E2B / E4B** | `.litertlm` quantized format |
| **Inference Backends** | NPU → GPU → CPU | Fallback chain via `EngineConfig` |
| **Database** | **Room + SQLite** | For people, attributes, conversations |
| **Embeddings** | **EmbeddingGemma** | Google's dedicated on-device embedding model (~308M params, `.task` file). **Runs via a separate API from LiteRT-LM** — three options evaluated: (a) **MediaPipe Tasks `TextEmbedder`** — recommended: plug-and-play, `TextEmbedder.createFromOptions()` + `.embed(text)`; adds MediaPipe Tasks as a dependency alongside LiteRT-LM. (b) Raw LiteRT `.tflite` interpreter — requires manual tokenization. (c) Google AI Edge RAG Library — bundles chunking + embedding + retrieval, but may conflict with our person-centric schema; use only its embedding piece if adopted. **Important**: EmbeddingGemma and the LLM are two separate model lifecycles held in memory simultaneously during extraction — factor combined RAM into R3 and R2's budget-device planning. |
| **Async** | Kotlin Coroutines + Flow | Streaming token output via Flow |
| **Notification Access** | `NotificationListenerService` | For WhatsApp message ingestion |
| **Build** | Gradle (KTS) | Min SDK: **35**, Target SDK: 36 — _raised from 26 to match actual project config; narrows device support to Android 14+ but avoids legacy compat burden for Phase 1_ |

### Model Size Planning

| Model | Size (approx) | RAM Needed | Target Devices |
|-------|--------------|------------|---------------|
| Gemma 4 E2B (INT4) | **~2.47 GB** (actual: 2,588,147,712 bytes) | ≥4 GB RAM | Mid-range, budget |
| Gemma 4 E4B (INT4) | **~3.41 GB** (actual: 3,659,530,240 bytes) | ≥6 GB RAM | Flagship, upper mid-range |
| **EmbeddingGemma** | **~0.6 GB** | **+~0.5 GB RAM** | **All devices — held in memory alongside LLM during extraction** |

> **Strategy**: Detect available RAM at first launch and auto-select E2B or E4B. Allow user override in settings. Budget **combined** LLM + EmbeddingGemma RAM when evaluating device eligibility — not just the LLM alone.

---

## 5. Core Modules

### 5.1 LiteRT-LM Inference Engine

**Responsibility**: Initialize and manage the Gemma 4 model lifecycle, handle backend selection, expose a streaming inference interface.

#### 5.1.1 Backend Fallback Chain

The engine must attempt backends in order: **NPU → GPU → CPU**. Each failure is caught and the next attempted. This must be validated across device families before any release.

```kotlin
// InferenceEngineFactory.kt
object InferenceEngineFactory {

    fun create(context: Context, modelPath: String): Engine {
        val backends = listOf(
            Backend.NPU(nativeLibraryDir = context.applicationInfo.nativeLibraryDir),
            Backend.GPU(),
            Backend.CPU()
        )
        for (backend in backends) {
            try {
                val config = EngineConfig(modelPath = modelPath, backend = backend)
                val engine = Engine.create(config)
                Log.i("Orin", "Engine initialized on: ${backend::class.simpleName}")
                return engine
            } catch (e: Exception) {
                Log.w("Orin", "Backend ${backend::class.simpleName} failed: ${e.message}")
            }
        }
        throw IllegalStateException("No viable inference backend found on this device.")
    }
}
```

#### 5.1.2 AndroidManifest Requirements

GPU support requires these native library declarations inside `<application>`:

```xml
<uses-native-library android:name="libvndksupport.so" android:required="false"/>
<uses-native-library android:name="libOpenCL.so" android:required="false"/>
```

#### 5.1.3 ConversationSession

Each chat session corresponds to one `Conversation` object from the LiteRT-LM engine. The session is initialized with a system prompt that defines Orin's persona and tool context.

**System Prompt Template:**
```
You are Orin, a private AI assistant running entirely on this device.
You have access to the user's personal memory graph via tools.
Always prioritize personal context when the query involves people the user knows.
Be warm, concise, and contextually aware. Never reveal raw memory data — 
synthesize it naturally into your response.
If the user states something important about themselves or someone they know 
(a preference, a fact, a plan, an opinion), call rememberFact proactively — 
do not wait for the user to ask you to save it.
```

#### 5.1.4 Streaming Token Output

Responses stream via Kotlin `Flow<String>` — each emission is a token. The UI renders tokens as they arrive (typewriter effect).

```kotlin
// Pseudocode
fun generateResponse(prompt: String): Flow<String> = flow {
    conversation.addMessage(role = Role.USER, content = prompt)
    conversation.generateResponse().collect { token -> emit(token) }
}
```

---

### 5.2 Orchestrator (Function-Calling Agent)

**Responsibility**: Implement the `ToolSet` interface to give Gemma 4 a set of callable tools. The model itself decides which tool to invoke based on the user's query — no separate classifier needed.

#### 5.2.1 Tool Definitions

```kotlin
// AssistantToolSet.kt
class AssistantToolSet(
    private val memoryRepository: MemoryRepository,
    private val conversationContext: ConversationContext
) : ToolSet {

    @Tool("Search the user's personal memory graph for facts about specific people or topics. " +
          "Use this when the query involves someone the user knows personally.")
    fun searchMemory(
        @ToolParam("The search query or question about the person/topic") query: String,
        @ToolParam("The person's name or relation (e.g. 'mom', 'Raj', 'boss') — null if topic-based") 
        person: String?
    ): String {
        return memoryRepository.search(query = query, personHint = person)
    }

    @Tool("Retrieve the full profile of a known person — all inferred attributes and facts.")
    fun getPersonProfile(
        @ToolParam("The person's name or relation") person: String
    ): String {
        return memoryRepository.getPersonProfile(person)
    }

    @Tool("Ask the user a clarifying question when the query is ambiguous or lacks context.")
    fun clarify(
        @ToolParam("The clarifying question to ask the user") question: String
    ): String = question  // model handles the response text; this signals UI to show clarification state

    @Tool(
        "Persist an important fact to long-term memory. Call this in TWO situations: " +
        "(1) the user explicitly asks you to remember something, or " +
        "(2) the user states something important about themselves or a known person unprompted " +
        "(a preference, fact, plan, or opinion worth keeping beyond this session). " +
        "Use person='me' or 'myself' when the fact is about the user themselves."
    )
    fun rememberFact(
        @ToolParam(
            "The person this fact is about. Use 'me' or 'myself' for facts about the user. " +
            "'me'/'myself' routes to the self node in the memory graph."
        ) person: String,
        @ToolParam("The fact to remember (e.g. 'is vegetarian', 'prefers morning calls')") fact: String,
        @ToolParam("Category: preference | fact | event | opinion") category: String
    ): String {
        // person == "me" || "myself" → resolve to self node (isSelf = true)
        memoryRepository.addManualFact(person = person, fact = fact, category = category)
        return "Got it, I'll remember that."
    }
}
```

#### 5.2.2 Tool Selection Logic (Model-Driven)

The orchestrator does **not** hard-code routing logic. Instead:
1. `AssistantToolSet` is registered with the `Conversation` at session init
2. Gemma 4's function-calling capability determines which tool (if any) to invoke
3. Tool results are injected back into the conversation context
4. The model generates a final natural-language response

**Fallback**: If the model fails to invoke tools correctly (observed in testing with small models), add lightweight keyword pre-filter as a fallback — not as primary routing.

#### 5.2.3 Orchestrator Flow

```
User Message
     │
     ▼
Add to ConversationContext (sliding window)
     │
     ▼
[Keyword Pre-Filter] — inject "personal_context_likely" hint if personal markers found
     │
     ▼
Call conversation.generateResponse() with ToolSet registered
     │
     ├── Model invokes searchMemory(query, person)
     │        └── MemoryRepository.search() → SQLite + embedding lookup
     │        └── Result injected into context
     │        └── ⚑ Tag response: memoryToolsUsed += "searchMemory(person)"
     │
     ├── Model invokes getPersonProfile(person)
     │        └── Full attribute set returned
     │        └── ⚑ Tag response: memoryToolsUsed += "getPersonProfile(person)"
     │
     ├── Model invokes rememberFact(person, fact, category)
     │        └── MemoryRepository.addManualFact() → written to attributes table
     │        └── person="me"/"myself" → routed to self node (isSelf=true)
     │        └── ⚑ Tag response: factSaved = true
     │
     └── Model generates final response → Stream to UI
              ├── If memoryToolsUsed is non-empty → UI renders disclosure chip
              │   "🧠 Based on inferred context"
              └── If factSaved = true → UI renders save chip
                  "💾 Saved to memory"
```

> **Disclosure is unconditional**: the chip fires whenever any memory tool was invoked — it is not gated on blocklist status, confidence level, or any other condition. The intent is that the user always knows when the AI's answer draws on their message history rather than the model's own knowledge.

---

### 5.3 Memory Engine (Person-Centric GraphRAG)

**Responsibility**: Store, retrieve, and manage the user's personal knowledge graph. All data is local SQLite. Retrieval is person-first, then semantic similarity as secondary.

#### 5.3.1 Retrieval Strategy

```
Query: "What does my mom like to eat?"
  │
  ▼
1. Resolve entity: "mom"
   a. Check person_aliases table first (COLLATE NOCASE) → match → person_id = 3
   b. If no alias match → fuzzy match on people.display_name / people.relation
  │
  ▼
2. Check is_blocked for person_id 3 → if true, abort and return empty result
  │
  ▼
3. Pull attributes for person_id 3 WHERE category = 'preference'
  │
  ▼
4. If many results: rank by EmbeddingGemma cosine similarity to query
  │
  ▼
5. Return top-K as structured context string to Orchestrator tool
  │
  ▼
6. Model synthesizes: "Your mom likes apples."
```

**Cross-person queries** (e.g. "Who mentioned food?"):
- Fallback to full embedding search across all attributes
- Slower path, expected to be rare

#### 5.3.2 Entity Extraction (from Notifications)

When a notification arrives from WhatsApp:
1. **Parse** sender name (`title`) and message body from notification extras
2. **Resolve** sender to a `people` node via alias lookup then display_name match (create if first seen)
3. **Extract** attributes using a lightweight LLM prompt (async, background):
   ```
   Extract facts, preferences, and events from this message.
   Format: [category]|[fact text]
   Message: "I like to eat apples, dear"
   Sender: Mom
   ```
   All extracted facts are attributed to the sender's person node.
4. **Store** with confidence score + original message as `source_message`
   (`direction` column defaults to `'RECEIVED'` — will be populated by the Phase 2 export parser)
5. **Embed** the fact text using **EmbeddingGemma** (MediaPipe `TextEmbedder`, on-device)
6. **Write** to `attributes` table

> **Important**: Extraction runs asynchronously in a background coroutine. It does NOT block the main thread or the user's active conversation.

---

### 5.4 Notification Ingestion & Extraction Pipeline

**Responsibility**: Capture incoming WhatsApp messages via `NotificationListenerService`, stage them, triage for memory-worthiness using the cheap embedding model, and extract structured facts using Gemma 4 (2B) only during charging windows — decoupled from live capture entirely.

> **Capture scope**: WhatsApp only, received messages only. Sent-message capture is **not** attempted live — `NotificationListenerService` does not fire for outgoing messages, and `AccessibilityService` was evaluated and ruled out (account-ban and Play policy risk). That gap is deferred to Stage 2 via WhatsApp's `.txt` chat export Share Target. Schema fields (`is_self`, `direction`) are in place now, dormant, so Stage 2 requires no redesign.

#### 5.4.1 End-to-End Pipeline Flow

```
WhatsApp notification posted
        ↓
NotificationListenerService captures (Sender, Message Text, Timestamp)
        ↓
Blocklist check — is_blocked lookup for this sender    ← enforced HERE, before storage
        ↓ (if not blocked)
raw_message_staging table (Room) — sender, text, timestamp, processed=false
        ↓
EmbeddingGemma triage filter (cheap, runs anytime — not gated to charging)
  → compares message embedding against "memory-worthy" reference set
  → not memory-worthy → mark processed=true, discard, done
  → memory-worthy → stays staged, flagged for extraction
        ↓ (charging window only, via Foreground Service)
Gemma 4 (2B) extraction — staged messages → (Subject, Predicate, Object)
  → checks: is a chat generation currently active in the LiteRT-LM engine?
    → yes: reschedule, don't contend for the engine
    → no: proceed
        ↓
EmbeddingGemma — embeds the extracted fact text for storage/retrieval
        ↓
attributes table — structured, editable, deletable, visible in Memory Editor
```

#### 5.4.2 NotificationListenerService

The list of allowed apps is read from **`OrinPreferences.allowedApps`** (DataStore) — it is never hardcoded. Blocklist check happens here, before anything reaches staging, so a blocked person's raw text never sits in the database.

```kotlin
// OrinNotificationListener.kt
class OrinNotificationListener : NotificationListenerService() {

    @Inject lateinit var ingestionPipeline: NotificationIngestionPipeline
    @Inject lateinit var preferencesRepository: PreferencesRepository

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName
        val allowedApps = preferencesRepository.getAllowedAppsSync()
        if (packageName !in allowedApps) return

        val extras = sbn.notification.extras
        val contactName = extras.getString(Notification.EXTRA_TITLE) ?: return
        val message = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return

        // Blocklist enforced at capture — before storage
        if (ingestionPipeline.isBlocked(contactName = contactName)) return

        ingestionPipeline.stageRawMessage(
            source = packageName,
            contactName = contactName,
            message = message,
            timestamp = sbn.postTime
        )
    }
}
```

#### 5.4.3 Default Allowed Apps (DataStore Initial Value)

```kotlin
val DEFAULT_ALLOWED_APPS = setOf(
    "com.whatsapp",
    "com.whatsapp.w4b"   // WhatsApp Business
)
```

#### 5.4.4 Raw Message Staging Table

Messages land here immediately after capture. Nothing is extracted in real time — this decouples capture from the expensive model.

```sql
CREATE TABLE raw_message_staging (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    sender_name  TEXT NOT NULL,
    message_text TEXT NOT NULL,
    source_app   TEXT NOT NULL,       -- e.g. com.whatsapp
    timestamp    INTEGER NOT NULL,    -- Unix ms
    processed    INTEGER NOT NULL DEFAULT 0,  -- 0=pending, 1=done/discarded
    worthy       INTEGER,             -- NULL=not triaged, 1=worthy, 0=not worthy
    created_at   INTEGER NOT NULL
);
```

#### 5.4.5 EmbeddingGemma Triage Filter

Before the expensive Gemma 4 model ever runs, a cheap embedding-similarity check filters messages down to only those plausibly worth extracting. This step uses EmbeddingGemma (MediaPipe `TextEmbedder`) which is fast enough to run at any time, not gated to charging.

- Embeds the incoming message text.
- Compares cosine similarity against a curated **"memory-worthy" reference set** (facts, preferences, events, plans).
- Below threshold → `processed=true, worthy=false` — discarded without touching the expensive model.
- Above threshold → `worthy=true` — stays staged, flagged for extraction in the next charging window.

#### 5.4.6 Required Manifest Entry

```xml
<service
    android:name=".notification.OrinNotificationListener"
    android:label="Orin Memory"
    android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
    <intent-filter>
        <action android:name="android.service.notification.NotificationListenerService"/>
    </intent-filter>
</service>
```

#### 5.4.7 Charging-Gated Extraction (WorkManager + Foreground Service)

Heavy extraction runs **only during charging windows**, triggered by `WorkManager` with `setRequiresCharging(true)`. The worker drives a **Foreground Service** (not a plain background `Worker`) to avoid execution-time kills mid-batch.

```kotlin
// ExtractionWorkRequest
val request = PeriodicWorkRequestBuilder<ExtractionWorker>(1, TimeUnit.HOURS)
    .setConstraints(
        Constraints.Builder()
            .setRequiresCharging(true)
            .build()
    )
    .build()
```

**Engine contention guard**: before claiming the LiteRT-LM engine, the extraction job checks whether a live chat generation is in flight. If yes, it reschedules rather than colliding (same single-generation constraint as the Q4 stream-cancellation rule, now applied to background jobs).

**Foreground Service lifecycle**:
1. Load LiteRT-LM engine once.
2. Fetch all `worthy=true, processed=false` staged messages.
3. Process full triaged backlog.
4. Explicitly unload the model.
5. Stop service — nothing stays resident afterward.

**Backlog safety valve**: if `raw_message_staging` grows past a configurable threshold (default: 500 rows) without a charging window occurring, process a capped batch (default: 50 rows) unconditionally rather than letting the backlog grow unbounded.

#### 5.4.8 OEM Battery Manager Reliability

Aggressive OEM battery managers (MIUI, ColorOS, Samsung) can silently kill `WorkManager` tasks regardless of charging state.

- **Onboarding** requests battery-optimization exemption (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) with plain-language framing: *"Orin learns from your messages in the background. Without this, syncing may be delayed."*
- **Settings** exposes a manual **"Sync now"** button as a guaranteed fallback — this triggers the extraction Foreground Service directly, bypassing `WorkManager` entirely.

#### 5.4.9 User Permission Flow (Onboarding)

- 4-screen onboarding flow: **Welcome → What Orin Does → Notification Access → Setting Up Orin**
- On the Notification Access screen: explain what Orin reads and why, with a button to open `Settings → Notification Access`
- App checks `NotificationManagerCompat.getEnabledListenerPackages()` to verify grant
- If not granted, notifications feature is disabled gracefully (chat still works without it)
- Consent model: **opt-out blocklist** (not per-person opt-in) — every person captured appears in the Memory → People screen; user can block any person at any time, which purges their staged and extracted data retroactively

---



### 5.5 Conversation Memory Manager

**Responsibility**: Maintain in-conversation context so the AI remembers what was said earlier in the same session.

#### 5.5.1 Sliding Window

- Keep last **N = 20 message turns** (10 user + 10 assistant) in active context
- When limit is reached: summarize older messages via a short Gemma call:
  ```
  Summarize this conversation history in 3-5 sentences, preserving key facts discussed:
  [older messages]
  ```
- Inject summary as a `SYSTEM` role message at the start of active window

#### 5.5.2 Session Persistence

- Each `ChatSession` stored in Room DB with: `sessionId`, `title` (auto-generated from first message), `createdAt`, `lastMessageAt`, `preview`
- Individual messages stored in `messages` table linked to session
- Dashboard loads sessions from DB as a list → card UI

---

## 6. Data Schema

### 6.1 Memory Graph (SQLite via Room)

```sql
-- Core person node
CREATE TABLE people (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    display_name    TEXT NOT NULL,
    relation        TEXT,               -- "mother", "coworker", "friend", "self"
    is_self         INTEGER NOT NULL DEFAULT 0,  -- 1 = this is the device owner's own node
    contact_ref     TEXT,               -- Android ContactsContract URI, if linked
    is_blocked      INTEGER NOT NULL DEFAULT 0,  -- 1 = user has blocked this person
    blocked_at      INTEGER,            -- timestamp of block action
    source_app      TEXT,               -- "whatsapp", "manual", "onboarding"
    avatar_uri      TEXT,               -- local URI if linked to contact
    created_at      INTEGER NOT NULL,
    updated_at      INTEGER NOT NULL
);

-- Known aliases / alternative names for a person
-- Checked first in entity resolution before fuzzy display_name matching
CREATE TABLE person_aliases (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    person_id   INTEGER NOT NULL REFERENCES people(id) ON DELETE CASCADE,
    alias       TEXT NOT NULL,
    created_at  INTEGER NOT NULL
);
CREATE UNIQUE INDEX idx_alias_text ON person_aliases(alias COLLATE NOCASE);
-- Note: alias → person is intentionally one-to-one for Phase 1.
-- Ambiguous aliases (same alias → multiple people) should route to the clarify tool, not silently pick one.

-- Facts, preferences, events per person
CREATE TABLE attributes (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    person_id        INTEGER NOT NULL REFERENCES people(id) ON DELETE CASCADE,
    category         TEXT NOT NULL,     -- "preference" | "fact" | "event" | "opinion"
    text             TEXT NOT NULL,     -- "likes apples"
    source_message   TEXT,              -- original raw message for transparency
    source_app       TEXT,              -- where this came from
    direction        TEXT NOT NULL DEFAULT 'RECEIVED'
                     CHECK(direction IN ('SENT','RECEIVED')),
                                        -- Phase 1: always 'RECEIVED' (notification-only ingestion)
                                        -- Phase 2: 'SENT' populated by WhatsApp .txt export parser
                                        -- RECEIVED = contact said this (higher-confidence self-report)
                                        -- SENT = user said this (could be about self or about contact)
    confidence       REAL DEFAULT 1.0,  -- 0.0–1.0 from extraction model
    embedding        BLOB,              -- float32 array, EmbeddingGemma vector
    created_at       INTEGER NOT NULL,
    last_confirmed   INTEGER            -- nullable; set when user confirms or re-observes
);

-- Relationships between known people
CREATE TABLE person_links (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    person_a    INTEGER REFERENCES people(id) ON DELETE CASCADE,
    person_b    INTEGER REFERENCES people(id) ON DELETE CASCADE,
    relation    TEXT NOT NULL           -- "mother_of" | "works_with" | "married_to"
);

-- Indexes for fast retrieval
CREATE INDEX idx_attributes_person ON attributes(person_id);
CREATE INDEX idx_attributes_category ON attributes(person_id, category);
CREATE INDEX idx_attributes_direction ON attributes(person_id, direction);
CREATE INDEX idx_people_relation ON people(relation);
CREATE INDEX idx_people_self ON people(is_self);  -- fast self-node lookup
```

The `self` person node (the device owner) **must be created at onboarding** (step 3 — "Your Profile"), before any notification ingestion begins. It is the anchor for `rememberFact(person="me")` during chat (Phase 1) and for sent-message attribution from the export parser (Phase 2).

```kotlin
// Created once at onboarding completion, never auto-created from notifications
val selfNode = Person(
    displayName = onboardingName,   // from user input or Android contact
    relation = "self",
    isSelf = true,
    isBlocked = false,
    sourceApp = "onboarding",
    createdAt = System.currentTimeMillis()
)
db.peopleDao().insert(selfNode)
// Seed aliases from onboarding: "I", "me", "myself" pre-added for extraction matching
```

### 6.2 Chat History (SQLite via Room)

```sql
CREATE TABLE chat_sessions (
    id            TEXT PRIMARY KEY,     -- UUID
    title         TEXT,                 -- auto-generated or user-renamed
    preview       TEXT,                 -- last message snippet
    created_at    INTEGER NOT NULL,
    updated_at    INTEGER NOT NULL,
    message_count INTEGER DEFAULT 0
);

CREATE TABLE messages (
    id            TEXT PRIMARY KEY,     -- UUID
    session_id    TEXT NOT NULL REFERENCES chat_sessions(id) ON DELETE CASCADE,
    role          TEXT NOT NULL,        -- "user" | "assistant" | "system"
    content       TEXT NOT NULL,
    tool_calls    TEXT,                 -- JSON blob of any tool calls made
    timestamp     INTEGER NOT NULL,
    is_summarized INTEGER DEFAULT 0    -- 1 if this was part of a summarized window
);
```

### 6.3 App Settings (DataStore)

Stored via **Jetpack DataStore (Proto)**:

```kotlin
data class OrinPreferences(
    val selectedModel: ModelSize,       // E2B or E4B
    val backendCache: BackendCache?,    // version-keyed backend cache (null = not yet probed)
    val notificationsEnabled: Boolean,
    val allowedApps: Set<String>,       // which apps to listen to
    val onboardingComplete: Boolean,
    val selfPersonId: Long,             // Room ID of the self person node, set at onboarding
    val themeDarkMode: Boolean
)
```

---

## 7. UI / UX Specification

### 7.1 Navigation Structure

```
Bottom Navigation:
├── Home (Dashboard)     → Chat history cards
├── Chat                 → Active conversation
└── Memory              → Person profiles + memory editor
```

### 7.2 Home Dashboard Screen

**Design**: Dark glassmorphism aesthetic. Cards float with subtle shadows.

**Components**:
- **Header**: "Good morning, [name]" with date/time — subtle gradient text
- **Recent Chats**: Horizontally or vertically scrollable cards
  - Each card: AI-generated title, preview text, timestamp, message count chip
  - Card tap → open that session in Chat screen
  - Card long-press → rename / delete options
- **Memory Snapshot Widget**: A collapsible section showing "Recent things I learned" — last 3 attribute extractions
- **FAB**: New Chat button (pulsing animation on first launch)
- **Animations**:
  - Cards enter with staggered slide-up + fade
  - Pull-to-refresh with custom Lottie animation

### 7.3 Chat Screen

**Design**: Premium dark chat UI. Inspired by a blend of Gemini and Claude's interfaces.

**Components**:
- **Message Bubbles**:
  - User messages: right-aligned, accent color, rounded corners
  - Assistant messages: left-aligned, dark surface with glassmorphism, avatar icon
  - **Streaming text**: typewriter effect as tokens arrive, with blinking cursor
  - **Thinking indicator**: animated dots while model processes
- **Tool Call Indicator**: Two chips, both always visible when their respective tool fires:
  - **`🧠 Based on inferred context`** — shown when `searchMemory` or `getPersonProfile` was called. Tapping opens a bottom sheet: which tool, which person/query, link to that person's memory profile. Count shown if multiple: *"🧠 Based on inferred context (2 sources)"*
  - **`💾 Saved to memory`** — shown when `rememberFact` was called. Tapping opens a bottom sheet showing what was saved and to which person (or "yourself" if self node). This is the user's confirmation that Orin persisted something beyond the current session.
- **Input Bar**:
  - Multiline text input with send button
  - Animated expand/collapse as user types
  - Character count (soft) for very long inputs
  - **Disabled while a generation is in flight** — send button grayed out, input field locked, with a "Orin is responding…" indicator. No concurrent or interrupted generations until Q4 (engine-side cancellation safety) is verified.
- **Session Title**: Shown in top bar, tappable to rename
- **Animations**:
  - New message bubbles slide in from bottom
  - Smooth keyboard avoid behavior
  - Scroll-to-bottom FAB appears when user scrolls up

### 7.4 Memory Screen

**Design**: Contact-card style per person.

**Components**:
- **People List**: Avatar, name, relation badge, attribute count
- **Person Detail Screen**: Tap → shows all attributes in categorized sections (Preferences, Facts, Events, Opinions)
- **Attribute Card**: Shows text + source message (expandable) + timestamp + confidence bar. *Phase 2*: adds a direction badge (`received` | `sent`) once the export parser populates the `direction` field.
- **Delete**: Swipe-to-delete individual attributes
- **Aliases Section**: Chips showing all known aliases for this person (e.g., "mom", "amma", "mother"). Add alias button. Tap chip to delete. Feeds directly into entity resolution.
- **Status Indicator**: Visual badge per person showing their tracking state — **Active** (green dot, memory being collected) or **Blocked** (crossed-out icon, no data collected or returned). Matches the `is_blocked` field in the people table.
- **Person Links**: "Related people" section at bottom of profile

### 7.5 Onboarding Flow

1. **Welcome Screen** — animated logo + one-liner value prop
2. **Privacy Promise** — explicit: "Everything stays on your device"
3. **Your Profile** — user enters their name (used for the dashboard greeting and `self` node creation). Optional: link to an Android contact for avatar + phone number. This step **creates the `self` person node** in the database and seeds it with the name as both `display_name` and a starting alias. Required step — cannot be skipped, though name can be changed later in Settings.
4. **Notification Permission** — explain what it reads + grant button
5. **Model Download** — progress bar with device-appropriate model selection (E2B or E4B auto-selected by RAM). Two separate progress bars: LLM download first, EmbeddingGemma download second. App enters basic chat mode once LLM is ready.
6. **Optimizing for your device** — *separate* full-screen step shown only on first launch after download; displays while the backend probe runs (NPU → GPU → CPU). Copy: *"Setting up Orin for your hardware — this only happens once."* This is distinct from the model download because it involves an actual inference call and can take several seconds on CPU-fallback devices. Must not be hidden under the download progress bar.
7. **First Chat** — pre-seeded conversation starter, greeting uses the user's name from step 3

---

## 8. Privacy & Consent Design

This is a core feature, not an afterthought.

### 8.1 Principles

| Principle | Implementation |
|-----------|---------------|
| **Local-only** | No network calls from the app. Zero telemetry. |
| **Transparent extraction** | Every stored attribute shows its `source_message` in the UI |
| **Reversible** | Any attribute can be deleted by the user instantly |
| **Blocklist-enforced** | `searchMemory` checks the person blocklist before returning any data |
| **Whitelist-only** | Notification listener only processes apps the user explicitly enables in Settings |
| **Always-visible memory disclosure** | Two chips below assistant messages: **"🧠 Based on inferred context"** when a memory-read tool fired, and **"💾 Saved to memory"** when `rememberFact` persisted a fact — both unconditional |

### 8.2 Person Blocklist (Opt-Out Model)

Orin uses an **opt-out** approach rather than per-person opt-in consent: the app collects memory from all notification sources by default, and the user maintains a **blocklist** of people they explicitly do not want tracked.

**How it works:**
- Every person node created from notifications appears in the **Memory → People** screen
- Any person can be added to the blocklist with a single tap ("Stop learning about this person")
- Blocklisted people are:
  - **Not ingested**: future notifications from them are silently dropped at the pipeline entry point
  - **Purged on block**: all existing attributes for that person are deleted immediately
  - **Excluded from retrieval**: the repository layer enforces this for all retrieval paths
- The blocklist is enforced in code at **two layers**:
  1. `OrinNotificationListener.onNotificationPosted()` — drops notification before ingestion
  2. **`MemoryRepository` data-access layer** — the `is_blocked` check lives inside the repository itself (not bolted onto individual methods), so **all** retrieval paths (`searchMemory`, `getPersonProfile`, any future tools) inherit the check automatically without requiring each call site to remember it

```kotlin
// MemoryRepository.kt — blocklist enforced at data layer
private fun requireNotBlocked(personId: Int) {
    val person = db.peopleDao().getById(personId)
    if (person.isBlocked) throw PersonBlockedException(personId)
}

fun searchMemory(query: String, personHint: String?): String {
    val person = resolvePerson(personHint)
    person?.let { requireNotBlocked(it.id) }   // ← single enforcement point
    // ... rest of retrieval
}

fun getPersonProfile(personName: String): String {
    val person = resolvePerson(personName) ?: return "Unknown person."
    requireNotBlocked(person.id)                // ← inherited automatically
    // ... rest of retrieval
}
```

```kotlin
// people table — blocklist flag (replaces consent_status)
CREATE TABLE people (
    ...
    is_blocked  INTEGER NOT NULL DEFAULT 0,  -- 1 = user has blocked this person
    blocked_at  INTEGER                       -- timestamp of block action
);
```

> **Replacing `consent_status`**: The previous `consent_status` field (opted_in / unconfirmed) is removed in favour of the simpler boolean `is_blocked`. This maps directly to the UI: people are tracked unless the user says otherwise — no confusing confirmation dialogs, just a clear "stop tracking" action.

**Blocklist UI** (in Memory Screen → Settings sub-section):
- List of all people Orin has learned about, with block/unblock toggle
- Search and filter by name or relation
- "Block All and Reset" nuclear option — clears entire memory graph
- Blocked people shown with a crossed-out icon in the People list (they remain visible so the user knows the block is in effect)

### 8.3 Data Retention

- Attributes older than **180 days** with `last_confirmed = null` are flagged for review in the Memory screen
- User can bulk-clear old data from settings
- Full memory wipe available in settings ("Reset Memory Graph")

---

## 9. Phase Roadmap

### Phase 1 — MVP (Current Scope)
- [x] LiteRT-LM engine with NPU/GPU/CPU fallback
- [x] Gemma 4 E2B/E4B model download + management
- [x] Function-calling orchestrator (ToolSet)
- [x] WhatsApp notification ingestion
- [x] Person-centric SQLite memory graph
- [x] Sliding window conversation memory
- [x] Dashboard (card history) + Chat UI + Memory editor
- [x] Onboarding flow (profile setup + blocklist + model download + backend probe)
- [x] Settings screen (model selection, notification toggles)
- [x] `rememberFact` for proactive chat-to-memory persistence (model-driven + explicit)
- [x] EmbeddingGemma integration for semantic similarity ranking over attributes

### Phase 2 — Enhanced Memory
- [ ] WhatsApp `.txt` chat export parser (populates `direction` field, enables sent-message/self-node attribution)
- [ ] Memory confidence decay + re-confirmation prompts
- [ ] Relationship graph visualization

### Phase 3 — Voice + Intelligence
- [ ] On-device STT (SpeechRecognizer) + TTS
- [ ] Scheduled daily summaries ("Here's what your contacts said today")
- [ ] Persona modes (Work / Personal)
- [ ] Memory export as encrypted JSON
- [ ] Widget for quick chat access

---

## 10. Open Questions & Risks

### R1 — Tool-Calling Reliability at E2B/E4B Scale ⚠️ HIGH

Function-calling is natively supported in the E2B/E4B models, but "supported" and "reliable enough to gate a core feature" are distinct claims. Tool-use benchmarks consistently show accuracy dropping sharply below ~7B parameters. At 2–4B effective parameters, expect real failure modes — not occasional flakiness.

**Three distinct failure types (each requires a different fix):**

| Failure Type | Description | Why It's Dangerous |
|---|---|---|
| **Silent skip** | Model answers from general knowledge instead of calling `searchMemory` | Fails quietly — user gets a generic answer with no error, no way to detect the miss |
| **Wrong tool** | Calls `clarify` when it should call `searchMemory`, or vice versa | Produces visible but wrong behaviour — easier to detect |
| **Malformed call** | Invokes the right tool but with garbled/empty args (e.g. `person: null` when "mom" was clearly in the query) | Tool returns nothing useful; model may hallucinate a response |

**Mitigation — Keyword Pre-Filter as Reliability Booster (not fallback):**

Do NOT treat the keyword pre-filter as a fallback that activates after model failure — silent skips (type 1) are undetectable after the fact. Instead, run the pre-filter as a **cheap first-pass gate before the model call**:

```
User message
    │
    ▼
[Keyword Pre-Filter]
  ├── Contains contact name / "mom" / "my sister" / "he" / "she" / "they" → 
  │       inject "personal_context_likely: true" hint into system prompt
  │       or pre-select tool = searchMemory before model call
  └── No personal markers → pass through to model tool selection unchanged
    │
    ▼
[Model Tool Call] — Gemma 4 with ToolSet
    │
    ▼
[Response]
```

This converts an unreliable fallback into a reliability booster on the primary path. Keep pure keyword-only routing (bypassing model tool selection entirely) as the true Plan C if testing shows E2B tool selection is bad enough to not trust.

**Eval Set — Build Before Writing Orchestrator Code:**
- Create a fixed set of **50–100 hand-written prompts** before implementing the orchestrator
- Categorise by type: clearly personal (`"what does my mom like"`), clearly general (`"what's the capital of France"`), ambiguous (`"does she like it here"`)
- Run the same eval after every system prompt change or model swap — regression signal, not vibes
- Log every tool decision during dogfooding: which tool, what args, was it correct? Failure distribution matters more than overall "felt off"

**E2B vs E4B Tool Accuracy:** Test both models against the same eval set separately. E2B may need the pre-filter as primary; E4B may not. This affects the RAM-based model selection in Q2 — model choice is a **capability-quality decision**, not just a device-capability decision.

---

### R2 — NPU Fragmentation ⚠️ HIGH

NPU support depends on both the chipset vendor's dispatch library (Qualcomm, Google Tensor, MediaTek all have separate integration paths in LiteRT) and the specific NPU generation. A 2-year-old mid-range Snapdragon and a current-gen Tensor are not interchangeable — different operator support means a model that runs fine on one can fail to initialize or silently fall back on the other.

**Updated Device Test Matrix (4 families, not 3):**

| Device Family | Backend Expected | Priority |
|---|---|---|
| Recent Pixel (Tensor G4+) | NPU primary | High |
| Snapdragon 8-series flagship | NPU or GPU | High |
| Mid-range Snapdragon / MediaTek | GPU primary | High |
| Budget device (≤4GB RAM) | CPU only | **Critical** — most likely to hit real users, slowest path, needs explicit UX |

> Budget-tier CPU-only is the path most likely to be hit by real users and the most likely to degrade UX. It needs explicit loading-state UX and user-facing response-time expectation-setting, not just "it technically works."

**Mid-Inference Failure:** NPU failures can occur at `Engine.create()` OR during first inference call. The `try/catch` in `InferenceEngineFactory` must be scoped to catch **both** — an NPU that initializes fine but throws on first real call needs the same fallback path.

```kotlin
for (backend in backends) {
    try {
        val config = EngineConfig(modelPath = modelPath, backend = backend)
        val engine = Engine.create(config)
        // Probe with a trivial inference call to catch mid-inference init failures
        engine.createConversation(ConversationConfig()).also { probe ->
            probe.addMessage(Role.USER, "hi")
            probe.generateResponse().first()  // throws here if NPU fails mid-inference
            probe.close()
        }
        Log.i("Orin", "Backend confirmed: ${backend::class.simpleName}")
        // Persist version-keyed cache — see Backend Caching section below
        preferencesRepository.saveBackendCache(
            BackendCache(
                backend = backend::class.simpleName!!,
                modelVersion = BuildConfig.MODEL_VERSION,   // e.g. "E2B-v1.2"
                runtimeVersion = BuildConfig.LITERTLM_VERSION,
                probePassed = true
            )
        )
        return engine
    } catch (e: Exception) {
        Log.w("Orin", "Backend ${backend::class.simpleName} failed: ${e.message}")
    }
}
```

**Backend Caching — Version-Keyed with Invalidation:**

The cache stores not just the backend name, but the model and runtime versions it was validated against:

```kotlin
data class BackendCache(
    val backend: String,           // "NPU" | "GPU" | "CPU"
    val modelVersion: String,      // e.g. "E2B-v1.2"
    val runtimeVersion: String,    // LiteRT-LM version string
    val probePassed: Boolean
)
```

On subsequent cold starts:
- If cached `modelVersion == current` AND `runtimeVersion == current` → skip probe, go straight to cached backend
- If either version has changed → invalidate cache, show **"Optimizing for your device..."** screen, run full NPU → GPU → CPU probe again

This prevents a device from being permanently stuck on CPU if a future LiteRT-LM update or model revision fixes NPU support for that chipset. The probe cost is paid once per version, not once forever.

---

### R3 — Two-Model Download on First Launch ⚠️ MEDIUM

Orin now ships **two models** that must both be present before the app is fully functional:

| Model | Purpose | Size (approx) |
|-------|---------|---------------|
| Gemma 4 E2B (INT4) | LLM inference — chat + tool calling | ~1.5 GB |
| Gemma 4 E4B (INT4) | LLM inference — chat + tool calling | ~2.8 GB |
| **EmbeddingGemma** | Semantic search over attributes table | **~0.6 GB** |

**Total first-launch download: ~2.1 GB (E2B) or ~3.4 GB (E4B) before the user can have a fully memory-aware conversation.**

**Mitigations:**

1. **Two-phase download with partial utility**: Download the **LLM (E2B/E4B) first** — once it's ready, surface the app in basic chat-only mode immediately so the user isn't staring at a loading screen. Download **EmbeddingGemma second** in the background. Memory-related tools (`searchMemory`, `getPersonProfile`) are disabled until EmbeddingGemma is available; the rest of the app is fully usable.

2. **Wi-Fi gate + resumable download**: Default to Wi-Fi-only download. Use **Android `DownloadManager`** for both model files — it handles HTTP range-based resume, retries, and background continuation across app kills for free. Do not use a raw OkHttp/Ktor stream, which would require re-implementing all of this. Show a clear size-estimate warning if the user attempts to download on mobile data.

3. **Staged progress UI**: The Model Download onboarding screen (§7.5 step 5) must show both downloads with individual progress bars — not a single aggregate bar — so the user understands what's been fetched and why it takes time.

4. **Pre-bundle consideration**: EmbeddingGemma at ~0.6 GB is small enough that it *could* ship inside the APK/AAB via Android's asset delivery (Play Asset Delivery fast-follow), eliminating that download entirely. Evaluate before release.

5. **Chat-without-memory fallback**: If the user dismisses or the download fails, basic chat (no memory tools) must still work with the LLM alone. Memory features degrade gracefully until EmbeddingGemma is available.

---

### Other Risks & Open Questions

| # | Question / Risk | Severity | Mitigation |
|---|-----------------|----------|------------|
| Q1 | ~~Separate small embedding model vs. reuse Gemma's embedding layer?~~ **RESOLVED** | — | **EmbeddingGemma** selected: Google's dedicated on-device embedding model, purpose-built to pair with Gemma for local RAG. ~308M params. Separate `.task` file download alongside the LLM. |
| R3 | **Two-model download on first launch** — E2B/E4B LLM + EmbeddingGemma means the user downloads two models before the app is useful | MEDIUM | See expanded R3 section above |
| R4 | **Extraction quality** — LLM attribute extraction from short messages may produce noisy data | MEDIUM | Use confidence threshold; only surface high-confidence facts to model |
| R5 | **NotificationListenerService revocation** — Android may revoke in battery saver | LOW | Re-check permission on app foreground; show non-intrusive reminder |
| R6 | **RAM contention** — running extraction while chat is active | MEDIUM | Queue extraction jobs; pause extraction during active chat inference |
| Q2 | E2B vs E4B default — device RAM or model quality decision? | UX + Quality decision | Auto-detect RAM AND run tool-calling eval; if E2B fails eval threshold, default to E4B even on RAM-eligible devices |
| Q3 | Which LiteRT-LM Gradle artifact coordinates to use? | Technical | Verify latest stable release from Google Maven before implementation |
| Q4 | **Stream/engine-side cancellation behaviour** — does cancelling the Kotlin `Flow` collector also stop the native LiteRT-LM engine from generating, or does it keep burning GPU/NPU silently? | Technical — **verify before implementing chat UI** | Check LiteRT-LM `Conversation`/`Engine` API for an explicit `cancel()`/`close()` call. Until confirmed safe: **block sending a new message while a previous generation is in flight** (disable input, show "still responding" state) rather than allowing interrupted or concurrent generations whose safety is unverified. UI-side cancellation (cancel the coroutine `Job` on navigation away) is straightforward; engine-side is not. |
| R9 | **OEM battery manager silently kills WorkManager** — MIUI, ColorOS, Samsung aggressive modes can prevent `setRequiresCharging` jobs from ever firing, meaning the extraction backlog never drains | MEDIUM | Onboarding requests battery-optimization exemption with plain-language framing; Settings exposes a manual "Sync now" button as a guaranteed fallback that triggers the Foreground Service directly, bypassing WorkManager |

---

*Document prepared by: Orin AI (Antigravity)*  
*Next step: Approved → proceed to task breakdown and implementation*
