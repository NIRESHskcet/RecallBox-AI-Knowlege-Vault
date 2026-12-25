# RecallBox Frontend

React 18 + TypeScript + Vite + React Router + Tailwind. Runs standalone on an in-browser **mock API**, and is prepared for the future Spring Boot backend.

## Quick start
```bash
npm install
cp .env.example .env      # VITE_USE_MOCK_API=true by default
npm run dev               # http://localhost:5173
```
Sign in with **Continue with Google** (mock mode simulates the handshake). Mock data lives in your browser's localStorage (`recallbox.mock.db.v1`); clear it to reset.

## Scripts
| Command | What it does |
|---|---|
| `npm run dev` | dev server |
| `npm run build` | type-check + production build |
| `npm run test` | unit tests (Vitest) |
| `python3 e2e/smoke_test.py` | Playwright smoke + responsive overflow test (needs `npx vite preview --port 4173` running; `pip install playwright`) |

## Mock vs real API
`.env`:
```
VITE_API_BASE_URL=http://localhost:8080/api/v1
VITE_USE_MOCK_API=true   # false = call the backend
```
The switch is in `src/services/index.ts`. Mock services (`src/mocks/`) are never used when the flag is false. In mock mode an orange banner is always visible, summaries are labelled `[MOCK]`, and assistant answers say no AI model was called.

## Structure
See `docs/backend-integration-handoff.md` (architecture, endpoints per page, DTO mapping, auth, CORS, and **section 17: contradictions in the source documents**).

## Known limits
- Google sign-in only (documents define no password login/registration).
- Screenshot upload UI validates files but cannot submit (no upload endpoint in the contract).
- Profile is read-only (no update endpoint). No export, devices or AI-tagging toggle.
- Some calls use endpoints that exist only in `rest-api-contracts.md` (marked in `src/services/real/index.ts`).
