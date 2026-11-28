# Orin: Your Private, Offline Personal AI Assistant

**Orin** is an intelligent, completely offline AI assistant for Android designed to be your personal memory bank. Orin passively learns about the people in your life by observing your notifications and chat history, building a structured "knowledge graph" of your relationships, preferences, events, and facts. When you chat with Orin, it uses this deeply personalized memory to give you context-aware responses—without a single byte of your data ever leaving your device.

## The Idea: A Cloud-Free Second Brain
Most AI assistants live in the cloud. To get personalized help, you have to hand over your most private conversations and data to big tech companies. 

**We built Orin to prove that you don't have to compromise privacy for intelligence.**

By leveraging state-of-the-art on-device machine learning (specifically, Google's Gemma 4 running locally on your phone), Orin acts as a "second brain" that lives entirely in your pocket. It remembers that your mom is allergic to peanuts, that your best friend is moving to Seattle next month, and that you have a meeting on Tuesday—and it does so without requiring an internet connection.

## How It Works

Orin isn't just a chatbot; it's an end-to-end agentic memory pipeline optimized for mobile constraints.

1. **Passive Learning:** Orin securely listens to your WhatsApp notifications (if you grant permission) and can ingest exported chat histories.
2. **Semantic Triage (The Filter):** Not every message is important. Orin uses a tiny, hyper-efficient embedding model (`BGE-Small` via ONNX Runtime) to instantly filter out spam, OTPs, and small talk, saving battery life.
3. **Fact Extraction (The Brain):** When your phone is plugged in and charging, Orin quietly spins up the massive **Gemma 4 (2 Billion parameter)** language model. It analyzes the "worthy" messages and extracts structured facts, preferences, and events.
4. **The Knowledge Graph (The Memory):** These facts are stored in a local SQLite database, organized around the people in your life. Orin maps out who is who and what matters to them.
5. **Agentic Chat (The Assistant):** When you open the app to chat, Orin uses **LLM function-calling**. It autonomously decides when to search its memory, when to look up a person's profile, or when to ask you for permission to draft an email or schedule a calendar event.

## Key Features

*   **100% Offline & Private:** Zero cloud APIs. No internet permission required. Your data never leaves the device.
*   **On-Device LLM:** Powered by a quantized Google Gemma 4 2B model running via LiteRT-LM, featuring hardware acceleration (NPU/GPU/CPU).
*   **Memory Graph Visualization:** A beautiful, interactive force-directed graph (built from scratch in Jetpack Compose) lets you visualize Orin's understanding of your social circle.
*   **Battery-Conscious Design:** Heavy AI workloads are strictly gated. The 2B parameter extraction model only runs when your phone is charging, while a lightweight 33M parameter model handles real-time filtering.
*   **Action-Oriented:** Orin doesn't just talk; it can draft emails and create calendar events using Android system intents (always asking for your explicit approval first).

## Technical Highlights for Developers

Building an offline AI assistant required solving severe mobile constraints:
*   **Custom Tokenizer:** We built a pure-Kotlin WordPiece BERT tokenizer from scratch to feed text into the embedding model because native C++ libraries were too heavy.
*   **Dual-Store Architecture:** Combines a traditional relational database (Room/SQLite) for chat history with a semantic vector store (BLOB-stored 384-dimensional embeddings) for intelligent retrieval.
*   **Engine Contention Management:** A robust background processing architecture using WorkManager, Mutexes, and foreground services to prevent native crashes when sharing the LLM engine between background learning and foreground chatting.

## Getting Started

*(Note: Because this app bundles a 2.47GB language model, the initial build and installation will take some time and require significant storage space on your device or emulator.)*

1. Clone the repository.
2. Ensure you have the `gemma-4-E2B-it.litertlm` model file and `model_quantized.onnx` embedding model placed in the `app/src/main/assets/models/` directory.
3. Build and run using Android Studio (Target SDK 36+).

## Privacy Promise
Orin is built on the fundamental belief that your personal communications are yours alone. The blocklist feature ensures that messages from blocked contacts are dropped at the OS boundary, and the app includes a 1-tap "Delete All Memory" kill switch.
