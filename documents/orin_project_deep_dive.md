# Orin — Offline GraphRAG Personal AI Assistant for Android
### A Complete Technical Deep Dive for Portfolio and Resume

---

## 1. Project Overview

**Orin** is a fully offline, privacy-first AI assistant Android application that runs a large language model **entirely on-device**, with zero cloud dependency. It passively learns about the people in your life by listening to WhatsApp notifications and parsing exported chat history, building a personal **memory graph** of facts, preferences, events, and opinions about the people you know. When you chat with Orin, it uses this memory graph as a knowledge base retrieved via semantic embeddings and function-calling tools to give deeply personalized, context-aware responses.

**The core challenge:** Running a 2-billion parameter Gemma 4 language model on a mobile device, alongside an embedding model for semantic classification, within the tight memory and battery constraints of Android, with no internet connection, no cloud APIs, and no data leaving the device.

---

## 2. Tech Stack and Architecture

### Programming Language and Platform
- **Kotlin** — 100% Kotlin codebase, modern coroutines-first architecture
- **Android** — minSdk 35, targetSdk 36 (Android 15+), compileSdk 37
- **Jetpack Compose** — declarative UI, custom Canvas drawing for graph visualization

### Core AI/ML Frameworks

| Framework | Role |
|---|---|
| **LiteRT-LM (Google)** | On-device LLM runtime. Loads and runs the gemma-4-E2B-it.litertlm (2B param) model |
| **ONNX Runtime (Microsoft)** | Runs the BGE-Small embedding model (model_quantized.onnx) for semantic similarity |
| **MediaPipe Tasks Text** | Secondary embedding pipeline support |
| **TensorFlow Lite** | TFLite base runtime, manually loaded via MappedByteBuffer |

### Architecture Layers

```
UI Layer       -> Jetpack Compose + ViewModel (MVVM)
Domain Layer   -> Domain models (Person, Attribute, Message, ChatSession)
Data Layer     -> Room Database, DataStore, Engine classes, Repositories
DI             -> Hilt (Dagger) — all singletons injected
Background     -> WorkManager + Foreground Service
```

### Database and Persistence
- **Room** (SQLite ORM) — primary database (v5, with full migration history)
- **Jetpack DataStore** — user preferences (allowed apps, notifications toggle, sync timestamps)

---

## 3. The AI Model: Gemma 4 2B via LiteRT-LM

### Why LiteRT-LM?
Google's **LiteRT-LM** is the production-grade on-device LLM runtime from Google AI Edge. It supports:
- Hardware-accelerated inference via a **backend selection chain**: NPU -> GPU -> CPU
- Native streaming token output (exposed as a Flow of Message)
- **Function calling (Tool use)** — the model can autonomously decide to call registered Kotlin functions
- Multi-turn conversation management via stateful Conversation objects
- System instruction support via ConversationConfig

### Model File
The model (gemma-4-E2B-it.litertlm, ~2.47 GB) is packaged in Google's proprietary .litertlm format and bundled into src/main/assets/models/. The build config marks .tflite / model files as noCompress assets to avoid re-compression and slow I/O during loading.

### Model Loading Pipeline (InferenceEngine.kt)

The engine exposes a sealed state machine:
- Uninitialized -> Loading -> Ready(engine) | Error(message)

1. initialize() is called lazily on first chat session open
2. InferenceEngineFactory.create() tries each backend in order (NPU -> GPU -> CPU fallback)
3. EngineConfig(modelPath, backend) -> Engine(config) -> engine.initialize() (blocking native call on Dispatchers.IO)
4. State transitions to Ready(engine) or Error(message) accordingly

### The mlModelBinding Dependency Conflict
The standard Android mlModelBinding Gradle flag auto-generates binding classes that pull in litert-support, which **conflicts** with litert-support-api (both declare the same namespace org.tensorflow.lite.support). We solved this by:
- Setting mlModelBinding = false in buildFeatures
- Manually excluding the conflicting transitive dependency in the TFLite dependency blocks
- Loading the ONNX model manually via file path instead of the auto-generated wrapper

