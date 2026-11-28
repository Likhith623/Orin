# Tri-Lane Triage Architecture

## Overview
The Orin ingestion pipeline operates under strict battery and processing constraints. A typical user receives hundreds of WhatsApp notifications daily, but over 80% of these are conversational filler, automated alerts, or noise that holds no long-term memory value.

Waking up the 2B-parameter Gemma LLM to evaluate every single message would obliterate the device's battery. To solve this, Orin employs a **Tri-Lane Triage Architecture** using a highly optimized, hardware-accelerated 300M ONNX embedding model (`bge-small`) to act as a pre-filter. 

This architecture guarantees that the heavy LLM only processes high-confidence memory candidates (Lane 1) on a nightly basis, while deferring ambiguous "Gray Area" messages (Lane 2) to a much slower, deeply-constrained weekly schedule, and instantly dropping obvious spam (Lane 0).

---

## 1. Reference Pre-Computation (Zero Runtime Overhead)

To classify incoming messages without relying on fragile heuristic keywords, Orin uses semantic similarity against a curated dataset.

### The Dataset
The dataset consists of two lists stored in the app's `assets/bge` folder:
- **Worthy References (400 phrases):** "My birthday is on...", "I am allergic to...", "My new address is..."
- **Junk References (233 phrases):** "ok", "thanks", "👍", "Here is your OTP..."

### First-Launch Caching
Computing 633 embeddings every time the triage worker runs would be inefficient. Instead, Orin uses a **First-Launch Pre-computation** strategy:
1. On the very first app launch (or after a model update), `EmbeddingEngine.kt` loads the ONNX model.
2. It embeds all 633 reference phrases.
3. It saves the resulting FloatArrays into binary files (`worthy_embeddings_v1.bin` and `junk_embeddings_v1.bin`) in the internal cache directory.

**Benefit:** On every subsequent run, the engine loads these binary arrays into memory in ~2 milliseconds. The heavy lifting is done exactly once. A `CACHE_VERSION` lock ensures that if the ONNX model is ever swapped, the cache is automatically rebuilt to prevent version-skew drift.

---

## 2. The Triage Logic & Thresholds

When a new WhatsApp message arrives, it is saved into `raw_message_staging`. Periodically, `EmbeddingTriageWorker` wakes up, embeds the new message into a vector, and compares it (using cosine similarity) against the pre-loaded 633 references in memory.

The message is routed into one of three distinct lanes based on exact thresholds:

### Lane 0: Discarded (The Void)
- **Threshold:** Max similarity to any Junk phrase **> 0.70**
- **Action:** The `worthy` flag is set to `0` (or the message is deleted).
- **Rationale:** If a message is highly similar to "ok thanks" or "OTP", it is safely dropped. No further processing will ever occur.

### Lane 1: Confirmed Worthy (Fast Track)
- **Threshold:** Max similarity to any Worthy phrase **> 0.65**
- **Action:** The `worthy` flag is set to `1`.
- **Rationale:** The message clearly contains semantic facts (e.g., "I just moved to London"). It is fast-tracked for extraction.

### Lane 2: The Gray Area (Safe House)
- **Threshold:** Falls between the two bounds (Junk <= 0.70 AND Worthy <= 0.65).
- **Action:** The `worthy` flag is set to `2`.
- **Rationale:** The message is ambiguous (e.g., "Yeah let's catch up tomorrow"). We do not discard it to avoid data loss, but we refuse to let it trigger the heavy LLM on the fast track. 

---

## 3. The Extraction Workers

Messages in Lane 1 and Lane 2 are processed by two completely distinct WorkManager profiles to strictly guard device resources.

### `ExtractionWorker` (Lane 1)
- **Target:** Pulls messages where `worthy = 1`.
- **Cadence:** Runs periodically every **1 hour**.
- **Constraint:** `setRequiresCharging(true)`.
- **Behavior:** Ensures high-confidence facts are parsed by Gemma relatively quickly (by the next time the user plugs in their phone), keeping Orin's memory up to date for immediate conversations.

### `GrayAreaExtractionWorker` (Lane 2)
- **Target:** Pulls messages where `worthy = 2`.
- **Cadence:** Runs periodically every **7 days**.
- **Constraint:** `setRequiresCharging(true)` AND `setRequiresDeviceIdle(true)`.
- **Behavior:** Severely throttles the processing of ambiguous messages. It guarantees they are only evaluated when the phone is plugged in, fully charged, and completely unused (e.g., 3:00 AM on a Sunday). This acts as a strict firewall, preventing Orin from draining battery to parse conversational filler.

---

## 4. Safety Guardrails

Both extraction workers share critical safety mechanisms to protect the engine:
- **Engine Contention Check:** Before either worker starts, it calls `inferenceEngine.hasActiveSessions()`. If the user is currently chatting with Orin (which occupies the 2B model), the background worker immediately yields and aborts the extraction. This ensures a background batch process will never kill or lag an active UI chat session. 
- **Concurrency Guard (Mutex):** If multiple intents are fired simultaneously (e.g. Lane 1 and Lane 2 triggered manually), `ExtractionForegroundService` uses a Kotlin `Mutex` to sequentially queue the processing. Without this, concurrent threads feeding into the LiteRT C++ LLM engine would cause a `SIGSEGV` native memory fault. 
- **Graceful Shutdown:** The foreground service correctly halts itself using `stopSelf(startId)`, ensuring that it does not prematurely kill active extraction tasks when multiple overlapping intents are received.

## 5. Blocklist Enforcement
Before any of this triage occurs, the `NotificationIngestionPipeline` queries `PeopleDao.isContactBlocked(senderName)`. If a sender is blocked by the user, their messages are silently dropped before they even reach the staging database, bypassing the triage and extraction pipeline entirely.
