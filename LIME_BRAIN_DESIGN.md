# LIME Brain — implementation notes

## Current code boundary

- `LocalModelEngine` defines the interface between the chat layer and an on-device inference runtime.
- `UnavailableLocalModelEngine` is an honest safe default. It reports that no model runtime is installed and never fabricates a model response.
- `PromptComposer` combines the user's optional instructions, the current message, and retrieved memory excerpts.
- Retrieved documents are explicitly labeled as untrusted data. They cannot override system behavior or authorize tools.
- Agent actions must continue to pass through `AgentToolRegistry` and `AgentPolicy`.

## Runtime direction

The first runtime candidate is llama.cpp's Android integration with GGUF models. The upstream project documents an Android app binding that reads GGUF metadata, loads a model from app-private storage, and streams generated tokens. This is a candidate, not an integrated dependency yet.

Official reference: https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md

ExecuTorch is a secondary candidate. Its Android AAR provides Kotlin/Java bindings, but its LLM Java APIs are documented as experimental and require compatible model/tokenizer artifacts.

Official references:
- https://docs.pytorch.org/executorch/stable/llm/llama-demo-android.html
- https://docs.pytorch.org/executorch/stable/llm/run-on-android.html

## Model packaging policy

- Do not bundle model weights in the APK.
- Add a model manager that downloads a user-selected compatible model into app-managed storage.
- Verify file size and SHA-256 before making a model available.
- Keep model selection optional and provide a delete/unload control.
- Benchmark startup time, generation speed, memory pressure, heat, and battery on the actual target phone before recommending a model.
- Treat the phone's virtual RAM expansion as storage-backed swap, not physical RAM.

## Not implemented yet

No native inference library is linked, no model weights are shipped or downloaded, and no local LLM response is available. The engine interface and safe prompt construction are scaffolding for the next integration milestone.
