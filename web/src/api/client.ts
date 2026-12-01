import createClient, { type Middleware } from 'openapi-fetch';
import { toApiError } from './problem';
import type { paths } from './schema';
import { redirectToSignIn } from './session-redirect';

// Any call can find the session gone (expired, signed out elsewhere), whatever screen made it.
export const signInOnUnauthorized: Middleware = {
  onResponse({ response }) {
    if (response.status === 401) redirectToSignIn();
  },
};

export const api = createClient<paths>({ baseUrl: '/api' });
api.use(signInOnUnauthorized);

export async function unwrap<T>(
  request: Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<T> {
  const { data, error, response } = await request;
  if (!response.ok) throw toApiError(error, response);
  return data as T;
}
