import { request, type FullConfig } from '@playwright/test';
import { OWNER_EMAIL } from './accounts';
import { startGoogleStub } from './google-stub';
import { clearMailbox, waitForSignInEmail } from './mailbox';

export const OWNER_STATE = 'e2e/.auth/owner.json';

// Every other spec runs signed in as the owner, whose account the API seeds.
export default async function globalSetup(config: FullConfig) {
  const googleStub = await startGoogleStub();
  const baseURL = config.projects[0]?.use.baseURL ?? 'http://localhost:3000';
  const api = await request.newContext({
    baseURL,
    extraHTTPHeaders: { origin: new URL(baseURL).origin, 'x-forwarded-for': '10.77.0.1' },
  });
  await clearMailbox(OWNER_EMAIL);
  const start = await api.post('/api/auth/email/start', { data: { email: OWNER_EMAIL } });
  if (!start.ok()) throw new Error(`Sign-in start answered ${String(start.status())}`);
  const { code } = await waitForSignInEmail(OWNER_EMAIL);
  const verify = await api.post('/api/auth/email/verify', { data: { email: OWNER_EMAIL, code } });
  if (!verify.ok()) throw new Error(`Sign-in verify answered ${String(verify.status())}`);
  await api.storageState({ path: OWNER_STATE });
  await api.dispose();
  return googleStub.stop;
}
