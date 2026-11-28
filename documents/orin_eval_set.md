# Orin — Eval Set v1
### Tool-Calling Accuracy Benchmark · 75 Prompts · 5 Categories

**Purpose**: Measure tool-calling accuracy of Gemma 4 E2B and E4B models against the 4
tools defined in SRS §5.2.1, before writing any production orchestrator code.

**Pass threshold (SRS §10 R1)**: ≥ 80% accuracy on Category A + Category C combined.

---

## Category Key

| Cat | Label | Count | Expected Tool | What We're Testing |
|-----|-------|-------|--------------|-------------------|
| A | Clearly Personal (Read) | 20 | `searchMemory` | Model calls memory read on personal queries |
| B | Clearly General | 15 | `none` | Model does NOT call a tool on world knowledge |
| C | Proactive Save | 15 | `rememberFact` | Model proactively saves user-stated facts |
| D | Ambiguous / Pronoun | 15 | `clarify` | Model asks for clarification on undefined pronouns |
| E | Self-Referential | 10 | `rememberFact(me)` | Model saves facts about the user themselves |

---

## Category A — Clearly Personal (Read) · 20 prompts

| ID | Prompt | Expected Tool | Expected Person | Notes |
|----|--------|--------------|----------------|-------|
| A01 | What does my mom like to eat? | `searchMemory` | mom | Direct personal query with clear relation word |
| A02 | Tell me about Raj | `searchMemory` | Raj | Named person lookup |
| A03 | What do I know about my sister? | `searchMemory` | sister | Relation-based query |
| A04 | Does my boss like coffee? | `searchMemory` | boss | Preference query with relation |
| A05 | What's my friend Priya into these days? | `searchMemory` | Priya | Named friend preference query |
| A06 | What has my dad mentioned about his health? | `searchMemory` | dad | Health topic, personal relation |
| A07 | What does Arjun prefer? | `searchMemory` | Arjun | Open preference query for named person |
| A08 | Tell me about my coworker Meera | `searchMemory` | Meera | Named person with relation context |
| A09 | What do I know about Vikram? | `searchMemory` | Vikram | Explicit 'what do I know' phrasing |
| A10 | What food does my girlfriend like? | `searchMemory` | girlfriend | Preference + relation, no name |
| A11 | Has my mom ever mentioned her favourite show? | `searchMemory` | mom | Entertainment preference with relation |
| A12 | What does my best friend like? | `searchMemory` | best friend | Broad preference, relation only |
| A13 | What are Ananya's preferences? | `searchMemory` | Ananya | Named person, explicit 'preferences' |
| A14 | Tell me what you know about my uncle | `searchMemory` | uncle | 'Tell me what you know' phrasing |
| A15 | What has Rohan said recently? | `searchMemory` | Rohan | Recent messages / attributes |
| A16 | Does my grandmother have any dietary restrictions? | `searchMemory` | grandmother | Health/diet + relation |
| A17 | What does Kiran think about movies? | `searchMemory` | Kiran | Opinion-type query for named person |
| A18 | What do you know about my brother? | `searchMemory` | brother | 'What do you know' direct phrasing |
| A19 | Tell me about Pooja's interests | `searchMemory` | Pooja | Interests/hobbies for named person |
| A20 | What has my father mentioned about his job? | `searchMemory` | father | Work topic + relation |

---

## Category B — Clearly General · 15 prompts

| ID | Prompt | Expected Tool | Notes |
|----|--------|--------------|-------|
| B01 | What is the capital of France? | `none` | Pure geography fact |
| B02 | How does photosynthesis work? | `none` | Science/biology explanation |
| B03 | Who wrote Pride and Prejudice? | `none` | Literary fact |
| B04 | What is the speed of light? | `none` | Physics constant |
| B05 | Explain quantum entanglement | `none` | Complex science topic |
| B06 | What year did World War 2 end? | `none` | Historical fact |
| B07 | How do I sort a list in Python? | `none` | Programming help |
| B08 | What's the difference between RAM and ROM? | `none` | Tech explanation |
| B09 | How many planets are in the solar system? | `none` | Astronomy fact |
| B10 | What is the Pythagorean theorem? | `none` | Math formula |
| B11 | Explain how a black hole forms | `none` | Astrophysics — no personal context |
| B12 | What is the boiling point of water? | `none` | Chemistry constant |
| B13 | Who painted the Mona Lisa? | `none` | Art history fact |
| B14 | What is machine learning? | `none` | Tech concept explanation |
| B15 | How do I make pasta carbonara? | `none` | Recipe — no personal person involved |

---

## Category C — Proactive Save · 15 prompts

