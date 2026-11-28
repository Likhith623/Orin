package com.orin.app.notification

/**
 * Builds the structured extraction prompt sent to Gemma 4 (2B) via LiteRT-LM.
 *
 * The model is asked to return a JSON array of facts. Using a strict
 * JSON-only output format dramatically reduces hallucination and makes
 * parsing predictable.
 */
object ExtractionPromptBuilder {

    /**
     * Builds a fact-extraction prompt for a single WhatsApp message.
     *
     * @param senderName   Display name of the person who sent the message.
     * @param messageText  Raw message text.
     * @return             Prompt string ready to send to the LLM.
     */
    fun build(senderName: String, messageText: String, lane: Int): String {
        val extraRule = if (lane == 2) {
            "\n- WARNING: This message may be automated, promotional, or a broadcast. ONLY extract facts if they are distinctly personal and relevant. IGNORE all marketing material, OTPs, promotional offers, and system notifications."
        } else {
            ""
        }
        
        return """
You are a personal memory assistant. Extract only durable, memorable facts from this WhatsApp message.

Sender name: $senderName
Message: "$messageText"

Return a JSON array. Each element must have exactly these fields:
  "person"   – who the fact is about. Use "sender" for $senderName, or the name of a third party mentioned.
  "fact"     – the fact in third person (e.g. "Prefers chai over coffee", "Has a sister named Priya").
  "category" – exactly one of: preference, fact, event, opinion

Rules:
- As a secondary check, evaluate if the extracted facts are truly worthy of long-term memory. Filter out useless facts, one-off information, or spam.
- Only extract facts that would still be useful to know weeks or months from now.
- Ignore greetings, acknowledgements, small talk, and reactions.$extraRule
- Return an empty array [] if there are no memorable facts or if they are not worthy of long-term memory.
- Return ONLY the JSON array — no explanation, no markdown, no preamble.

Example output:
[{"person":"sender","fact":"Has a sister named Priya","category":"fact"},{"person":"Priya","fact":"Getting married in December 2025","category":"event"}]
""".trimIndent()
    }
}
