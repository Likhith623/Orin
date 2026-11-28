# Updated Hybrid Triage Implementation Plan

Your critique is spot-on. If 80% of our traffic lands in the Gray Area and we default it to "Worthy", we have just built a very expensive bypass to Gemma that achieves nothing. Preserving the battery-safety property is paramount. 

We will implement the tri-lane architecture with dataset-derived references.

## 1. Reference Pre-computation (Zero Runtime Overhead)

We will not generate the 740 reference embeddings on the fly. 

- **Offline Processing:** I will write a quick local script to parse your `orin_triage_reference_phrases_v2.md` file, cleanly extract the `WORTHY`, `JUNK_SPAM`, `JUNK_CHITCHAT`, and `JUNK_GIBBERISH` lines into raw text lists.
- **On-Device First Launch (Caching):** The Android app will ship with these clean text lists in its `assets/bge/` folder. 
- On the very first run, `EmbeddingEngine.initialize()` will compute the 740 embeddings using the local ONNX model (taking ~3-4 seconds) and save the float arrays to a binary file `reference_embeddings.bin` in the app's internal cache. 
- Every subsequent run of the app will just load the binary float array into memory instantly (taking < 5 milliseconds), costing zero battery.

## 2. The Tri-Lane Architecture

We will change the `worthy` column in `RawMessageStagingEntity` from a Boolean to an Integer to support three states:
- `0` = **Discarded** (matched Junk > 0.70)
- `1` = **Confirmed Worthy** (matched Worthy > 0.65)
- `2` = **Gray Area** (did not match either)

### Lane 1: Confirmed Worthy (Nightly Batch)
The existing `ExtractionWorker` (which runs when the device is plugged in) will pull messages where `worthy = 1`. This preserves the fast, high-confidence extraction we designed.

### Lane 2: The Gray Area (Weekly / Capped Batch)
Messages marked `worthy = 2` will sit safely in the staging table. We will create a new WorkManager task called `GrayAreaExtractionWorker`.
- **Constraint:** Runs only when Charging AND Device is Idle (a stricter constraint than the nightly worker).
- **Trigger:** Runs periodically (e.g., every 3-5 days), or triggers immediately if the Gray Area staging table exceeds 300 messages.
- This ensures we never lose ambiguous memories, but we batch them efficiently and execute them on a slower, lower-priority track.

### Lane 3: Discarded (The Void)
Messages marked `worthy = 0` are instantly discarded at the triage step.

## Proposed Changes

1. Write a local script to extract the phrases from `documents/orin_triage_reference_phrases_v2.md` to `assets/bge/worthy.txt` and `assets/bge/junk.txt`.
2. Update `EmbeddingEngine.kt` to load from/save to a `.bin` cache on first launch.
3. Update `RawMessageStagingEntity` and `RawMessageStagingDao` to use `Int` instead of `Boolean` for the `worthy` flag, and write a Room Migration.
4. Update `EmbeddingTriageWorker.kt` to route messages into the 0, 1, or 2 lanes.
5. Create `GrayAreaExtractionWorker` and queue it in WorkManager alongside the nightly `ExtractionWorker`.

> [!NOTE]
> Does this structure perfectly align with your vision for the pipeline? If so, I'll execute it immediately.
