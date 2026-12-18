# LIME AI — Continuous Learning & Supervised Self-Improvement

## Product goal
LIME AI is a local-first personal assistant that can continuously research public, permitted internet sources, build a durable knowledge library, reason over retrieved evidence, evaluate its own output, and propose improvements. The owner remains the authority for consequential actions.
This document defines the target architecture. It does not claim that the capabilities are already implemented.

## 1. Learning is not one mechanism
1. Knowledge acquisition (RAG): fetch permitted public material, extract text and metadata, split it into passages, index it, and retrieve relevant passages for later questions.
2. Memory: retain user-approved preferences, project context, and useful conclusions with provenance and deletion controls.
3. Skill improvement: propose changes to prompts, retrieval settings, source ranking, workflows, and tools; evaluate them against a versioned test set before activation.
4. Model adaptation: optional fine-tuning or model replacement. This is separate, resource-intensive, and always requires explicit approval. A downloaded document does not automatically retrain model weights.

## 2. Knowledge ingestion pipeline
Discovery -> Fetch -> Parse -> Normalize -> Deduplicate -> Chunk -> Source-check -> Index -> Schedule revalidation
Each document and passage retains canonical URL, publisher, title, dates, content hash, language, licence/access notes, extraction/parser version, authority classification, freshness policy, and conflict/supersession links.
Only publicly accessible sources LIME is permitted to access may be ingested. Respect site terms, robots guidance, rate limits, copyright limits, and authentication boundaries. Do not bypass paywalls or access controls. Store concise notes and permitted excerpts rather than indiscriminately copying copyrighted works.

## 3. Evidence-grounded answering
For factual answers: decide whether freshness is needed; retrieve local knowledge and search current sources when appropriate; prefer primary authoritative sources; compare independent sources; detect conflicts; map material claims to exact passages; withhold unsupported claims or label uncertainty; show links, publishers, dates, and what each source supports.
A reachable URL is not proof that a claim is supported. Claim-to-passage entailment must be evaluated separately. If no suitable evidence is found, say so.

## 4. Reasoning workflow
Use an auditable task plan: understand request and constraints; decompose into subtasks; gather evidence; form candidate explanations; test alternatives and contradictions; verify calculations or run permitted tools; review against evidence; present conclusions, confidence, assumptions, and citations.
Do not expose private chain-of-thought. Provide a short explanation, evidence, assumptions, and reproducible results instead.

## 5. Continuous improvement loop
Observe failures -> Create improvement proposal -> Run offline tests -> Compare baseline -> Security review -> Approval -> Canary activation -> Monitor -> Rollback if regression
Every proposal includes reason/benefit, exact files/settings/models affected, resource/network impact, test cases and baseline comparison, risks and rollback plan, approval status, and audit record.
Never let the model silently rewrite trusted policy, approval rules, system prompt, tool allowlist, or security boundary.

## 6. Approval policy
May run autonomously within configured budgets: search public sources; parse, summarize, deduplicate, tag and index; refresh stale records under rate limits; run read-only retrieval/evaluation tests; draft plans/code/model recommendations; create local reports and audit entries.
Requires explicit owner approval: install/update/remove models, packages or tools; change prompts, policies, permissions, allowlists or safety settings; activate code/configuration changes in stable build; delete/export knowledge, memory or files; publish/message/submit forms/modify external services; spend money or use paid APIs; access private accounts/authenticated sources; enable new background schedules or materially increase resource budgets.
Approval requests describe action, target, data involved, expected effects, and rollback/undo path. No approval means no execution.

## 7. Local-first runtime and resource controls
Use Android-supported scheduling and obey battery/network constraints. Default research runs only within user-configured budgets; prefer Wi-Fi and charging. Pause on low battery, thermal pressure, low storage, or metered network unless explicitly allowed. Use bounded queues, retries with backoff, caching, and per-domain rate limits. Select the on-device model only after measuring memory and latency. Internet research is optional; cached knowledge remains searchable offline.

## 8. Data architecture
- SourceCatalog: source metadata, authority, freshness, provenance.
- IngestionPipeline: fetch/parse/normalize/chunk/deduplicate.
- KnowledgeStore: documents, passages, lexical and vector indexes.
- RetrievalEngine: hybrid lexical/vector retrieval and reranking.
- EvidenceVerifier: source quality, freshness, independence, and claim support.
- ReasoningCoordinator: task decomposition and tool orchestration.
- ImprovementLab: benchmark sets, experiment versions, regression reports.
- ApprovalCenter: pending requests, approve/reject, audit trail.
- Scheduler: bounded periodic discovery and revalidation.
- ResourceGovernor: network, storage, battery, thermal, and compute budgets.
- AuditLog: event history with timestamps and actor.

## 9. Required test gates
- ingestion: malformed pages, duplicate content, encoding, language, empty extraction;
- provenance: missing dates, redirects, canonical URLs, publisher identity;
- retrieval: relevance, stale data, conflicting sources, citation coverage;
- claim verification: unsupported, partially supported, and contradicted claims;
- security: prompt injection inside pages/files, hostile links, SSRF/private IPs, oversized payloads;
- autonomy: no action beyond budget, no approval bypass, cancellation and pause;
- improvement: benchmark regression, failed canary, rollback, policy tampering;
- Android: low memory/storage, battery saver, offline mode, process death, background limits;
- performance: retrieval latency, indexing throughput, token speed, memory and thermal behavior.

## 10. Delivery order
1. Source catalog and ingestion data model.
2. Safe fetch/parse pipeline with domain throttling and content limits.
3. Local knowledge store and lexical search.
4. Hybrid/vector retrieval after measuring storage and latency.
5. Claim-to-passage verifier and citations in chat.
6. Approval Center and resource governor.
7. Scheduled learning and freshness checks.
8. Improvement Lab with versioned tests and rollback.
9. Optional model adaptation only after reliable benchmarks and explicit approval.

## Current implementation boundary (updated 2026-12-18)
Implemented on the experimental `lime-research-pipeline` branch:
- Source URL canonicalization for HTTPS links, tracking-parameter removal, and stable URL identity.
- A bounded ingestion pipeline with content-type/size/date checks, SHA-256 deduplication, cancellation propagation, and optional refresh of an existing URL.
- SQLite source catalog storing canonical URL, title, publisher, extracted body, content type, content hash, publication date, and fetch timestamp.
- SQLite adapter for source insertion, lookup, content-hash deduplication, and refresh updates.
- User-triggered Android UI for fetching a public HTTPS page, displaying the result, refreshing an existing source, and searching saved web content alongside imported text files.
- A conservative HTTP fetcher with manual HTTPS-only redirects, public-host checks, robots.txt checks, bounded page size/timeouts, and basic HTML text/metadata extraction.
- Unit tests for URL normalization, HTTPS rejection, source deduplication, provenance, content limits, and source refresh.

Still not implemented or not yet verified:
- Automatic internet discovery/search providers and unattended continuous learning.
- Full RFC-compliant robots parsing, comprehensive HTML parsing, PDF/DOCX/OCR ingestion, language detection, chunking, embeddings, vector/hybrid search, and semantic reranking.
- A real claim-to-passage entailment model; the evidence gate must not be mistaken for a truth oracle.
- Scheduled refresh/background jobs, resource governor, Approval Center UI, and the self-improvement lab.
- A working local LLM runtime integrated into chat.
- A passing CI run for the latest source-ingestion commits and testing on the target phone.

This branch is experimental. Do not merge it into `main` or claim an installable APK is ready until the latest CI run completes all unit tests and APK build steps successfully.