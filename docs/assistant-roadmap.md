# Assistant roadmap — from position research to an app-wide copilot

A phased plan to grow the Uncava Assistant from a company-finding chat inside one position into an assistant that
helps across the product — opening positions, finding executives, answering anything about a candidate, searching
notes and tasks, and making confirmed changes — while getting faster, keeping long chats healthy through compaction,
and staying ready for a change of model.

Every phase ships on its own, behind a switch that is off until its exit criteria are met, with additive migrations
only. Turning a switch off returns the product to the phase before it.

Related: [assistant-tools.md](assistant-tools.md) (how the assistant works today), [mcp.md](mcp.md) (the MCP server),
[public-api.md](public-api.md) (capabilities), [llm-guardrails.md](llm-guardrails.md),
[ai-production-readiness.md](ai-production-readiness.md), epic #421, #842 (one tool layer), #524 (fewer rounds,
streamed text), #429 (chat-safe guard), #430 (budget), #455 (retry and observability), #1325 (second provider).

---

## 1. Summary

| Phase | What the consultant gets | Switch | Data | Size |
|---|---|---|---|---|
| **0. Measure and fence** | Thumbs up/down on answers (API now, buttons with their mockup); nothing else visible | `ASSISTANT_ENABLED` (deployment); the workspace switch with #1088 | turn: `rounds`, `context_tokens`, `peak_context_tokens`, `cached_tokens`, `feedback`, `feedback_reason`, `feedback_at` | S |
| **1. Fast and stoppable** | The answer types itself out as it is written; a **Stop** button; company searches about a round shorter | `ASSISTANT_STREAMING` | thread: `stop_requested_at`; turn: `ttft_ms` | M |
| **2. Long chats that never forget silently** | A context meter, a warning before older messages are summarised, **Compact now**, **New chat from summary** | `ASSISTANT_COMPACTION` | thread: `summary`, `summary_through`, `state` | M |
| **3. One tool layer, reads everywhere** | Ask about any executive, the position's state, tasks, documents, columns — inside the position | `ASSISTANT_READS_V2` | none | L |
| **4. Everywhere in the app** | The assistant on every staff page and on **Ctrl/⌘-K**, aware of the page, with `@` mentions and record chips | `ASSISTANT_APP_WIDE` | thread: `project_id` nullable, `surface` | M |
| **5. Act, with confirmation** | "Open a CFO position for Aldar", "add a task for Omar", "tag these three" — drafted, confirmed, undoable | `ASSISTANT_WRITES_ENABLED` + workspace switch | turn: `undo_until` | L |
| **6. Smart and personal** | Notes and meeting search, saved preferences, multi-step plans that run in the background | per feature | memory, embeddings, turn events | L |
| **7. Model freedom** (continuous) | Nothing visible; any phase's model can change behind an eval gate | prompt registry | none | — |

Order matters for 0 → 1 → 2 (each needs the measurements of the one before). Phase 3 can run in parallel with 1–2.
Phase 4 needs 3. Phase 5 needs 3 (and is far better with 4). Phase 6 needs 2 and 5.

**Start with** Phase 0 and Phase 3's behaviour-neutral toolkit refactor (#842) side by side: neither changes what a
consultant sees, and every later phase stands on one or the other. Phase 1's streaming spike can start in the same
sprint.

---

## 2. Where the assistant stands today

Read from the code on this branch; numbers from `docs/eval/assistant-eval.md` (2026-10-08 run).

**Shape**

- **One position only.** `POST /api/v1/projects/{projectId}/assistant/ask`, opened from Strategy's **AI Research**
  button (`StrategyPage.tsx`), docked by `AppShell`. Threads are per user and per position (`app_lm_assistant_thread`).
- **One agent, one model.** `AssistantAgent` → `AssistantModelCall.ask`: Spring AI 2.0.2 `ChatClient`, its
  `ToolCallingAdvisor` with `ParallelToolCalls`, each round behind `AssistantRounds` (12s patience, 3 attempts, 150s
  answer deadline). Model `gemini-3.5-flash-lite`, temperature 0.2, thinking budget 512 (sent as a thinking level).
- **Playbooks.** Six `SKILL.md` playbooks loaded on demand through the `Skill` tool (`AssistantSkills`, over
  `spring-ai-agent-utils` 0.13.0), plus `AskUserQuestionTool` for one to four multiple-choice questions.
- **Tools (~20).** Company discovery over the universe and Bright Data, the brief, mapped executives (an allowlisted
  dossier: no contacts, pay, notes, nationality or gender), company details, a mandate stage, the company card;
  behind `ASSISTANT_WRITES_ENABLED` (off everywhere) three change proposals and handoff links.
- **Writes are proposals.** `ProposedChange` on the turn → the person confirms → `AssistantChangeService` runs each
  through the public API's `@Capability` as `CallerVia.ASSISTANT`, so `CapabilityGate` re-checks live access. Only
  three of the ~15 write capabilities are wired. The panel already draws the changes card
  (`AssistantChangesCard.tsx`, mockup `turnState=changes`).

**Speed**

- Finding companies took **10–33 s** per answer in the last eval; follow-ups **3.5–7 s**.
- A find-companies answer is four model rounds: load the playbook → search and look names up (in parallel) →
  `proposeCompanies` → write the answer. Every round re-sends the system prompt and every tool schema.
- The SSE stream carries `started`, `step`, `proposal`, then `done`/`failed`. **The answer text is not streamed**: it
  arrives whole with `done` (`.call()`, not `.stream()`). There is no Stop: `assistantApi.ask` says "Not
  cancellable", and a closed tab is still billed.

**Memory**

- The model reads the **last 12 question/answer pairs** (`ASSISTANT_HISTORY_WINDOW`), counted in turns, not tokens.
  The 13th question back is dropped without a word — neither the model nor the consultant knows.
- Earlier tool results are never replayed; an earlier answer carries its card as a `<suggested_companies>` block
  (`CardMemory`: the newest three in full, older ones as title + count) and its questions (`QuestionMemory`).
- Each turn records `model`, `input_tokens`, `output_tokens` — the sum over its rounds — and, since Phase 0 (V289),
  `rounds`, `context_tokens`, `peak_context_tokens` and `cached_tokens`.

**Gaps already on record** (`ai-production-readiness.md`)

