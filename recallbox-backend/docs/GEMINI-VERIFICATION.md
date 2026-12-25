# Gemini API verification record

Checked on **2026-11-26** against Google's public documentation (ai.google.dev). **No live call has been made** (no API key was available in the build environment), so everything below is "matches the documentation", not "works".

## Confirmed in Google's docs
| Item | Finding | Used as |
|---|---|---|
| `gemini-3.8-flash` | Listed as the current stable Flash model. | Assistant default |
| `gemini-3.5-flash-lite` | Listed as stable. | Summary/tag default |
| `gemini-embedding-001` | GA embedding model; `outputDimensionality` supports 1536; vectors below 3072 dimensions are **not** pre-normalised; input limit 2048 tokens. | Embedding default, 1536 dims, normalised by `EmbeddingMath` |
| Endpoints | `POST /v1beta/models/{model}:generateContent`, `:embedContent`, `:batchEmbedContents`; key in the `x-goog-api-key` header. | `GeminiClient` |
| Embedding request | Task types `RETRIEVAL_DOCUMENT` / `RETRIEVAL_QUERY`. The current reference puts `taskType`/`outputDimensionality` inside **`embedContentConfig`** and marks the old top-level fields deprecated. | Default `EMBED_CONTENT_CONFIG`, automatic one-time fallback to the deprecated style |
| Structured output | Current docs: `generationConfig.responseFormat.text{mimeType,schema}`; older SDK samples use `responseMimeType` + `responseJsonSchema`. | Default `RESPONSE_FORMAT`, automatic one-time fallback to `LEGACY` |
| Sampling | Gemini 3.x+ migration notes: `temperature/topP/topK` are deprecated/ignored. | Never sent |
| API surface | Google now promotes the *Interactions API* in new quickstarts but `generateContent` remains documented/supported. | `generateContent` |

## Not confirmed (read before relying on it)
- **Free-tier availability and rate limits** could only be found in third-party articles (not on an official per-model page). They disagree with each other and reportedly change without notice. Reported figures: roughly 5-15 requests/minute and low daily caps for Flash-class models, around 100 requests/minute for embeddings. **Check your own AI Studio rate-limit page**, then set `GEMINI_SUMMARY_RPM`, `GEMINI_ASSISTANT_RPM`, `GEMINI_EMBEDDING_RPM`. Defaults (10 / 5 / 60) are deliberately conservative.
- Whether `gemini-3.5-flash-lite` / `gemini-3.8-flash` accept `responseFormat` (the docs' support table I could read predates them). The automatic fallback exists for exactly this reason.
- `gemini-embedding-001` retirement: a third-party source gives 14 May 2028. Switching models means a new `GEMINI_EMBEDDING_MODEL`, possibly new dimensions (migration + re-embed; `DatabaseVerifier` fails fast on a mismatch).
- Free-tier data use: Google's terms say free-tier prompts/responses may be used to improve products. Use a paid key for sensitive content.

## First live check (≈ 2 minutes)
1. Set `GEMINI_API_KEY`, start the backend, sign in, save a note.
2. Watch the log: a successful chain shows the resource going `QUEUED → PROCESSING → READY`. A warning "Structured-output request rejected … retrying" or "Embedding request rejected … retrying" tells you which fallback style the API needed.
3. `GET /api/v1/resources/{id}` should show a three-bullet `summary` and tags; `POST /api/v1/search/semantic` should return it.
