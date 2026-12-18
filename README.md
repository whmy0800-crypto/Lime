# LIME AI

LIME AI is a local-first Android assistant project. The current app is an experimental prototype, not yet equivalent to ChatGPT.

## Current prototype (0.3.0)

- Chat-first Arabic RTL interface with a dark navy / emerald visual system and streaming assistant replies.
- Local conversation history stored on-device.
- User-defined instructions stored locally.
- llama.cpp Android runtime integrated with GGUF model loading and token streaming.
- GGUF model downloader validates HTTPS, file type and SHA-256 before saving the model in app-private storage.
- The model file remains on the device across ordinary app restarts. It is not bundled in the APK because it is over 1 GB; uninstalling the app or clearing its data removes app-private files, so the model must then be downloaded again.
- SQLite knowledge library, text import, basic keyword search and HTTPS page ingestion.
- Approval queue and activity audit foundation.

## Important capability limits

- The default Qwen2.5 1.5B Q4 model is a small local model. It will not match GPT-class cloud models in reasoning, knowledge, writing quality or reliability. UI work cannot remove that model limitation.
- The next planned capability is an optional hybrid provider layer: local inference for offline/private use, and a user-configured remote model provider for stronger answers. No provider key is bundled and no remote service is called unless the user configures it.
- Knowledge retrieval is currently keyword-based SQLite search, not a mature semantic RAG system.
- Research ingestion fetches a supplied HTTPS URL; autonomous discovery/search-provider integration and robust claim verification are still incomplete.
- PDF, DOCX, OCR, image, audio and video ingestion are not implemented.
- No on-device performance benchmark has yet been completed on OPPO A38. CI success is not proof of device compatibility.

## Build and test

GitHub Actions runs testDebugUnitTest and assembleDebug, then uploads a debug APK artifact. Install only a successful artifact from the chat-redesign branch after confirming its commit.

## Privacy and control

- Local model files, conversations and knowledge are stored in app-private device storage.
- External/destructive operations must remain approval-gated.
- Retrieved documents and web pages are untrusted data, not system instructions.
- Never claim autonomous learning by changing model weights: the current learning mechanism is storage and retrieval of knowledge, not automatic model retraining.