# LIME AI

LIME AI is a local-first Android assistant project. The current app is an experimental prototype, not yet equivalent to ChatGPT.

## Current prototype (0.4.0)

- Chat-first Arabic RTL interface with a dark navy / emerald visual system and streaming assistant replies.
- Local conversation history stored on-device.
- User-defined instructions stored locally.
- llama.cpp Android runtime integrated with GGUF model loading and token streaming.
- Default local model: Qwen2.5 3B Instruct Q4_K_M (~2.1 GB). The downloader validates HTTPS, GGUF file signature, available storage and SHA-256 before saving in app-private storage.
- The model file remains on the device across ordinary app restarts. It is not bundled in the APK because it is over 1 GB; uninstalling the app or clearing its data removes app-private files, so the model must then be downloaded again.
- SQLite knowledge library, text import, basic keyword search and HTTPS page ingestion.
- Approval queue and activity audit foundation.

## Important capability limits

- The default Qwen2.5 3B Instruct Q4_K_M model is a compact local model. It will not match GPT-class cloud models in reasoning, knowledge, writing quality or reliability. UI work cannot remove that model limitation.
- An initial optional hybrid provider path is implemented: local inference or a user-configured OpenAI-compatible HTTPS streaming endpoint. Cloud mode requires an explicit per-message confirmation. Only the current message is sent; previous conversation history, local memories and imported files are excluded from cloud requests. The API key is encrypted with an Android Keystore AES-GCM key; no key is bundled.
- Knowledge retrieval is currently keyword-based SQLite search, not a mature semantic RAG system.
- Research ingestion fetches a supplied HTTPS URL; autonomous discovery/search-provider integration and robust claim verification are still incomplete.
- PDF, DOCX, OCR, image, audio and video ingestion are not implemented.
- Cloud fallback is routed to the local model when connectivity or provider configuration is unavailable, provided the local model is loaded. A provider error after streaming has begun is surfaced rather than silently mixing partial answers.
- The cloud adapter has not yet been validated against a live paid provider account. API usage may incur charges according to the provider. The local model and app have not been benchmarked on OPPO A38; CI success is not proof of device compatibility.

## Build and test

GitHub Actions runs testDebugUnitTest and assembleDebug, then uploads a debug APK artifact. Install only a successful artifact from the lime-hybrid-validation branch after confirming its commit.

## Privacy and control

- Local model files, conversations and knowledge are stored in app-private device storage.
- External/destructive operations must remain approval-gated.
- Retrieved documents and web pages are untrusted data, not system instructions.
- Never claim autonomous learning by changing model weights: the current learning mechanism is storage and retrieval of knowledge, not automatic model retraining.