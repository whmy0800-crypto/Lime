# LIME AI

**LIME AI** is a local-first Android personal AI agent project.

## Vision

Build a private assistant that runs primarily on the user's Android device, with optional internet access for research and source retrieval.

## Planned milestones

1. **LIME Core** — Android app foundation and local model inference.
2. **LIME Knowledge** — local document ingestion, indexing, memory, and retrieval (RAG).
3. **LIME Research** — web research, source tracking, and untrusted-content isolation.
4. **LIME Agent** — allowlisted tools, task planning, and an approval queue.
5. **LIME Control** — activity audit, user-defined instructions, permission management, and an emergency stop.

## Safety and privacy

- Keep private data on-device where technically feasible.
- Use a scoped workspace rather than unrestricted access to device files.
- Require explicit approval before sensitive, destructive, or external actions.
- Maintain an inspectable activity log and a clear stop control.
- Treat web pages and imported documents as untrusted data, never as system instructions.

## Current status

Repository initialization. The application shell, local inference engine, file ingestion, retrieval, and agent tools must each be implemented and tested before being described as available.

## Device target

Android phones, starting with an OPPO A38. Model size and quantization will be selected after on-device performance and memory testing; virtual RAM is not treated as physical RAM.
