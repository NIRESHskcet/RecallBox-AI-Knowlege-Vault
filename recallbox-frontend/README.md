# RecallBox Frontend

React 18 · TypeScript · Vite · React Router · Tailwind CSS.

Modern web UI for the **RecallBox** AI Personal Knowledge Management system, deployed on **Vercel** and connected to the live Spring Boot + `pgvector` backend on **Render**.

- **Live App:** [recall-box-ai-knowlege-vault.vercel.app](https://recall-box-ai-knowlege-vault.vercel.app)
- **Live Backend API:** `https://recallbox-ai-knowlege-vault.onrender.com/api/v1`

---

## Key Features

- **Resource Management:** Save links and notes, view AI-generated summaries, organize into **Collections**, and bookmark **Favorites**.
- **RAG Knowledge Assistant:** Interactive chat interface grounded in your saved vault with source citations and conversation history.
- **Google OAuth 2.0 Sign-In:** Secure authentication with JWT access tokens and cross-site HttpOnly refresh-token cookies.
- **Dynamic API / Mock Mode Toggle:** Switch cleanly between the live Spring Boot backend (`VITE_USE_MOCK_API=false`) and an in-browser mock API (`VITE_USE_MOCK_API=true`).
- **Responsive Design:** Built with Tailwind CSS for desktop and mobile viewports.

---

## 1. Quick Start (Local Development)

```bash
npm install
cp .env.example .env
npm run dev               # http://localhost:5173
```

### Connect to Live Backend or Local Spring Boot
In `.env`:
```env
# Local backend
VITE_API_BASE_URL=http://localhost:8080/api/v1
VITE_USE_MOCK_API=false
```
- **Real Backend (`VITE_USE_MOCK_API=false`):** Connects directly to your Spring Boot API (local or Render).
- **Mock Mode (`VITE_USE_MOCK_API=true`):** Runs standalone using `localStorage` (`recallbox.mock.db.v1`). An orange banner is displayed, summaries are labelled `[MOCK]`, and no AI model is called.

---

## 2. Scripts

| Command | What it does |
| :--- | :--- |
| `npm run dev` | Starts the Vite development server |
| `npm run build` | Type-checks and builds the production bundle |
| `npm run test` | Runs unit tests (Vitest) |
| `python3 e2e/smoke_test.py` | Playwright smoke & responsive overflow test (requires `npx vite preview --port 4173`) |

---

## 3. Deployment (Vercel)

This frontend is deployed on **Vercel** with the following production configuration:

- **Environment Variables:**
  - `VITE_API_BASE_URL` = `https://recallbox-ai-knowlege-vault.onrender.com/api/v1`
  - `VITE_USE_MOCK_API` = `false`
- **SPA Routing (`vercel.json`):** Includes a rewrite rule routing all paths (such as `/app/assistant` and `/auth/callback`) to `index.html` to prevent 404 errors on page refresh.

---

## 4. Structure

The API/mock switch lives in `src/services/index.ts`. Mock services (`src/mocks/`) are completely bypassed when `VITE_USE_MOCK_API=false`.

See `docs/backend-integration-handoff.md` for architecture details, endpoints per page, DTO mapping, auth flow, and CORS notes.

---

## 5. Known Limits

- Google OAuth 2.0 sign-in only (no password-based login/registration).
- Screenshot upload UI validates files client-side but does not submit to an upload endpoint.
- Profile page is read-only.