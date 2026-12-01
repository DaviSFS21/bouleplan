import { expect, type Browser, type BrowserContext, type Page } from '@playwright/test';
import { clearMailbox, waitForSignInEmail } from './mailbox';

export const OWNER_EMAIL = process.env.E2E_OWNER_EMAIL ?? 'owner@example.test';
export const ANA = 'ana@example.test';
export const BRUNO = 'bruno@example.test';

export const SIGNED_OUT = { cookies: [], origins: [] };

let hop = 0;

// The API trusts X-Forwarded-For from the local web server, so each sign-in gets its own address
// and the per-address limits (10 verifications in 15 minutes) never trip on a whole test run.
export function nextAddress(): string {
  hop += 1;
  return `10.77.${String(process.pid % 250)}.${String(hop)}`;
}

export async function newSignedOutContext(browser: Browser): Promise<BrowserContext> {
  return browser.newContext({
    storageState: SIGNED_OUT,
    extraHTTPHeaders: { 'x-forwarded-for': nextAddress() },
  });
}

// The page's own alerts: Next.js keeps an empty one for route announcements.
export function alertOf(page: Page) {
  return page.locator('[role="alert"]:not(#__next-route-announcer__)');
}

export async function requestLink(page: Page, email: string, { visit = true } = {}) {
  await clearMailbox(email);
  if (visit) await page.goto('/entrar');
  await page.getByLabel('E-mail').fill(email);
  await page.getByRole('button', { name: 'Receber link de acesso' }).click();
  await expect(
    page.getByRole('heading', { level: 1, name: `Enviamos um link para ${email}` }),
  ).toBeVisible();
}

// Signs in through the page, with the code read from the mailbox; a first sign-in names the user.
export async function signInWithCode(page: Page, email: string, name?: string) {
  await requestLink(page, email);
  const { code } = await waitForSignInEmail(email);
  await page.getByLabel('Código de 6 números').fill(code);
  await page.getByRole('button', { name: 'Entrar' }).click();
  const naming = page.getByRole('heading', { level: 1, name: 'Como podemos te chamar?' });
  const board = page.getByRole('button', { name: 'Menu da conta' });
  await expect(naming.or(board)).toBeVisible();
  if (await naming.isVisible()) {
    if (name) await page.getByLabel('Nome').fill(name);
    await page.getByRole('button', { name: 'Continuar' }).click();
  }
  await expect(board).toBeVisible();
}
