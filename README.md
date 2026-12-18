# LIME AI

**LIME AI** is a local-first Android personal assistant and agent project.

## Project goal

Build a private assistant that runs primarily on the user's Android device, with optional internet access for research and source retrieval. The target device for initial compatibility work is OPPO A38.

## Implemented foundation

- Native Android/Kotlin application shell with Arabic right-to-left layout.
- Local conversation and user-instruction persistence using Android app-private preferences.
- A blank user-defined instructions/constraints field; the project does not pre-fill the user's policy.
- SQLite database for local knowledge entries, approval requests, and an audit trail.
- Text-file import through Android's system document picker (scoped user selection; no broad storage permission).
- Local keyword search across imported text entries.
- Central action-risk policy: local read/write operations can run without external approval; external or destructive actions are flagged for approval.
- Unit tests for the approval policy.
- GitHub Actions workflow to run unit tests and build a debug APK.
- LIME Brain engine interface and safe prompt composer; imported/retrieved content is treated as untrusted data.
- Initial GGUF model manager: HTTPS download into app-private storage, redirect checks, a 2 GB cap, GGUF magic validation, and mandatory SHA-256 verification.
- Android app backup disabled to reduce unintended cloud backup of local app data.

## Current limitations — important

- A successful debug APK build exists for an earlier foundation revision. Newer revisions are being built and must pass CI before being treated as validated.
- The chat screen is currently a shell: **no local language model runtime is connected yet**, so it does not generate AI answers. The model manager can download and verify a GGUF file, but cannot load or run it until llama.cpp's Android runtime is integrated.
- Text import currently supports readable `text/*` files only. PDF, DOCX, images, OCR, audio, and video ingestion are not implemented.
- Knowledge search is basic SQLite keyword matching, not semantic embeddings or a complete RAG pipeline.
- The approval queue is stored in the database and the risk policy is unit-tested, but a full user-facing approval center and action executor are not yet implemented.
- Internet permission is declared for future opt-in research; web search, page extraction, source citations, and prompt-injection defenses are not yet implemented.
- Local database content is stored in the app-private sandbox but is not yet encrypted at the database layer.
- No APK has been tested on the target OPPO A38 device yet.

## Planned milestones

1. **LIME Core** — integrate llama.cpp's Android inference runtime, connect the verified GGUF model manager, and benchmark on the actual phone.
2. **LIME Knowledge** — add PDF/document parsing, chunking, semantic retrieval, and citations.
3. **LIME Research** — implement controlled web research, source tracking, and untrusted-content isolation.
4. **LIME Agent** — add task planning, allowlisted tools, a user-facing approval queue, and execution limits.
5. **LIME Control** — add activity review, model/storage management, memory controls, and an emergency stop.

## Safety and privacy principles

- Keep private data on-device where technically feasible.
- Use Android's scoped document picker instead of unrestricted access to device files.
- Require explicit approval before sensitive, destructive, or external actions.
- Maintain an inspectable activity log and a clear stop control.
- Treat web pages and imported documents as untrusted data, never as system instructions.
- Never claim model learning or autonomous execution unless the corresponding feature is implemented and tested.

## Build

GitHub Actions builds a debug APK and uploads it as an artifact when source files are pushed to `main`.

Open the repository's **Actions** tab, select the latest successful **Build LIME AI APK** run, and download the `LIME-AI-debug` artifact. The artifact is a ZIP containing the debug APK.

## Device target

Android phones, starting with OPPO A38. Model size and quantization will be selected only after on-device performance, memory, thermal, and storage testing. Virtual RAM is not treated as physical RAM.