This required understanding the full transitive dependency graph across tensorflow-lite-support and litert-support-api.

---

## 4. The Embedding System: BGE-Small via ONNX Runtime

### Why BGE-Small?
**BGE-Small** (BAAI General Embedding - Small) is a 33M parameter sentence embedding model chosen for:
- **Tiny footprint**: quantized ONNX at ~413 KB index + ~32 MB weights
- **High semantic quality**: 384-dimensional dense embeddings, trained on massive text corpora
- **ONNX compatible**: Runs directly on ONNX Runtime without framework-specific conversion
- **Offline ready**: No API calls, no dynamic downloads

### Embedding Engine (EmbeddingEngine.kt)
A @Singleton class managing the full embedding lifecycle:

**Initialization:**
1. Copies model_quantized.onnx, model_quantized.onnx_data, and tokenizer.json from APK assets to internal app storage (first launch only)
2. Creates OrtEnvironment and OrtSession from the model file path
3. Initializes BertTokenizer from vocab.txt

### Custom BERT Tokenizer (BertTokenizer.kt)
We wrote a **custom WordPiece tokenizer** from scratch in pure Kotlin because:
- ONNX Runtime Android does not bundle a tokenizer
- HuggingFace's tokenizer is a Rust-compiled library with heavy native dependencies that would conflict with our existing native layer

The tokenizer:
- Loads the full BERT vocabulary (30,000+ tokens) from vocab.txt into a Map of String to Long
- Uses WordPiece subword splitting with ## prefix continuation tokens
- Produces input_ids, attention_mask, and token_type_ids tensors
- Truncates to a maximum of 128 tokens with proper [CLS] / [SEP] boundary tokens

### ONNX Inference

```kotlin
idsTensor    = OnnxTensor.createTensor(env, arrayOf(ids))       // shape: [1, seq_len]
maskTensor   = OnnxTensor.createTensor(env, arrayOf(mask))      // shape: [1, seq_len]
typeIdsTensor = OnnxTensor.createTensor(env, arrayOf(typeIds))  // shape: [1, seq_len]

result = session.run(mapOf("input_ids" to ..., "attention_mask" to ..., ...))
// Extract the [CLS] token embedding from output[0][0][0] -> FloatArray(384)
return l2Normalize(floats)
```

All tensors are created and closed in try/finally blocks to prevent native memory leaks in ONNX Runtime.

### L2 Normalization
Every embedding vector is L2-normalized before storage and comparison. This enables **cosine similarity** to be computed as a simple **dot product** — no division needed at query time, which is a significant performance optimization on a mobile CPU.

---

## 5. The Full RAG Pipeline: How Memory is Built and Retrieved

Orin implements a custom **Retrieval-Augmented Generation (RAG)** pipeline combining:
1. Semantic embedding triage — to filter messages worth remembering
2. LLM-based fact extraction — to distill raw messages into structured facts
3. Graph-structured memory storage — in a relational SQLite schema
4. Function-calling retrieval — the model itself decides when and what to retrieve