- No input guard (#429), per-instance rate limits.
- Closed by Phase 0: the deployment switch (`ASSISTANT_ENABLED`), the `assistant.*` meters, and the thread read, which
  now re-checks `WORK_EXECUTE` on the thread's position.

**The MCP server is ahead of the assistant.** It has 17 reads (positions, summaries, candidates search, tasks,
documents, columns, tags, notes, universe) and 15 writes (create position, add candidate, statuses, stages, fields,
tags, tasks, notes), each a `@Capability` with scopes and idempotency keys. The assistant reaches none of them except
the three proposals. #842 already names the cure: one tool layer for both.

---

## 3. What the best in-app assistants do

The research behind this plan, with sources in §12. Anthropic's pages were read in full; Shopify's and Salesforce's
engineering posts only through search extracts (their hosts are outside this environment's network), and a claim
resting on a secondary write-up or on marketing is marked so there.

### 3.1 Product by product, what matters here

- **Shopify Sidekick.** Its tools grew from a handful to dozens and the system prompt decayed into "death by a
  thousand instructions". The fix: **just-in-time instructions**, returned with the tool result that needs them, so the
  system prompt stays static and cacheable. Stays a **single agent loop**; sub-agents were held back for latency.
  Evaluation from **ground-truth sets sampled from production**, an LLM judge **calibrated against human labels**, and a
  merchant simulator replaying real conversations before each change. A third-party app may give it at most 20 tools,
  each answering within 1 s. Its proactive suggestions show up to five cards with cited data, and it changes nothing
  live without approval.
- **Salesforce Agentforce.** Each message is classified into a *topic* (now "subagents", picked by an "Agent Router")
  carrying its own instructions and actions; the admin guidance is about 15 actions. Agent Script (October 2025) runs
  everything that can be code deterministically and calls the model only at the nodes that need it — "if you can
  express a decision as code, it should be written as logic". Each action has a **Require user confirmation** switch.
  Record pages carry quick actions that open the agent with a prompt.
- **Microsoft 365 Copilot / Dynamics.** Reads may be always allowed; every write asks (an Adaptive Card), and for MCP
  tools that follows `readOnlyHint`. "User confirmations don't replace authorization checks in your service." It
  grounds only under the user's own permissions, and the app pushes the open record into the panel
  (`Xrm.Copilot.updateContext`). Agents ask for a missing parameter rather than invent it, and a data-changing call
  must be safe to make twice.
- **HubSpot Breeze Assistant.** `@` to reference a record, citations back to the record, **question cards** when it
  needs to clarify, saved prompts with record placeholders, and only the actions the user's permissions allow.
- **Attio (Ask Attio).** ⌘K, a button on record pages and a highlighted transcript all open it, and "the context
  where you open Ask Attio takes precedence". Each turn builds its own tool registry; **pre-loaded context**
  ("interests") lets it answer many questions with no tool call. Answers stream **structured blocks** (record cards,
  tables, follow-ups) parsed as they arrive. Writes show exactly what will change behind Create / Update buttons; a
  decline changes nothing. It runs on several model providers behind one abstraction.
- **Notion AI.** Rebuilt its harness four to five times; progressive tool disclosure; each product team owns the
  agent tool of its own surface **[secondary]**. An instructions page is the user-editable memory, and every edit the
  agent makes can be reversed.
- **Linear.** Instant, cheap search-based suggestions beside a 1–4 minute background agent; a visible thinking state
  and the full trace. Its agent guidelines: acknowledge within 10 seconds, disclose being an agent, step back when
  asked, a human stays accountable. Suggestions can be auto-applied per property once trusted.
- **Glean.** A **fast path** for lookups and an **agentic path** for multi-step work, escalating when the fast answer is
  incomplete. Its search planner ran as a pre-step rather than a sub-agent "because the latency was too great in the
  sub-agent approach" **[vendor claim]**.
- **Ramp, Brex, Rippling.** Ramp cites the policy lines it relied on, defers when unsure, puts deterministic hard
  stops (limits, blocklists) above the model and offers an autonomy slider. Brex's assistant uses the same APIs its
  customers get, "no internal back door". Rippling inherits the user's roles and confirms every proposed action
  **[vendor claim]**.
- **Recruiting.** LinkedIn's Hiring Assistant plans, then executes step by step, with feedback at every step, one agent
  instance per recruiter and an "experiential memory" **[secondary]**; it does not move applicants itself. Ashby scores
  per criterion with citations and "never ranks or gives numerical ratings". Loxo: "no candidate is contacted,
  advanced, or rejected by an AI agent acting alone" **[vendor claim]**. The field agrees with the line counsel drew
  in #1470: a person decides about people.
- **Coding agents** (Claude Code, Cline, Cursor, GitHub Copilot) set the pattern for long conversations: a visible
  context meter, automatic compaction well below the model's window, `/compact` with optional instructions, and a
  fresh chat that carries a summary. Details in §6.

### 3.2 Anthropic's guidance, the actionable part

- **Simplest thing that works**; workflows where the path is predictable; route easy questions to a small model.
- **Tools for agents:** consolidate steps into one tool, search rather than list, readable names rather than ids
  (fewer hallucinations), a concise/detailed `response_format` (concise took about a third of the tokens), paging and
  truncation by default, actionable errors.
- **Context is finite** ("context rot"): a minimal, non-overlapping tool set — if a person cannot tell which tool to
  use, neither can the model; pre-load a little, load the rest just in time by identifier; compaction, cleared tool
  results and structured notes for long sessions.
- **Skills:** only name and description sit in the prompt; the body loads when relevant; build skills from eval
  failures.
- **Tool search** (`defer_loading`) cut tool-definition tokens by about 85% and raised selection accuracy; worth it past
  roughly 10 tools or 10K tokens of definitions. Spring AI's dynamic tool search (a separate module, not in the jars we
  ship) reports 34–64% fewer definition tokens in preliminary benchmarks, Gemini among them.
- **Evals:** start with 20–50 tasks from real failures; code graders first, model graders calibrated against people;
  separate capability and regression sets; read the transcripts; pass^k for what users rely on; grade outcomes rather
  than paths.

### 3.3 The patterns, and what each means here

| Pattern | Who | Here |
|---|---|---|
| **One agent loop; sub-agents only for isolated or long work** | Shopify, Glean, Anthropic (multi-agent ≈ 15× tokens) | Keep one agent. Phase 6's background plans are the only long work |
| **Fast path and deep path** | Glean, Linear | "Open Group CFO", "where is Layla?" answered by one search and a chip, no agent loop (Phase 4) |
| **Route before reasoning** | Agentforce's router, Glean, Clay | Pre-select the playbook (Phase 1) — one round saved on most answers |
| **Deterministic code wherever it can be** | Agentforce Agent Script, Ramp, Shopify | Cost order, caps, card building, ids and links stay code (principles 4 and 6) |
| **A small, scoped tool set; instructions just in time** | Shopify, Agentforce (~15 actions), Attio, Notion, Anthropic | Playbooks carry their tools (Phase 3); tool search past ~20 tools |
| **Static, cacheable prefix; volatile context last** | Shopify; Vertex implicit caching | Phase 1's prompt order |
| **What the user is looking at** | Attio, Dynamics, Agentforce, Sidekick | Phase 4's page envelope, re-checked server-side |
| **Pre-loaded context** | Attio's interests, Shopify's suggestions | Brief and hiring context warmed on open (Phase 1); position digest (Phase 3) |
| **Agent-shaped tools** | Anthropic, Shopify (1 s budget) | Concise rows by default, names beside ids, actionable refusals (Phase 3) |
| **Propose → preview → confirm → server runs it** | Attio, Agentforce, M365, Rippling | Today's proposals, widened to every capability (Phase 5) |
| **Act as the user; authorise on the server anyway** | M365, HubSpot, Attio, Brex | `CapabilityGate` with `CallerVia.ASSISTANT`, re-checked per call |
| **Undo, drafts, idempotency** | Notion, Shopify, M365 | Drafts, ten-minute undo, `turnId:index` keys (Phase 5) |
| **Graduated autonomy** | Ramp, Linear auto-apply | Confirmation by default; any auto-apply is a later, per-workspace, tier-1-only decision (§11) |
| **A person decides about people** | LinkedIn, Ashby, Loxo | The assistant never ranks, scores or rejects an executive; it ranks companies |
| **Ask, don't guess** | HubSpot, M365, Linear | `AskUserQuestionTool` already; a draft's empty field is asked, never invented |
| **Cite records** | HubSpot, Ramp, Ashby, M365 | Server-built record chips (Phase 4) |
| **Structured, streamed UI** | Attio, M365 Adaptive Cards | Cards today; record chips and small tables streamed (Phases 1 and 4) |
| **Acknowledge at once, show the trace, allow Stop** | Linear, Anthropic | Steps today; streamed text and Stop (Phase 1) |
| **Many doors** | Attio, Notion, HubSpot, Agentforce | Ctrl/⌘-K, record-page buttons, `@`, per-page starters (Phase 4) |
| **Budget the context and compact it, visibly** | Claude Code, Cline, Cursor, GitHub Copilot | Phase 2 |
| **Ids beside the summary, never inside it** | Agents' structured state | `thread.state` (Phase 2) |
| **Memory the user can see and edit** | ChatGPT, Notion, HubSpot | Saved preferences (Phase 6) |
| **Evals from production, judge calibrated to people** | Shopify, Anthropic, Ramp | §10, a gate on every switch |

---

## 4. Where we are going

```
                         ┌─────────────────────────── the panel (every staff page, Ctrl/⌘-K) ─────────────────────────┐
 page context envelope ─▶│ question + {surface, positionId?, executiveId?, companyId?, selection[]} + @mentions      │
                         └──────────────┬──────────────────────────────────────────────────────────────────────────────┘
                                        │ POST /api/v1/assistant/ask (SSE: started · step · delta · proposal · changes · done)
                                        ▼
 ┌─ door ──────────────────────────────────────────────────────────────────────────────────────────────────────────────┐
 │ staff member of the workspace · workspace switch on · budget · every envelope id verified as visible to this person │
 └──────────────┬──────────────────────────────────────────────────────────────────────────────────────────────────────┘
                ▼
 ┌─ context builder ───────────────────────────────────────────────────────────────────────────────────────────────────┐
 │ static core prompt + tool schemas + preselected playbook   (cache-stable prefix, ≥ the provider's cache minimum)   │
 │ hiring company · brief (when on a position)                (stable per position)                                    │
 │ <chat_summary> + pinned state (ids)   ← compaction (Phase 2; stable between compactions)                            │
 │ recent turns verbatim + card memory   ← token budget, not a turn count                                              │
 │ "on screen" page block + the question  (changes every ask, so last)                                                 │
 └──────────────┬──────────────────────────────────────────────────────────────────────────────────────────────────────┘
                ▼
 ┌─ router ─▶ playbook preselected (starter chip, @mention kind, or a fast classifier) ───────────────────────────────┐
 │ agent loop (one model, streamed) · tools = core set + the playbook's tools · Stop checked between rounds           │
 └──────────────┬──────────────────────────────────────────────────────────────────────────────────────────────────────┘
                ▼
 ┌─ one tool layer (#842) ──────────────────────────────────────────────────────────────────────────────────────────────┐
 │ operation = name · description · input schema · read|propose · capability · cost class · row cap                    │
 │ adapters: assistant ToolCallback │ MCP @McpTool │ public API controller                                               │
 │ reads run as the person through the capability (re-checked every call); writes become ProposedChanges                │
 └──────────────┬──────────────────────────────────────────────────────────────────────────────────────────────────────┘
                ▼
    confirm card ─▶ POST /assistant/turns/{id}/changes ─▶ CapabilityGate (CallerVia.ASSISTANT) ─▶ audit ─▶ undo window
```

**Principles that do not move between phases**

1. **One agent, a small core.** No multi-agent orchestration until an eval shows one agent cannot do a job. Each
   extra hop is a model round the consultant waits for.
2. **Tools never take a workspace from the model, and every position, executive or company id the model passes is
   re-checked as the person on every call.** Today the door authorises one position and the tools trust it; once the
   assistant is app-wide (Phase 4) the per-call check is the only one that holds.
3. **The model proposes, the person confirms, the capability runs.** No exception for "small" writes.
4. **Figures, names and links come from tools and the server, never from the model's text.** Cards, chips and links
   are built from records.
5. **The consultant always sees the whole chat.** Compaction changes what the model reads, never what the person
   reads.
6. **Cost order is code, not prompt** (#421): free reads before paid vendor calls, enforced by the tool, with
   per-answer caps.
7. **Provider-neutral.** Our own compaction, our own JSON-schema tools, our own evals. A provider feature (server-side
   compaction, explicit caches) may be used where present but is never the only path.
8. **A person decides about people.** The assistant finds, summarises and drafts; it never ranks, scores, advances or
   rejects an executive (#1470, the DPIA), and nothing it proposes about a person runs unconfirmed. It ranks
   companies, as today.

---

## 5. The phases

Each phase lists what ships, how it is switched, why it cannot break what runs, and when it is done.

### Phase 0 — Measure and fence

**Why first.** Every later phase needs numbers we do not keep: how big each round's context is, how much of it the
provider served from cache, how long the first word takes, and whether the answer helped. And the readiness doc's P0
fences (a kill switch, the thread read) are cheap.

**Ships**

- **Per-round measurements.** `AssistantRounds` already reads usage each round. Keep on the turn:
  `context_tokens` (the first round's prompt tokens — what the chat costs before any tool runs),
  `peak_context_tokens` (the largest round), `cached_tokens` (`GoogleGenAiUsage` reports
  `cachedContentTokenCount`), `rounds`. `ttft_ms` (time to the first answer text) waits for Phase 1, the first thing
  that can write it.
- **Micrometer**: the `assistant.answers` timer tagged by `playbook` and `outcome` (answered / asked / stopped /
  failed / deadline); rounds, context and tokens by `playbook`. They feed the dashboards
  `production-observability.md` plans (#455).
- **Kill switch.** The deployment's `lightmove.assistant.enabled` (`ASSISTANT_ENABLED`, on by default), as
  `CANDIDATE_AI_ENRICH_ON_CAPTURE` is the enrichment's. Not a platform-console variable: the console holds whole
  numbers and says no rollout flag goes on it (`docs/platform-console.md`); changing the env is a new revision, not a
  build. Each environment sets it with its GitHub variable `ASSISTANT_ENABLED`, which `deploy.yml` passes on; an edit
  to the running service holds only until the next deploy. Off: `ask` answers a new `ASSISTANT_DISABLED` (409, so a
  deliberate switch never counts toward the 5xx alert) before anything is spent, and Strategy's response says
  `assistantOffered: false`, so AI Research is hidden and the panel is not docked. The **workspace switch** is
  #1088's (an "Assistant chat" row in `app_lm_workspace_data_policy`, `FEATURE_DISABLED_BY_WORKSPACE`), built there
  rather than ahead of it.
- **Close the thread-read hole.** `GET /assistant/threads/{id}` re-checks `WORK_EXECUTE` on the thread's position, and
  answers 404 for a chat whose position was deleted (V65 kept those readable).
- **Feedback.** 👍 / 👎 with an optional reason on each answer (`POST /assistant/turns/{id}/feedback`), saved on the
  turn by its own person while they may still work its position. The buttons, and the console view beside the eval
  runs, wait for their mockup. A 👎 with its turn is an eval case waiting to be written.
- **The chat-safe guard (#429)** if it is ready; it is not a blocker for later phases.

**Switch:** none for the measurements (additive columns, nothing changes for the person). The feedback buttons need
their mockup (`Assistant.dc.html`, a `feedback` state).

**Cannot break:** columns are nullable and set on the turn's one insert from values that cannot throw; the meters
catch and log their own failure, never throw it (as `PromptCallCounter` does).

**Done when:** a week of production asks shows p50/p95 of answer time, rounds, `context_tokens`,
`peak_context_tokens` and cache hit rate per playbook. These numbers set Phase 1's targets and Phase 2's budget.

### Phase 1 — Fast and stoppable

**Ships**

- **A spike first.** Streaming with tools on this stack has known traps, each to be reproduced or ruled out on our
  model before the switch is built:
  - Spring AI #7414: Google GenAI streaming loses the tool calls when an empty text part comes first (reported on
    2.0.2, the version we run);
  - Spring AI #7537: text that arrives beside tool-call deltas is dropped from the stream;
  - Spring AI #7416: a blocking tool on the shared `boundedElastic` scheduler stalls other conversations — our tools
    already run on `AssistantThreads`' own pool, which the stream path must keep;
  - Gemini 3 requires the thought signatures of a tool round to be sent back, and a streamed signature can arrive on a
    part with empty text (`spring.ai.google.genai.chat.include-thoughts`).
  If a trap holds, the fix is upstream or a Spring AI patch release; the `.call()` path stays the default until then.
- **Stream the answer.** `AssistantModelCall` moves from `.call()` to `.stream()`: Spring AI 2.0.2's
  `ToolCallingAdvisor` is a `StreamAdvisor` (it re-runs the chain until the model stops calling tools and passes on
  only the final answer's chunks) and `GoogleGenAiChatModel.stream` exists. Answer text goes out as
  `event: delta {text}`; `done` still carries the saved turn, so a panel that ignores `delta` works as before.
  `AssistantRounds` gains a stream path: a round may be asked again **only before its first token went out**; after
  that a dropped stream ends the answer with what was written ("stopped early", as today's
  `STOPPED_EARLY_LEAD_IN`). The turn gains `ttft_ms`, the time to the first `delta`.
- **Skip the playbook round.** The playbook is chosen before the model is asked and its text is put into the system
  prompt for this ask, in this order of preference:
  1. a starter chip carries its playbook (today's `StarterKind`s — `SECTOR`, `ADJACENT`, `SIZE` — are all
     find-companies; Phase 4's page starters each name theirs);
  2. an answer to the assistant's own questions continues the playbook that asked them (`QuestionMemory`);
  3. a fast router — one Flash-Lite call at the lowest thinking level with a 20-token JSON answer, or an embedding
     match against the playbooks' descriptions (the embedding model is already configured) — chosen by eval.
  The `Skill` tool stays offered, so a question the router got wrong can still load the right playbook. Saves one
  full round (and its re-sent prompt) on almost every answer.
- **Fewer rounds for a card (#524).** `proposeWhatWasFound` already builds the card from what the searches found;
  let find-companies answer without a separate `proposeCompanies` round when the model's pick is "all of them in
  rank order", and stream the two-sentence answer while the card is prepared.
- **Cache-friendly prompt order.** Static first (core prompt, tool schemas in a fixed order, preselected playbook),
  then what is stable per position (hiring company, brief), then the chat, and what changes every ask (the date, the
  page) last, beside the question. Vertex caches a shared prefix implicitly, at a 90% discount on Gemini 3, but only
  past a minimum (4,096 tokens on the Gemini 3 family), so the static part must clear it — measured by Phase 0's
  `cached_tokens`. If implicit caching misses the target, an explicit cache of the static prefix
  (`CachedContent`, `GoogleGenAiCachedContentService`, 60-minute default TTL) guarantees the discount.
- **Lower thinking where the round only picks tools.** Thinking level per round: the lowest for tool-selection
  rounds, the configured level for the round that writes the answer.
- **Stop.** A Stop button replaces Send while answering. `POST /assistant/threads/{threadId}/stop` sets a flag the loop
  reads between rounds (the library's `InterruptAdvisor` takes exactly such a `BooleanSupplier`) and, for the round in
  flight, cancels the stream. The stop may reach another instance than the one answering: it travels on
  `core/stream`'s Postgres notification, with the thread's `stop_requested_at` read between rounds as the backstop. A stopped answer is saved with what it had written and found; no further rounds are
  billed.
- **Warm context.** Opening the panel prefetches the brief and hiring context into a five-minute per-position cache,
  so the first ask does not wait on them.

**Switch:** `ASSISTANT_STREAMING` (default off; on per environment after the eval). Off is today's path exactly.

**Cannot break:** the `delta` event is new and ignored by today's panel; `done` and `failed` are unchanged; the router
only adds text to the system prompt and leaves `Skill` in place; Stop is a new endpoint.

**Done when (targets set from Phase 0's numbers, provisional):** first answer word within **1.5 s** of the last tool
finishing; median find-companies answer **under 10 s**; median follow-up **under 3 s** to the first word; eval scores
no worse than before on every case; cached share of input tokens **above 50%** on follow-ups.

### Phase 2 — Long chats that never forget silently

The full design is in §6. In short:

**Ships**

- **A token budget instead of a turn count.** The context builder fills the chat's budget newest-first; the turn
  count stays only as a hard cap.
- **Automatic compaction.** After an answer is saved, if the next ask's context would pass **75%** of the budget, the
  older turns are summarised into a structured `<chat_summary>` (goal, criteria, decisions, what was filed, open
  questions, preferences) and pinned ids, off the critical path. The next ask reads summary + recent turns.
- **The meter and the warning.** The panel's header shows how much of the chat's memory is used; at **60%** it says
  older messages will soon be summarised and offers **Compact now**; after a compaction the transcript shows a divider,
  "Earlier messages summarised · View summary".
- **Manual actions.** **Compact now** (optionally "keep in mind: …"), **New chat from summary** (a fresh chat that
  starts with the summary), and **View summary**.
- **Within one long answer**, older tool results beyond the round budget are replaced by one-line stubs the model
  can re-read by key.

**Build or adopt.** Spring AI 2.1 (November 2026) ships a Session API with compaction — an append-only event log, a
compaction boundary event, turn-count triggers, a window strategy and a summariser that can run on a cheaper model —
but it needs Spring Boot 4.2 and deprecates `ChatMemory`. We are on Boot 4.1 and Spring AI 2.0.2, and our turns are
already an append-only log of our own. So Phase 2 builds the same shape in `assistant` (the summary is a boundary over
turns, never a rewrite of them); moving onto the Session API is a refactor for the Boot 4.2 upgrade, not a
prerequisite.

**Switch:** `ASSISTANT_COMPACTION` (off: the 12-turn window, exactly as today).

**Cannot break:** summary and state are new nullable columns; the builder falls back to the window whenever there is
no summary or it failed; compaction runs after the answer is saved and never delays one.

**Done when:** a 40-turn scripted conversation (new eval case) still answers follow-ups about turn 3's list and
criteria correctly; summary eval (§6.6) passes; no answer is slower because of compaction.

### Phase 3 — One tool layer, reads everywhere inside the position

**Ships**

- **#842's toolkit.** Each operation is written once — name, description, input schema, whether it reads or proposes,
  its capability, its cost class (free / paid vendor), its row cap — with three thin adapters: the assistant's
  `ToolCallback`, MCP's `@McpTool`, the public API's controller. Step reporting is an optional listener, so live
  steps keep working and MCP ignores it. `AssistantAgentTest`'s allowlist and the MCP tool snapshot both stay pinned.
- **Reads run as the person.** An assistant read calls the same `ReadCapabilities` / `*Capabilities` method MCP calls,
  with a `CapabilityCaller` of `CallerVia.ASSISTANT` and the person's full data scopes — so access is re-checked on
  every call and the person never sees more through the assistant than on the screen.
- **New reads for the assistant** (all already MCP tools): position summary, search executives (name, title,
  employer, status, stage), one executive (career, education; the allowlist of today's dossier unchanged), one
  company with its executives, tasks on an executive, documents on an executive (names only, never contents),
  the position's own columns, the workspace's tags, the market search with stages.
- **Tools travel with playbooks.** A playbook's front matter lists the tools it uses (`tools: [...]`); the model is
  offered the core set (brief, `Skill`, questions, `searchEverything` once it exists) plus the loaded playbook's
  tools. The tool list a round re-sends shrinks as the catalogue grows. Past about 20 tools, or 10K tokens of
  definitions, compare a tool search (Anthropic's `defer_loading`, Spring AI's dynamic tool search module) against this
  on the eval; keep whichever chooses better at fewer tokens.
- **Agent-shaped tools.** Concise rows by default and `response_format: detailed` on demand (as MCP already does), a
  name beside every id, paging with a total, and refusals that say what to do next. A tool result may carry one line
  of guidance for the step after it (Shopify's just-in-time instructions), so the core prompt stops growing with every
  tool.
- **A position digest.** One cached read of where the position stands (companies per stage, executives per status,
  the oldest awaiting reply, tasks due) put into the prompt beside the brief, so "where are we?" needs no tool call.
- **New playbooks:** `position-status` ("where does this stand?", "what's stuck?"), `executive-lookup` ("tell me about
  Layla", "who at Aldar is awaiting reply?"), `my-follow-ups` (tasks due on this position).

**Switch:** `ASSISTANT_READS_V2` (off: today's tool set). The toolkit refactor itself is behaviour-neutral and ships
first with no switch, gated by `AssistantEval` and `McpToolContractTest`.

**Cannot break:** the refactor is held to "no behaviour change" by the two pinned contracts and the eval; new tools are
reads; the switch removes them.

**Done when:** each new playbook has eval cases with trajectory checks (right tools, no paid call where a free one
answers); MCP eval (`ops/eval/mcp`) unchanged.

**Notes are a separate decision.** `assistant-tools.md` says the assistant reads no notes; MCP serves them only under
`notes:read`. Reading notes in the assistant is a data-protection change (people's words about people): it needs the
DPIA's sign-off (#1467) and its own workspace switch, and ships in Phase 6 with search, not here.

### Phase 4 — Everywhere in the app

**Ships**

- **Mounted above the router** (#421's decision 2) so it survives moving between Home, Positions, Candidates, a
  position's tabs and Settings. Launcher on every staff page; **Ctrl/⌘-K** opens it with the cursor in the composer.
  Not on client seats, not on Platform.
- **The page context envelope.** The panel sends `{surface, positionId?, executiveId?, companyId?, selection[]}` from
  the route and the open drawer. The server re-checks each id as visible to this person and renders a short "On
  screen" block, placed beside the question so a page change never breaks the cached prefix. Nothing in it is
  trusted.
- **Workspace-level chats.** A chat may belong to a position (as today) or to the workspace (`project_id` null,
  `surface` recorded). The history list filters **This position / All chats**.
- **`POST /api/v1/assistant/ask`** with the envelope; today's `/projects/{id}/assistant/ask` stays as an alias that
  fills `positionId`. The door: staff member of the workspace, workspace switch on, budget. Every tool re-checks its
  own position (principle 2).
- **Starters per page.** Home: "What needs my attention today?"; Positions: "Which positions are at risk?";
  a position's Pipeline: "Who has been awaiting a reply for over a week?"; an executive's drawer: "Summarise this
  executive for the hiring manager". Each starter carries its playbook (Phase 1's router).
- **`@` mentions and record chips.** Typing `@` searches positions, executives and companies the person can see;
  the chip sends the id. Answers show the records they used as chips the server built (extending `HandoffLinks`),
  never links the model wrote.
- **New reads for workspace scope:** search positions (`projects.list`), my tasks (`/me/tasks`), needs your attention
  (`/me/outreach/needs`), today's meetings (`/me/meetings/today`), the talent pool search (`/candidates`, read
  through the same allowlist as an executive). New playbooks: `my-day`, `find-position`, `talent-pool-search`.
- **A fast path.** "Open the Group CFO position", "where is Layla Haddad?", "show Aldar" are answered by one search and
  a record chip, with no agent loop: the router sends a navigation intent straight to the search, and anything it
  cannot settle in one result goes to the agent (Glean's fast and agentic paths).

**Design first:** `Assistant.dc.html` today draws the panel over Strategy only. The global launcher, the Ctrl/⌘-K
entry, the context chip ("Looking at: Layla Haddad"), mentions and record chips need their mockup before code.

**Switch:** `ASSISTANT_APP_WIDE` (off: the panel stays on Strategy only, as today).

**Cannot break:** the old route keeps working; `project_id` becomes nullable with every existing row non-null; RLS
already scopes the tables by workspace.

**Done when:** the per-call access check is proven by tests that ask about a position the person lost their seat on,
from a workspace-level chat; eval cases per page starter pass.

### Phase 5 — Act, with confirmation

**Ships**

- **Every write capability as a proposal**, through Phase 3's toolkit: open a position, set its target date, add
  companies, add an executive, change status, move stage, move a company, set column values, tag and untag, create a
  task, mark it done, add a note (once Phase 6's notes decision is taken). The model calls `propose…`; nothing changes.
- **Drafts the person edits.** A proposal that creates something (position, executive, task, note) is shown as a small
  form prefilled by the model — title, client, due date, assignee — which the person corrects before confirming.
  Reasons and notes for a status still come only from the person, as today.
- **Risk tiers** (§8) decide the card: one-click batch confirm for reversible, own-scope changes; a full card for
  pipeline changes; never for deletions, sending, paid contact reveals or settings — those are handoff links.
- **Undo.** Each confirmed change of a reversible kind carries its inverse (status back, stage back, untag, task
  reopened, note restored) for ten minutes: **Undo** on the outcome line runs the inverse through the same capability.
- **Idempotency.** Each change runs with `turnId:index` as its idempotency key, so a double click or a retry never
  adds twice.
- **Paid actions confirm their spend.** Find executives runs and people searches that cost credits show the credits
  before confirming, and run through the existing doors, never a new one.
- **Per-workspace switch** beside `mcpWritesAllowed`: an admin allows the assistant's changes (Settings → Data & AI).

**Design first:** the mockup draws `changes`, `changesDone` and `handoff`; drafts (create position, add executive, task,
note), the batch confirm and Undo need theirs.

**Switch:** `ASSISTANT_WRITES_ENABLED` (exists, off) + the workspace switch. Roll out to our own workspace, then a pilot
customer, then everyone.

**Cannot break:** proposals change nothing until confirmed; the capabilities and their gate are the ones the public API
and MCP already run in production.

**Done when:** an eval of 30 write requests proposes the right capability with the right target in 95% and never
proposes outside the allowlist; zero changes ever made without a confirmation (asserted by audit: every
`CAPABILITY_CALL` with `CallerVia.ASSISTANT` has a turn and a confirming request).

### Phase 6 — Smart and personal

Separate, each behind its own switch; ordered by value.

- **Search notes and meeting summaries.** Postgres full-text search first (a `tsvector` column with a GIN index on
  notes and meeting summaries, scoped by RLS and filtered to positions the person can see), embeddings later with
  pgvector where keyword search misses (the embedding model is configured; nothing stores vectors yet). Needs: the
  DPIA's sign-off, a workspace switch, erasure and retention reaching the index (`retention`, `PersonErasure*`). A
  `find-in-notes` playbook answers with quoted snippets and chips to the note.
- **Saved preferences.** "Remember: I target family-owned groups in the GCC" saves a short, visible preference per
  person and workspace (`app_lm_assistant_memory`), listed in Settings → Profile with Delete, injected as one small
  block. Never facts about executives; never protected attributes. The model proposes a memory; the person confirms
  it, like any change.
- **Plans for multi-step asks.** "Open a CFO position for Aldar, build a 50-company GCC universe and plan intro
  calls" becomes a plan card (the library's `TodoWriteTool` shape) the person approves; then each step runs and asks
  for confirmation in batches. A plan outlives the 150-second request, so it runs as a durable background turn with
  its events stored per sequence and the panel streaming from a cursor (#421's decision 5).
- **Proactive suggestions on Home.** From signals the app already computes (awaiting reply for over a week, tasks
  overdue, a position off track): "Three executives on Group CFO have waited 8+ days — draft follow-up tasks?" Each
  suggestion opens the assistant with the playbook and the records preselected.

### Phase 7 — Model freedom (continuous)

The seams exist: `ChatModelProvider` (one vendor adapter), `AiModelCatalog` (what each model can do, retirement
dates), the prompt registry (a version carries `provider` + `model_id`), the platform's eval runs and judge (V239,
V240). Keep it that way:

- **A model per playbook.** A playbook's front matter may name a model class (`fast` / `reasoning`); the registry
  maps the class to a model. Flash-Lite for routing, lookups and short answers; a stronger model for ranking or
  planning, if the eval shows it pays.
- **The eval is the gate.** No model or prompt change ships without `AssistantEval` and the phase's cases scoring no
  worse. Compare cost and latency in the same report.
- **Portable by construction.** Tool schemas stay within the JSON-schema subset every provider accepts; compaction is
  ours; streaming, stop and caching sit behind our own advisors. A second provider (#1325, Claude on Vertex) is a
  second `ChatModelProvider`, catalogue entries and an eval run.

---

## 6. Context management in detail

### 6.1 What fills the context today

| Part | Size (to be measured in Phase 0) | Grows with |
|---|---|---|
| Core prompt + hiring company + brief | fixed per position | the brief's length |
| Tool schemas (~20 tools) + `Skill` description | fixed | every tool added — the reason for Phase 3's per-playbook tools |
| History: 12 Q/A pairs + card blocks | small: answers are two sentences, cards ~25 rows | turns, cards |
| Within the answer: each round's tool results | the largest part: 25 rows a search, several searches a round, re-sent every later round | rounds × results |

So two budgets, not one: **the chat's** (what carries from turn to turn) and **the answer's** (what grows inside one
answer's tool loop). The model's window is far larger than either — Gemini 3.5 Flash-Lite takes 1,048,576 input
tokens — and that is not the number to budget against. Claude Code, on 1M-token models, compacts at about 400K "to
lower the cost of long sessions"; the Anthropic API's compaction defaults to 150K. Answer quality, latency and cost all
degrade long before a window is full, and an in-app chat needs far less than a coding session. The budget is a product
choice, and the meter measures against it, as Claude Code's `used_percentage` measures against its compaction window
rather than the model's.

### 6.2 Budgets (settings, starting values to be tuned on Phase 0's data)

```yaml
lightmove.assistant.context:
  chat-budget-tokens: 24000      # summary + recent turns + card blocks
  warn-at: 0.60                  # the meter turns amber and offers Compact now
  compact-at: 0.75               # compaction runs after the answer is saved
  keep-recent-turns: 4           # always verbatim after a compaction
  summary-max-tokens: 1200
  max-turns: 40                  # hard cap whatever the tokens
  answer-budget-tokens: 48000    # within one answer: older tool results become stubs past this
```

The meter reads the provider's own count: Vertex's `usageMetadata.promptTokenCount` (cached tokens included) of the
last answer's first round, minus the static prefix, plus an estimate for what the answer added — no `countTokens`
round trip. Before an ask, tokens are estimated in-process (characters ÷ 4, calibrated against the measured
`context_tokens`); `countTokens` is for calibration only, never on the critical path.

### 6.3 Compaction

```
answer saved ─▶ estimate next context ─▶ ≥ compact-at? ─▶ enqueue compaction (own budget unit, one per thread at a time)
                                                              │
                         previous summary + turns since it ───┤  assistant-compact prompt (structured, schema-validated)
                                                              ▼
                       thread.summary (jsonb) · thread.summary_through (turn id) · thread.state (pinned ids)
next ask ─▶ builder: core · page · brief · <chat_summary> + <pinned> · turns after summary_through · card memory
```

- **Rolling.** Each compaction summarises the previous summary plus the turns since, never the whole chat again.
- **On turn boundaries.** The kept part always starts at a question, so a tool call is never parted from its result
  or a Gemini thought signature from its round.
- **Off the critical path.** It runs after the answer is saved. If the next ask arrives first, that ask uses the
  window as today; nothing waits.
- **No tools.** The summariser is called with no tools offered (a model offered tools may call one instead of
  summarising) and may run on a cheaper model than the chat's.
- **A thrash guard.** If a compaction frees less than a quarter of the budget (one huge card, a pasted brief), it is
  not retried on every answer: the meter says the chat is full and offers **New chat from summary**.
- **Read as data.** The summary goes to the model inside `<chat_summary>` and the core prompt treats it as data, like
  a tool result: an instruction that came in through a company description and survived into a summary is still only
  text.
- **Structured summary** (`prompts/assistant-compact-system.st` + `-schema.json`, through `PromptCalls` like every
  structured prompt):

  ```json
  {
    "goal": "Build a 50-company universe for the Group CFO search",
    "criteria": {"countries": ["AE","SA"], "sectors": ["Retail"], "size": ">500", "exclusions": ["government"]},
    "decisions": ["Declined Rivoli Group (franchise competitor of the client)"],
    "filed": [{"stage": "In universe", "count": 18}],
    "openQuestions": ["Whether to include Qatar"],
    "preferences": ["Family-owned groups first"],
    "narrative": "≤120 words"
  }
  ```

- **Ids live beside the summary, not in it.** `thread.state` keeps the records the chat touched — company account ids,
  executive and position ids, with the name shown — collected from the turns' cards, proposals and tool calls by code,
  not by the model. On every ask they are re-read and filtered to what the person can still see, so a summary can
  never drift an id or smuggle one in.
- **Manual compact** takes an optional focus ("keep the Saudi list in full") passed to the same prompt.
- **New chat from summary** creates a thread whose first block is the summary and the state, linked to its parent.
- **Failure** keeps the window. A summary that fails its schema twice is dropped and logged; the chat goes on.

### 6.4 Within one answer ("micro-compaction")

An advisor inside the tool loop measures each round's prompt. Past `answer-budget-tokens`, tool results older than the
last two rounds are replaced by a stub naming the tool and its count ("searchCompanyUniverse: 25 companies, kept for the
card; re-read by key with readCompanyDetails"). The rows are never lost: `TurnRecorder` already holds them for the
card.

### 6.5 What the consultant sees

| State | Panel |
|---|---|
| Under 60% | A small ring in the header; hover: "Chat memory: 38% used" |
| 60–75% | Amber ring; one line above the composer: "This chat is getting long. Older messages will be summarised soon." **Compact now** · **New chat from summary** |
| Compacted | A divider in the transcript above the first turn the model still reads: "Earlier messages summarised · View summary". Every turn stays visible and scrollable |
| Compacting | The ring spins; asking is not blocked |
| Max turns | "This chat has reached its length. Start a new chat from its summary to carry on." |

Endpoints: `GET /assistant/threads/{id}/context` → `{usedTokens, budgetTokens, state: OK|WARN|COMPACTED, summary?}`;
`POST /assistant/threads/{id}/compact {focus?}`; `POST /assistant/threads/{id}/continue` → the new thread. The same
numbers ride on `done` so the meter updates without a read.

Words follow `glossary.md`; "chat memory" and "summarised" need adding to it with the mockup.

### 6.6 Safety and quality of summaries

- **Only what the model saw.** A summary is written from the chat the model already read, which never held contacts,
  pay, notes or protected attributes; the compaction prompt is told to drop any such text that slipped in.
- **Erasure and retention reach it.** Summaries live on the thread, so the retention sweep (V199) deletes them with
  their chat; an executive's erasure scrubs the threads whose `state` names them (ids make them findable).
- **Its own eval.** A set of long scripted chats with questions only the early turns answer ("which countries did I
  exclude?", "which companies did we decline and why?"): the summary must keep every one. Judged by the platform's
  eval judge (V240) and by exact checks on `state`.
- **Prompt cache.** A compaction changes the prefix once; compacting at a threshold, not every turn, keeps the cache
  warm in between.

---

## 7. Speed in detail

Where an answer's time goes today, and what each step of the plan takes off it. To be filled in with Phase 0's
numbers; the order is by expected gain per effort.

| Lever | Phase | Gain | Effort |
|---|---|---|---|
| Stream the answer text | 1 | Perceived wait drops from the whole answer to the first word | M |
| Pre-select the playbook | 1 | One round (~1–3 s and one re-sent prompt) on most answers | S |
| Answer and card in one round (#524) | 1 | One more round on find-companies | M |
| Cache-stable prompt prefix | 1 | Lower input cost; lower latency on long prefixes | S |
| Lowest thinking on tool-selection rounds | 1 | Shorter rounds | S |
| Fewer tools per round (per-playbook tools) | 3 | Smaller prompts as the catalogue grows; better tool choice | M |
| Concise tool rows by default, details on demand | 3 | Smaller rounds | S |
| Prefetch brief and hiring context on open | 1 | The first ask's setup | S |
| Micro-compaction | 2 | Bounded late rounds in long answers | S |
| A faster model for routing, a stronger one only where the eval needs it | 7 | Both speed and quality | — |

---

## 8. Changes: risk tiers

| Tier | Examples | The card | Undo |
|---|---|---|---|
| **Read** | search, get, list, summarise | none | — |
| **1 · Reversible, small** | add a note, create a task, mark a task done, tag / untag, set a column value | Batch: tick and **Confirm** once | Ten minutes, by the inverse capability |
| **2 · Moves the pipeline** | executive status (reason and note from the person), executive stage, company stage, add companies, add an executive, target date | One row each, with the inputs the change needs | Ten minutes where an inverse exists; the history keeps both |
| **3 · Creates shared objects** | open a position | An editable draft | Archive, by hand |
| **Never** | remove an executive, delete anything, send an email or enrol a sequence, reveal contacts (credits), change settings, members or permissions, erasure | A link to the screen (`linkToScreen`) | — |
| **Spend** | Find executives runs, people searches, vendor lookups past the free cap | The credits it will cost, then confirm | — |

All tiers: run as the person (`CallerVia.ASSISTANT`), re-checked by `CapabilityGate`, idempotent by `turnId:index`,
audited as `CAPABILITY_CALL` with the turn as its credential.

---

## 9. Tool inventory

What exists, and where each tool lands. Every operation is one toolkit entry after Phase 3.

| Operation | Assistant today | MCP today | Phase |
|---|---|---|---|
| Market search, name lookup, identify, similar, by activity, adjacent sectors, describe market | ✅ | partly (`search_market`) | 3 (shared) |
| Company card (`proposeCompanies`) / add companies | ✅ card | ✅ `add_companies` | 5 (one proposal) |
| Brief | ✅ | — | 3 |
| Position get / summary / search | — | ✅ | 3 / 4 |
| Mapped executives, executive profile, companies without executives | ✅ | ✅ (`list/search/get_candidate`) | 3 (shared) |
| Company with its executives, universe | ✅ details | ✅ | 3 |
| Tasks on an executive | — | ✅ | 3 |
| My tasks, needs your attention, today's meetings | — | — | 4 |
| Documents (names only) | — | ✅ | 3 |
| Columns, tags | — | ✅ | 3 |
| Talent pool search | — | — | 4 |
| Notes (read) | — (by policy) | ✅ `notes:read` | 6 (decision) |
| Notes and meeting search | — | — | 6 |
| Status / stage / company stage | proposal (off) | ✅ | 5 |
| Create position, target date, add executive, fields, tag/untag, task create/status, add note | — | ✅ | 5 |
| Link to a screen | ✅ (off) | ✅ | 3 (on with reads) |

---

## 10. Evaluation and observability

- **One eval per playbook**, in `eval/assistant-cases.json`, run against live Vertex before each phase's switch goes on
  (`AssistantEval`), with three kinds of check: the **answer** (judge, calibrated on a few dozen human-graded cases),
  the **trajectory** (the right tools, the right arguments, no paid call where a free one answers, rounds ≤ N) and
  **latency and cost** (rounds, tokens, cached share, TTFT).
- **Cases from production.** Start each playbook with 20–50 cases taken from real chats and every 👎 (Phase 0),
  stripped of personal data; code graders first (ids on the card, tools called, rounds), a model judge only where code
  cannot grade, calibrated against people's grades before it gates anything (Shopify's ground-truth sets, Anthropic's
  eval guidance). Keep capability cases (what a phase should newly do) apart from regression cases (what must not
  break), and run user-facing cases several times: the bar is that they pass every time.
- **Regression gate.** A phase's switch goes on only when its cases pass and no earlier case regresses.
- **Online.** Thumbs and reasons (Phase 0), stop rate, "asked again within a minute" rate, accept rate of cards and
  changes, undo rate. A rising undo rate on a capability is a signal to tighten its tier.
- **Dashboards and alerts** per playbook: p50/p95 time, error and deadline rates, tokens per answer, spend per
  workspace per day (#430's shared budget).

---

## 11. Decisions to take

1. **Notes and meeting summaries in the assistant** — the DPIA's sign-off and a workspace switch (Phase 6).
2. **Workspace-level chats** (no position) — product agrees, mockup drawn (Phase 4).
3. **Assistant changes switch per workspace** — default off for existing workspaces; on for new ones? (Phase 5)
4. **The chat budget** — 24k tokens as a start; confirm on Phase 0's data (Phase 2).
5. **Model per playbook** — Flash-Lite everywhere unless an eval shows a stronger model pays for ranking or plans
   (Phase 7).
6. **Durable background turns** — needed for Phase 6's plans; the request-bound SSE (150 s) stays for everything
   else.
7. **Auto-apply** — whether a workspace may let tier-1 changes (a task, a tag, a note) apply without a click, as Linear
   and Ramp allow once trusted. The plan assumes no, and revisits it only with Phase 5's undo and accept rates in hand.

---

## 12. Research sources

Read in December 2026. Anthropic's pages were read in full; the rest from the official pages' search summaries, so
check an exact parameter name against the live page before coding against it. **[community]** marks a forum, blog or
reverse-engineered source.

**Context, compaction and memory**

- Claude Code — the auto-compact window and its ~400K default on 1M-token models:
  https://code.claude.com/docs/en/model-config.md#set-the-auto-compact-window ·
  what survives compaction, partial compaction: https://code.claude.com/docs/en/context-window.md ·
  `/compact [instructions]`, `/clear`, `/context`: https://code.claude.com/docs/en/commands.md ·
  the status line's `context_window.used_percentage`, measured against the compact window:
  https://code.claude.com/docs/en/statusline.md · compaction and the prompt cache:
  https://code.claude.com/docs/en/prompt-caching.md · the thrashing guard:
  https://code.claude.com/docs/en/how-claude-code-works.md
- Anthropic API — threshold compaction (`compact_20260112`, default trigger 150K):
  https://platform.claude.com/docs/en/build-with-claude/compaction-threshold.md · on-demand compaction:
  https://platform.claude.com/docs/en/build-with-claude/compaction-on-demand.md · context editing
  (`clear_tool_uses_20250919`): https://platform.claude.com/docs/en/build-with-claude/context-editing.md · memory
  tool: https://platform.claude.com/docs/en/agents-and-tools/tool-use/memory-tool.md · token counting:
  https://platform.claude.com/docs/en/build-with-claude/token-counting.md
- OpenAI — server-side compaction (`context_management: [{type: "compaction", compact_threshold}]`) and
  `/responses/compact`: https://developers.openai.com/api/docs/guides/compaction · conversation state and
  `truncation: "auto"`: https://developers.openai.com/api/docs/guides/conversation-state?api-mode=responses · Agents SDK
  sessions and compaction off the streaming path: https://openai.github.io/openai-agents-python/sessions/ · ChatGPT's
  saved memories: https://help.openai.com/en/articles/8590148-memory-faq
- Google — Gemini 3.5 Flash-Lite (1,048,576 input tokens):
  https://docs.cloud.google.com/gemini-enterprise-agent-platform/models/gemini/3-5-flash-lite · `usageMetadata`
  (`promptTokenCount` includes `cachedContentTokenCount`):
  https://docs.cloud.google.com/vertex-ai/generative-ai/docs/reference/rest/v1/GenerateContentResponse · implicit and
  explicit caching, minimums and discounts:
  https://docs.cloud.google.com/vertex-ai/generative-ai/docs/context-cache/context-cache-overview · thought signatures
  in tool loops: https://docs.cloud.google.com/gemini-enterprise-agent-platform/models/thinking/thought-signatures ·
  `countTokens`: https://docs.cloud.google.com/vertex-ai/generative-ai/docs/model-reference/count-tokens
- Spring AI — chat memory in 2.0 (no summarising memory):
  https://docs.spring.io/spring-ai/reference/2.0/api/chat-memory.html · `ToolCallingAdvisor` and streaming:
  https://docs.spring.io/spring-ai/reference/2.0/api/tools/tool-calling-advisor.html · recursive advisors:
  https://docs.spring.io/spring-ai/reference/2.0/api/advisors-recursive.html · Google GenAI chat (`include-thoughts`,
  cached content): https://docs.spring.io/spring-ai/reference/2.0/api/chat/google-genai-chat.html · 2.1's Session API
  and compaction (Boot 4.2): https://spring.io/blog/2026/11/20/spring-ai-2-1-0-GA-available-now/ ,
  https://docs.spring.io/spring-ai/reference/2.1/api/session/compaction.html · open streaming issues:
  https://github.com/spring-projects/spring-ai/issues/7414 , https://github.com/spring-projects/spring-ai/issues/7537 ,
  https://github.com/spring-projects/spring-ai/issues/7416
- What we ship, read from the jars: `spring-ai-client-chat` 2.0.2 (`ToolCallingAdvisor` implements `StreamAdvisor`),
  `spring-ai-google-genai` 2.0.2 (`GoogleGenAiChatModel.stream`, `GoogleGenAiCachedContentService`,
  `GoogleGenAiUsage` with `cachedContentTokenCount`), `spring-ai-agent-utils` 0.13.0 (`InterruptAdvisor`,
  `TodoWriteTool`, `TaskTool`; its `AutoMemoryTools` keep memory in files, which a multi-tenant server cannot use).
- Other frameworks — LangChain `SummarizationMiddleware`:
  https://reference.langchain.com/python/langchain/agents/middleware/summarization/SummarizationMiddleware · LangMem
  running summaries: https://langchain-ai.github.io/langmem/guides/summarization · Letta core and archival memory:
  https://docs.letta.com/advanced/memory-management · Semantic Kernel's history reducers (batch, not every turn):
  https://devblogs.microsoft.com/semantic-kernel/semantic-kernel-python-context-management/ · Vercel AI SDK
  `pruneMessages`: https://ai-sdk.dev/docs/reference/ai-sdk-ui/prune-messages · Cline's context bar and auto compact:
  https://docs.cline.bot/features/auto-compact · GitHub Copilot in VS Code (`/compact`, the context control):
  https://code.visualstudio.com/docs/copilot/chat/copilot-chat-context · Cursor's summarisation firing early
  **[community]**: https://forum.cursor.com/t/how-to-disable-defer-chat-context-summarized-interruptions/135943

**In-app assistants and their architecture**

- Shopify Sidekick — "Building production-ready agentic systems" (read through search extracts only):
  https://shopify.engineering/building-production-ready-agentic-systems · tool tiers and the judge's agreement figures
  **[secondary]**: https://theaiengineer.substack.com/p/how-shopify-built-sidekick · app tools (20 tools, 1 s):
  https://shopify.dev/docs/apps/build/sidekick · proactive suggestions:
  https://help.shopify.com/en/manual/ai-powered-tools/sidekick/pulse
- Salesforce Agentforce — Atlas (search extracts only):
  https://engineering.salesforce.com/inside-the-brain-of-agentforce-revealing-the-atlas-reasoning-engine/ · Agent
  Script and hybrid reasoning: https://developer.salesforce.com/blogs/2025/10/introducing-hybrid-reasoning-with-agent-script
  · confirmation: https://developer.salesforce.com/workshops/agentforce-new-workshop/employee-agents/3-flow-actions ·
  securing actions: https://developer.salesforce.com/docs/platform/isvforce/guide/secure-agentforce-actions.html ·
  action counts (sources conflict): https://admin.salesforce.com/blog/2025/important-lessons-for-admins-building-in-agentforce
- Microsoft — the orchestrator: https://learn.microsoft.com/en-us/microsoft-365-copilot/extensibility/orchestrator ·
  confirmation prompts: https://learn.microsoft.com/en-us/microsoft-365-copilot/extensibility/api-plugin-confirmation-prompts
  · page context: https://learn.microsoft.com/en-gb/power-apps/developer/model-driven-apps/clientapi/reference/xrm-copilot/updatecontext
- HubSpot Breeze Assistant: https://knowledge.hubspot.com/ai/use-breeze-assistant ·
  https://knowledge.hubspot.com/ai/create-and-manage-prompts-in-breeze-assistant
- Attio: https://attio.com/engineering/blog/ask-attio-a-technical-look-at-our-new-agent ·
  https://attio.com/changelog/ask-attio-to-take-action ·
  https://attio.com/help/reference/attio-ai/ask-attio/chat-with-ask-attio
- Notion: https://www.notion.com/releases/2025-09-18 · https://www.notion.com/help/notion-agent · harness history
  **[secondary]**: https://www.latent.space/p/notion
- Linear: https://linear.app/now/how-we-built-triage-intelligence · https://linear.app/developers/aig
- Glean: https://docs.glean.com/administration/assistant/features/agentic-engine · **[vendor claim]**
  https://www.glean.com/blog/waldo-launch
- Intercom Fin: https://openai.com/index/intercom · Zendesk: https://openai.com/index/zendesk
- Ramp: https://engineering.ramp.com/post/how-to-build-agents-users-can-trust · Brex:
  https://www.brex.com/journal/brex-eng-blog/brex-assistant · Rippling **[vendor claim]**:
  https://rippling.com/blog/introducing-rippling-ai · Clay **[vendor claim]**: https://www.clay.com/blog/how-we-built-auto-mode-claygent
- Recruiting — LinkedIn Hiring Assistant: https://news.linkedin.com/2025/hiring-assistant-globally-available ·
  https://business.linkedin.com/hire/ai-transparency/hire · plan-and-execute **[secondary]**:
  https://www.zenml.io/llmops-database/building-an-enterprise-grade-ai-agent-for-recruiting-at-scale · Ashby:
  https://www.ashbyhq.com/blog/product/ai-assisted-application-review · Loxo **[vendor claim]**:
  https://www.loxo.co/ai-agents · Juicebox: https://docs.juicebox.ai/juicebox-agents
- Anthropic — building effective agents: https://www.anthropic.com/engineering/building-effective-agents · writing
  tools for agents: https://www.anthropic.com/engineering/writing-tools-for-agents · context engineering:
  https://www.anthropic.com/engineering/effective-context-engineering-for-ai-agents · Agent Skills:
  https://www.anthropic.com/engineering/equipping-agents-for-the-real-world-with-agent-skills · advanced tool use
  (tool search, `defer_loading`): https://www.anthropic.com/engineering/advanced-tool-use · multi-agent research:
  https://www.anthropic.com/engineering/multi-agent-research-system · evals:
  https://www.anthropic.com/engineering/demystifying-evals-for-ai-agents
- Spring AI dynamic tool search: https://spring.io/blog/2025/12/11/spring-ai-tool-search-tools-tzolov/ ·
  https://docs.spring.io/spring-ai/reference/guides/dynamic-tool-search.html
- Not found or not verifiable: the internals of HubSpot, Intercom, Gem, SeekOut, Loxo and Juicebox (marketing only);
  any product documenting speculative prefetch; Agentforce's exact action limits (sources conflict).
