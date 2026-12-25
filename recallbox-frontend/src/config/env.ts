/** All environment-specific configuration lives here. Never read import.meta.env elsewhere. */
const raw = import.meta.env;

export const env = {
  apiBaseUrl: ((raw.VITE_API_BASE_URL as string | undefined) ?? 'http://localhost:8080/api/v1').replace(/\/+$/, ''),
  useMockApi: String(raw.VITE_USE_MOCK_API ?? 'true').toLowerCase() === 'true',
} as const;