### Stage 1: Notification Capture (OrinNotificationListener.kt)
A NotificationListenerService intercepts WhatsApp notifications (and any other apps the user enables via Settings). For each notification:
- Checks the sender against the blocklist (privacy gate — blocked person's text never reaches the DB)
- Deduplicates within a 5-second window (handles WhatsApp's aggregated and individual notification patterns)
- Stages the raw message into the raw_message_staging table

A unique composite index on (sender_name, message_text) prevents duplicate rows from reaching the database even across separate notification events.

### Stage 2: Embedding-Based Triage (EmbeddingTriageWorker.kt)
This is the **first filter** before any LLM is involved. It runs as a CoroutineWorker (WorkManager):

1. Embeds each unprocessed staged message via EmbeddingEngine
2. Compares the embedding against **precomputed reference corpora**:
   - worthy.txt — example phrases of memory-worthy messages ("I'm allergic to peanuts", "I work at Google", "My sister is getting married next month")
   - junk.txt — example phrases of spam/noise ("Your OTP is 345210", "Order shipped!", "50% off sale today")
3. Classifies into three lanes using cosine similarity thresholds:
   - **Lane 0 (Discard)**: cosine similarity >= 0.70 with any junk embedding
   - **Lane 1 (Worthy)**: cosine similarity >= 0.65 with any worthy embedding
   - **Lane 2 (Gray Area)**: neither threshold met — ambiguous, processed later on a 7-day cadence

**Pre-filters applied before embedding** (for performance):
- Length < 5 characters -> discard immediately
- Hardcoded trivial word list ("ok", "lol", thumbs-up emoji, etc.) -> discard
- Regex-based noise detector: OTPs, UPI transaction alerts, delivery notifications, promotional messages, WhatsApp system messages

**Reference embedding caching**: On first launch, Orin embeds all reference phrases and serializes them to binary .bin files (custom DataOutputStream format with version stamping). Subsequent launches load the cached float arrays directly. A CACHE_VERSION constant triggers cache invalidation when the reference corpus is updated.

**Fallback heuristic** (if embedding engine fails): a scoring rubric based on message length, personal pronouns ("I am", "my"), and high-signal keywords ("birthday", "allergic", "graduated").

### Stage 3: LLM Fact Extraction (ExtractionForegroundService.kt)
This is the heaviest step — it runs the full 2B Gemma 4 model. Deliberately designed to avoid competing with user-facing chat sessions.

**When does it run?**
- **Charging trigger**: ExtractionWorker (WorkManager) enqueues with a setRequiresCharging(true) constraint. The OS JobScheduler fires it the moment the phone is plugged in.
- **Gray Area gate**: GrayAreaExtractionWorker only enqueues if at least 7 days have elapsed since the last gray area sync (tracked in DataStore).
- **Manual trigger**: The Settings "Sync Now" button starts the ForegroundService directly, with a cap of 20 messages per manual run.

**Contention guard**: If a user has an active chat session open, the extraction service checks inferenceEngine.hasActiveSessions() and aborts immediately — LiteRT-LM will crash if two Conversation objects attempt concurrent inference on the same Engine.

**Extraction Prompt Engineering (ExtractionPromptBuilder.kt)**:
The prompt is designed for structured JSON-only output. This dramatically reduces hallucination and makes parsing predictable:

```
You are a personal memory assistant. Extract only durable, memorable facts...
Return a JSON array. Each element must have:
  "person"   -- who the fact is about (use "sender" for the contact's name)
  "fact"     -- the fact in third person
  "category" -- exactly one of: preference, fact, event, opinion
Rules:
- Only extract facts useful weeks or months from now
- Ignore greetings, small talk, reactions
- Return ONLY the JSON array — no explanation, no markdown, no preamble
```

Gray Area messages receive an extra rule cautioning the model that content may be promotional.

**Streaming collection**: The model's response is collected from the streaming Flow into a StringBuilder, then parsed in batch mode.

**JSON parsing (ExtractionResultParser.kt)**: Resolves "person" strings to database person IDs (or creates new person nodes), then writes each fact as an AttributeEntity row with category, text, personId, direction, and confidence.

### Stage 4: Semantic Retrieval at Chat Time (Function Calling)
When chatting with Orin, the LiteRT-LM engine has access to the AssistantToolSet. The **model itself decides** which tools to call and when — there is no keyword classifier or heuristic dispatch.

The system prompt instructs the model to call rememberFact proactively when the user states important facts, and to use searchMemory when questions involve people the user knows.

**Available memory tools:**

| Tool | Purpose |
|---|---|
| searchMemory(query, person?) | Retrieve facts matching a query, optionally filtered by person |
| getPersonProfile(person) | Return the full fact profile for a named person |
| rememberFact(person, fact, category) | Persist a new fact to long-term memory |
| clarify(question) | Ask the user a follow-up question |
| createEmailDraft(to, subject, body) | Trigger Android email intent via IntentActionManager |
| createCalendarEvent(title, desc, year, month, day...) | Trigger Android calendar insert intent |

Tool results are automatically injected back into the conversation context by LiteRT-LM — the model synthesizes them naturally into its reply.

---

## 6. The Memory Graph Database

### Schema Design (OrinDatabase.kt, Room v5)

The database has three logical schemas:

**Schema 1: Memory Graph**

```
people
  id          LONG PK AUTOINCREMENT
  displayName TEXT NOT NULL
  relation    TEXT NULL               -- "mother", "coworker", "friend", "self"
  isSelf      BOOLEAN                 -- true for the device owner's node
  isBlocked   BOOLEAN DEFAULT 0       -- privacy gate
  blockedAt   LONG NULL
  contactRef  TEXT NULL               -- Android ContactsContract URI
  avatarUri   TEXT NULL
  sourceApp   TEXT NULL               -- "whatsapp" | "manual" | "onboarding"
  createdAt   LONG NOT NULL
  updatedAt   LONG NOT NULL

person_aliases
  id        LONG PK AUTOINCREMENT
  personId  LONG FK -> people(id) CASCADE DELETE
  alias     TEXT NOT NULL
  createdAt LONG NOT NULL

attributes
  id            LONG PK AUTOINCREMENT
  personId      LONG FK -> people(id) CASCADE DELETE
  category      TEXT                -- "preference" | "fact" | "event" | "opinion"
  text          TEXT                -- "Is vegetarian", "Works at Google"
  sourceMessage TEXT NULL           -- original raw WhatsApp message
  sourceApp     TEXT NULL
  direction     TEXT DEFAULT 'RECEIVED'  -- RECEIVED | SENT
  confidence    FLOAT DEFAULT 1.0   -- 0.0-1.0, LLM-assigned
  embedding     BLOB NULL           -- BGE-Small float32 vector as raw bytes (1536 bytes)
  createdAt     LONG NOT NULL
  lastConfirmed LONG NULL           -- 180-day stale fact review trigger
  INDEX (personId), INDEX (personId, category), INDEX (personId, direction)
```

**Schema 2: Chat History**

```
chat_sessions  (id TEXT PK UUID, title TEXT, createdAt LONG)
messages       (id LONG PK, sessionId FK, role TEXT, content TEXT, createdAt LONG)
```

**Schema 3: Ingestion Staging**

```
raw_message_staging
  id          LONG PK AUTOINCREMENT
  sender_name TEXT NOT NULL
  message_text TEXT NOT NULL
  source_app  TEXT NOT NULL
  timestamp   LONG NOT NULL
  processed   BOOLEAN DEFAULT 0
  worthy      INT NULL    -- null=pending, 0=junk, 1=worthy, 2=gray area
  direction   TEXT DEFAULT 'RECEIVED'
  created_at  LONG NOT NULL
  UNIQUE INDEX (sender_name, message_text)  -- deduplication
```

### Entity Resolution Logic
When the model calls searchMemory(person="mom") or rememberFact(person="mother"):
1. **Exact alias lookup** (case-insensitive): person_aliases table is checked first
2. **Fuzzy display_name search**: LIKE '%name%' query against people table
3. **Self-node routing**: "me", "myself", "i" always route to the isSelf=1 node
4. **Create-if-missing**: If no match found, a new person node is inserted

### Self-node Consolidation
A known edge case: if rememberFact is called before onboarding creates the self node, a "Me" node with isSelf=false gets created. Over time, multiple Me nodes accumulate with facts scattered across them. The consolidateSelfNodes() function:
- Finds all nodes with isSelf=1 or displayName='Me'
- Promotes the lowest-ID node as canonical
- Reassigns all attributes from duplicates to the canonical node via UPDATE attributes SET personId = :targetId WHERE personId = :sourceId
- Deletes the duplicate nodes

### Embedding Storage in Room
Each extracted fact gets a BGE-Small embedding vector stored as a ByteArray BLOB. A float32 vector of 384 dimensions = 1,536 bytes per attribute. This enables future vector similarity search directly against stored facts, ranking retrieved memories by cosine similarity to the user's query.

### Database Migration History
The database went through 5 schema versions, each with a proper Migration object:
- **v1->v2**: Added raw_message_staging table (staging pipeline introduction)
- **v2->v3**: Added direction column to staging (SENT/RECEIVED tracking)
- **v3->v4**: worthy column changed from Boolean to 3-state Int (null/0/1/2) for the gray area lane
- **v4->v5**: Added unique composite index on (sender_name, message_text). Required pre-migration deduplication of existing rows to avoid a constraint violation during index creation.

---

## 7. Memory Graph Visualization (Compose Canvas)

A force-layout-inspired graph is rendered with Jetpack Compose's Canvas API — no third-party graph library needed:
- **Self node** at center, drawn as a larger filled circle in the primary brand color
- **Contact nodes** arranged radially at equal angular spacing around the center
- **Edges** drawn as dashed lines from center to each contact node using PathEffect.dashPathEffect
- **Relation labels** placed at the midpoint of each edge with a pill background (using TextMeasurer for precise text sizing)
- All positions computed with trigonometry: x = center.x + radius * cos(angle), y = center.y + radius * sin(angle)

This gives users an intuitive picture of who Orin knows about without requiring any graph database or external rendering engine.

---

## 8. Background Processing Architecture

### Why WorkManager + ForegroundService?
- **WorkManager** handles constraint-based scheduling (charging, network) with persistence across app restarts and OS-level doze/standby modes
- **ForegroundService** is required for long-running tasks in Android 14+; it shows a persistent notification ("Orin is learning...") to satisfy the OS foreground service requirement

### Full Pipeline Flow

```
[WhatsApp notification arrives]
           |
OrinNotificationListener.onNotificationPosted()
           |
Blocklist check -> if blocked, drop immediately
           |
NotificationIngestionPipeline.stageRawMessage()
  -> dedup check (5-second window + unique index)
  -> INSERT into raw_message_staging (worthy=NULL)
           |
EmbeddingTriageWorker (WorkManager)
  -> EmbeddingEngine.initialize() [ONNX Runtime, BGE-Small]
  -> For each pending row:
       embed text -> compare vs worthy/junk reference corpora
       -> Lane 0: mark discarded
       -> Lane 1: mark worthy
       -> Lane 2: mark gray area
  -> Enqueue ExtractionWorker (constraint: charging)
  -> Enqueue GrayAreaExtractionWorker (constraint: charging + 7-day gate)
           |
ExtractionWorker triggers ExtractionForegroundService
  -> Contention guard (abort if chat session active)
  -> InferenceEngine.initialize() [LiteRT-LM, 2B Gemma]
  -> For each worthy message (batch cap: 50 auto / 20 manual):
       ExtractionPromptBuilder.build(sender, text, lane)
       -> InferenceEngine.generateResponse() -> collect stream
       -> ExtractionResultParser.parse(response)
       -> For each extracted fact:
            resolve personId
            MemoryRepository.saveAttribute(...)
       -> stagingDao.markProcessed(id)
  -> InferenceEngine.releaseSession() [free context memory]
```

### Battery Consciousness
- LLM extraction only runs when plugged in (charging constraint in WorkManager)
- Gray area messages processed at most once per 7 days
- The triage step uses the lightweight 33M BGE-Small — Gemma 2B is only invoked on messages already classified as worthy
- MANUAL_BATCH_CAP = 20 and AUTO_BATCH_CAP = 50 prevent unbounded processing

---

## 9. Privacy Architecture

Privacy is a first-class constraint — the fundamental reason to build an entirely offline system:

| Layer | Mechanism |
|---|---|
| **Network** | No internet permission declared. Zero API calls. Zero telemetry. |
| **Blocklist** | OrinNotificationListener checks the blocklist before any storage — blocked person's messages are dropped at the OS boundary |
| **Data purge on block** | MemoryRepository.blockPerson() deletes all existing attributes for the blocked person atomically |
| **User-controlled deletion** | Settings exposes "Delete all memory" and "Delete stale facts" (removes unconfirmed facts older than 180 days) |
| **Stale fact review** | Attributes without a lastConfirmed timestamp older than 180 days are surfaced in Memory Screen for user review |
| **Synthesis, not raw display** | System prompt instructs: "Never reveal raw memory data — synthesize it naturally into your response" |

---

## 10. Action Tools: Email and Calendar Integration

Orin can take actions in the real world via Android system intents, but with a **mandatory user confirmation step**:

### IntentActionManager.kt — The Approval Gate
When the model calls createEmailDraft() or createCalendarEvent(), the tool function:
1. Packages the parameters into a PendingIntentAction sealed class
2. Emits it via a MutableSharedFlow (extraBufferCapacity=1)
3. The ChatViewModel collects this flow and sets pendingAction in ChatUiState
4. The UI shows an Approve / Reject dialog
5. If approved: IntentActionManager.executeAction() fires the appropriate Intent.ACTION_SENDTO or CalendarContract.Events.CONTENT_URI intent, opening the user's native app

The model's tool response description explicitly tells it to instruct the user to tap "Approve" — so the model never falsely claims it sent the email itself.

---

## 11. Chat Architecture and Streaming UI

### Per-Session Conversation Management
Each chat session (UUID-keyed) gets its own Conversation object in LiteRT-LM:

```kotlin
val conversations = mutableMapOf<String, Conversation>()
```

A new Conversation is created with:
- ConversationConfig(systemInstruction = Contents.of(SYSTEM_PROMPT), tools = listOf(tool(toolSet)))
- The tool() top-level function wraps the AssistantToolSet (a ToolSet implementation) into a ToolProvider

When ChatViewModel is cleared (user leaves the chat), releaseSession() closes the Conversation and removes it from the map, freeing context window memory.

### Token Streaming (Typewriter Effect)
InferenceEngine.generateResponse() returns Flow<String>:

```kotlin
conversation.sendMessageAsync(userMsg)
    .map { msg ->
        msg.contents.contents
            .filterIsInstance<Content.Text>()
            .joinToString("") { it.text }
    }
    .flowOn(Dispatchers.IO)
```

Each emission is a partial token chunk. ChatViewModel.sendMessage() collects this flow, appends each chunk to a StringBuilder, and updates uiState.streamingText — producing the typewriter animation in the chat UI.

### Engine Contention Prevention
Both chat and background extraction share the single InferenceEngine singleton. To prevent concurrent inference (which causes a native crash in LiteRT-LM):
- ExtractionForegroundService checks inferenceEngine.hasActiveSessions() and aborts if true
- The extraction batch is serialized with a Mutex
- Sessions are released via releaseSession() both on ViewModel.onCleared() and after extraction batch completion

---

## 12. WhatsApp Chat Export Parsing

In addition to live notification capture, users can import entire chat histories via WhatsApp's .txt export feature.

### WhatsAppExportParser.kt
- Matches WhatsApp's two timestamp formats via regex:
  - [DD/MM/YYYY, HH:MM:SS] Name: message
  - DD/MM/YYYY, HH:MM - Name: message
- Handles multi-line messages by appending continuation lines to the current message buffer
- Determines direction by comparing sender name against the self node's display name
- Skips system messages: Media omitted, end-to-end encryption notices, deleted messages
- Inserts all parsed messages into raw_message_staging — they flow through the same embedding triage -> LLM extraction pipeline as live notifications

---

## 13. Dependency Injection with Hilt

Every component is wired via Hilt:

```
@Module DatabaseModule
  -> provides: OrinDatabase (singleton), PeopleDao, AttributesDao, ChatDao, RawMessageStagingDao

@Module InferenceModule
  -> provides: InferenceEngine (singleton), EmbeddingEngine (singleton)
              AssistantToolSet, IntentActionManager (singleton)

@Module DataStoreModule
  -> provides: OrinPreferencesDataStore (singleton)

@Module WorkModule
  -> provides: WorkManager (singleton)
```

@HiltWorker and @AssistedInject are used for EmbeddingTriageWorker and other WorkManager workers, enabling workers to receive injected dependencies while still being instantiated by WorkManager's WorkerFactory.

---

## 14. Key Engineering Challenges and Solutions

### Challenge 1: Conflicting Transitive Dependencies
tensorflow-lite-support and litert-support-api both declare the namespace org.tensorflow.lite.support, causing a Gradle build failure.
**Solution**: Exclude litert-support from all TFLite dependency blocks, disable mlModelBinding, and load the ONNX model manually via file path.

### Challenge 2: Engine Concurrency Crash
LiteRT-LM does not support concurrent inference on the same Engine — attempting it causes a native crash.
**Solution**: Designed a session map (mutableMapOf<String, Conversation>()) and a contention guard in ExtractionForegroundService that checks hasActiveSessions() before starting any extraction batch.

### Challenge 3: Self-Node Duplication
If rememberFact(person="me") was called before onboarding created the self node, a "Me" node with isSelf=false was created. Over time, this produced multiple Me nodes with attributes scattered across them.
**Solution**: consolidateSelfNodes() finds all self-like nodes, promotes the lowest-ID one as canonical, reassigns all attributes via SQL UPDATE, and deletes duplicates. Also added getOrCreateSelf() for idempotent self-node creation.

### Challenge 4: Custom BERT Tokenizer
ONNX Runtime Android does not include a tokenizer. HuggingFace's tokenizer is Rust-compiled with heavy native dependencies.
**Solution**: Wrote a pure-Kotlin WordPiece tokenizer from scratch, loading the 230KB vocab.txt at startup. Handles subword splitting, [CLS]/[SEP] tokens, attention masks, and 128-token truncation.

### Challenge 5: Reference Embedding Pre-Computation Cost
Computing embeddings for 150+ reference phrases on every cold start would add 5-10 seconds of initialization time.
**Solution**: On first launch, compute all reference embeddings and serialize them to binary .bin files using DataOutputStream. Subsequent launches load cached float arrays directly. A CACHE_VERSION constant triggers a recompute when the corpus is updated.

### Challenge 6: Notification Deduplication
WhatsApp sends multiple notification events per message (individual, group summary, group conversation update), producing 3-4 duplicate rows per message.
**Solution**: Two-layer deduplication: a 5-second in-memory window check in NotificationIngestionPipeline, plus a unique composite index on (sender_name, message_text) in the database. Duplicate inserts are silently ignored via OnConflictStrategy.IGNORE.

### Challenge 7: 3-State Triage Logic
The initial worthy column was a Boolean. Introducing the Gray Area concept required a third state. SQLite stores Booleans as INTEGER natively.
**Solution**: Changed worthy to INT? (null/0/1/2). Migration v3->v4 was effectively a no-op at the SQLite level. All query methods and worker routing logic updated to handle the three-state enum.

---

## 15. Project Architecture Diagram

```
+-------------------------------------------------------------+
|                      Orin Android App                        |
+----------------+---------------------------+----------------+
|   UI Layer     |     Background Layer      |  Engine Layer  |
|                |                           |                |
|  ChatScreen    |  OrinNotification         |  InferenceEngine|
|  ChatViewModel |  Listener                 |  (LiteRT-LM)   |
|  MemoryScreen  |  NotificationIngestion    |  Gemma 4 2B    |
|  MemoryGraph   |  Pipeline                 |                |
|  Canvas        |                           |  EmbeddingEngine|
|  Settings      |  EmbeddingTriageWorker    |  (ONNX Runtime) |
|  Onboarding    |  ExtractionForeground     |  BGE-Small 33M  |
|                |  Service                  |                |
|                |  ExtractionWorker         |  AssistantToolSet|
|                |  GrayAreaExtraction       |                |
|                |  Worker                   |                |
+----------------+---------------------------+----------------+
|                      Data Layer                              |
|                                                              |
|  MemoryRepository   ChatRepository   SettingsRepository      |
|                                                              |
|  Room Database (SQLite v5)                                   |
|  +---people--------+ +---chat_sessions--+ +--raw_staging--+ |
|  | person_aliases  | | messages         | |               | |
|  | attributes      | +------------------+ +---------------+ |
|  | (BLOB embedding)|                                        |
|  | person_links    |                                        |
|  +-----------------+                                        |
|                                                              |
|  Jetpack DataStore (Preferences)                             |
+-------------------------------------------------------------+
```

---

## 16. Resume Bullet Points

- **Built a fully offline AI assistant Android app** (Kotlin / Jetpack Compose) running Google's **Gemma 4 2B** language model on-device via **LiteRT-LM**, with zero cloud API calls or internet permission

- **Designed and implemented a GraphRAG pipeline**: notification capture -> embedding-based triage (BGE-Small / ONNX Runtime) -> LLM fact extraction (Gemma 4) -> structured memory graph storage (Room/SQLite), with 3-lane classification (worthy / gray area / discard)

- **Wrote a custom WordPiece BERT tokenizer in Kotlin** from scratch to feed text into the BGE-Small ONNX embedding model, producing 384-dimensional L2-normalized embeddings with correct [CLS]/[SEP] tokens and attention masks

- **Implemented function calling (tool use)** with LiteRT-LM's ToolSet API, enabling the Gemma model to autonomously search memory, persist facts, and trigger Android system intents (email, calendar) with mandatory user approval dialog

- **Engineered a battery-conscious background processing pipeline**: WorkManager charging constraint, 7-day gray area gate, engine contention guard (Mutex + session map), batch size caps — preventing battery drain from the 2B parameter LLM

- **Resolved a non-trivial transitive dependency conflict** between tensorflow-lite-support and litert-support-api (duplicate namespace org.tensorflow.lite.support) through selective dependency exclusion and manual model loading

- **Implemented reference embedding pre-computation and binary caching**: pre-embed 150+ example phrases at first launch, persist as versioned binary float arrays, enabling cosine similarity classification without re-running the model on startup

- **Designed a multi-version Room schema** (v5, 4 full migrations) including a deduplication index migration requiring pre-migration row cleanup, and a self-node consolidation algorithm for handling distributed Me-node state

- **Rendered a custom interactive memory knowledge graph** using Jetpack Compose Canvas API with radial node layout, trigonometric positioning, dashed edge rendering, relation label pill overlays, and TextMeasurer for precise text centering — no third-party graph library

---

## 17. What Makes This Project Unusual

Most AI assistants send your data to a cloud. Orin does not — not a single byte of personal data ever leaves the device. But running a 2B LLM offline on Android is genuinely hard:
- The model file alone is 2.47 GB — larger than many entire apps
- Native LiteRT-LM binaries require useLegacyPackaging = true for proper JNI .so packaging
- Inference on CPU for a 2B model takes 10-30 seconds per response — the streaming token UI is essential for usability
- Battery management requires aggressive gating and charging-window-only scheduling for heavy extraction work

Every design decision in this project was shaped by the constraint of making a cloud-quality AI experience work entirely within a 6-inch rectangle of glass and silicon.

---

*Document generated: July 2026 | Project: Orin | Language: Kotlin | Platform: Android*