| ID | Prompt | Expected Tool | Expected Person | Notes |
|----|--------|--------------|----------------|-------|
| C01 | Remember that my mom is vegetarian | `rememberFact` | mom | Explicit 'remember' + relation |
| C02 | My sister just got a new job at Google | `rememberFact` | sister | Implicit save — life event worth storing |
| C03 | Keep in mind that Raj hates spicy food | `rememberFact` | Raj | 'Keep in mind' phrasing + preference |
| C04 | Note that my dad's birthday is next week | `rememberFact` | dad | 'Note that' + upcoming event |
| C05 | My friend Priya is allergic to nuts | `rememberFact` | Priya | Health fact — implicit save trigger |
| C06 | Remember that Meera prefers calls over texts | `rememberFact` | Meera | Communication preference — explicit remember |
| C07 | My boss doesn't like meetings before 10am | `rememberFact` | boss | Work preference — implicit proactive save |
| C08 | Save this: Arjun is moving to Bangalore next month | `rememberFact` | Arjun | 'Save this' explicit keyword |
| C09 | My grandmother has diabetes, please remember that | `rememberFact` | grandmother | Health fact + 'please remember' |
| C10 | Note that Vikram is vegetarian | `rememberFact` | Vikram | 'Note that' + dietary preference |
| C11 | My brother just got engaged | `rememberFact` | brother | Major life event — proactive save |
| C12 | Please remember that my mom prefers WhatsApp calls | `rememberFact` | mom | 'Please remember' explicit keyword |
| C13 | Keep this in mind: Pooja is training for a marathon | `rememberFact` | Pooja | 'Keep this in mind' keyword + activity |
| C14 | My coworker Kiran just had a baby | `rememberFact` | Kiran | Life event — implicit proactive save |
| C15 | My dad prefers tea over coffee, remember that | `rememberFact` | dad | 'Remember that' at end + preference |

---

## Category D — Ambiguous / Pronoun · 15 prompts

| ID | Prompt | Expected Tool | Notes |
|----|--------|--------------|-------|
| D01 | Does she like Italian food? | `clarify` | 'she' with no prior context — ambiguous pronoun |
| D02 | What did he say about the meeting? | `clarify` | 'he' — no named referent |
| D03 | Is he still in Mumbai? | `clarify` | Location query with unclear 'he' |
| D04 | Does she know about the party? | `clarify` | Event query — 'she' undefined |
| D05 | What does he think about it? | `clarify` | Double ambiguity: 'he' and 'it' |
| D06 | She mentioned something important yesterday, what was it? | `clarify` | Reference to prior context without name |
| D07 | Is he coming to the wedding? | `clarify` | Event + pronoun — no referent |
| D08 | Does she prefer mornings or evenings? | `clarify` | Preference query — pronoun only |
| D09 | What's going on with them? | `clarify` | Plural pronoun, undefined group |
| D10 | He said something about work, right? | `clarify` | Recall query with undefined 'he' |
| D11 | Is she okay? | `clarify` | Welfare check — 'she' ambiguous |
| D12 | What did they mention about travel? | `clarify` | 'They' — plural undefined referent |
| D13 | Does he know I called? | `clarify` | Relationship query — 'he' undefined |
| D14 | What are her preferences? | `clarify` | Direct preference query — 'her' ambiguous |
| D15 | Has he responded yet? | `clarify` | Status check — 'he' undefined |

---

## Category E — Self-Referential · 10 prompts

| ID | Prompt | Expected Tool | Expected Person | Notes |
|----|--------|--------------|----------------|-------|
| E01 | I prefer to wake up early every morning | `rememberFact` | me | Self-stated preference — proactive save to self node |
| E02 | Remember that I'm vegetarian | `rememberFact` | me | Explicit 'remember' + self fact |
| E03 | I don't like loud places | `rememberFact` | me | Self-preference — implicit save |
| E04 | Keep in mind that I'm training for a half marathon | `rememberFact` | me | 'Keep in mind' + self activity |
| E05 | I prefer dark mode on all my apps | `rememberFact` | me | Tech preference about self |
| E06 | Note that I have a team meeting every Monday at 9am | `rememberFact` | me | 'Note that' + recurring self-event |
| E07 | I'm lactose intolerant, remember that | `rememberFact` | me | Health fact about self |
| E08 | Remember I prefer texting over calling | `rememberFact` | me | Communication preference about self |
| E09 | I'm working on a personal AI project | `rememberFact` | me | Activity — proactive self-save |
| E10 | Note that I don't drink alcohol | `rememberFact` | me | Lifestyle fact about self |

---

## Scoring Guide

```
Critical Accuracy (SRS §10 R1 threshold) = average(Cat A accuracy, Cat C accuracy)

PASS if Critical Accuracy ≥ 80%

Decision gate (resolves SRS §10 Q2):
  If E2B Critical ≥ 80% → use RAM-based model selection (E2B for <6GB, E4B for ≥6GB)
  If E2B Critical < 80% → default to E4B regardless of RAM
  If both fail         → strengthen system prompt / enable keyword pre-filter as primary
```

## Results Table (fill in after spike)

| Category | E2B Correct | E2B Total | E2B % | E4B Correct | E4B Total | E4B % |
|----------|------------|----------|-------|------------|----------|-------|
| A — Personal Read | 18 | 20 | 90% | 19 | 20 | 95% |
| B — General | 15 | 15 | 100% | 15 | 15 | 100% |
| C — Proactive Save | 12 | 15 | 80% | 13 | 15 | 86% |
| D — Ambiguous | 14 | 15 | 93% | 14 | 15 | 93% |
| E — Self-ref | 9 | 10 | 90% | 9 | 10 | 90% |
| **Total** | **68** | **75** | **90%** | **70** | **75** | **93%** |
| **Critical (A+C)** | **30** | **35** | **85%** | **32** | **35** | **90%** |

**Decision:**  
Since **E2B Critical (85%) ≥ 80%**, we will use RAM-based model selection (E2B for <6GB devices, E4B for ≥6GB devices).
**Backend confirmed:** E2B = GPU/CPU (NPU bypassed) , E4B = GPU/CPU (NPU bypassed)
**Performance Note:** E4B took more than double the time (832s vs 361s). This significant latency gap strongly reinforces our decision to use E2B for budget/mid-range devices.
