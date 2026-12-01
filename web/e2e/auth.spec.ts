import { expect, test, type Page } from '@playwright/test';
import {
  ANA,
  BRUNO,
  SIGNED_OUT,
  alertOf,
  OWNER_EMAIL,
  newSignedOutContext,
  requestLink,
  signInWithCode,
} from './accounts';
import { expectNoSeriousViolations } from './axe';
import { seedInitiative } from './api-seed';
import { signInToGoogleAs } from './google-stub';
import { clearMailbox, mailCount, waitForSignInEmail } from './mailbox';
import { resetDatabase } from './reset-database';

const VIEWPORTS = [
  { name: 'desktop', size: { width: 1280, height: 800 }, touch: false },
  { name: 'phone', size: { width: 390, height: 844 }, touch: true },
] as const;

test.beforeEach(async () => {
  await resetDatabase();
});

async function signedOutPage(browser: Parameters<typeof newSignedOutContext>[0]) {
  const context = await newSignedOutContext(browser);
  return { context, page: await context.newPage() };
}

async function expectSignedOut(page: Page) {
  const me = await page.request.get('/api/auth/me');
  expect(me.status()).toBe(401);
}

test.describe('signed out', () => {
  test.use({ storageState: SIGNED_OUT });

  test('an app page sends the visitor to sign in and comes back after the code', async ({
    browser,
  }) => {
    const { context, page } = await signedOutPage(browser);

    await page.goto('/semana');
    await expect(page).toHaveURL(/\/entrar\?volta=%2Fsemana$/);
    await requestLink(page, ANA, { visit: false });
    const { code } = await waitForSignInEmail(ANA);
    const field = page.getByLabel('Código de 6 números');
    await expect(field).toHaveAttribute('inputmode', 'numeric');
    await expect(field).toHaveAttribute('autocomplete', 'one-time-code');
    await field.fill(code);
    await page.getByRole('button', { name: 'Entrar' }).click();

    await expect(
      page.getByRole('heading', { level: 1, name: 'Como podemos te chamar?' }),
    ).toBeVisible();
    await expect(page.getByLabel('Nome')).toHaveValue('ana');
    await page.getByLabel('Nome').fill('Ana Souza');
    await page.getByRole('button', { name: 'Continuar' }).click();

    await expect(page).toHaveURL(/\/semana$/);
    await page.getByRole('button', { name: 'Menu da conta' }).click();
    await expect(page.getByRole('menu')).toContainText('Ana Souza');
    await expect(page.getByRole('menu')).toContainText(ANA);
    await context.close();
  });

  test('a wrong code is refused with a message and can be tried again', async ({ browser }) => {
    const { context, page } = await signedOutPage(browser);

    await requestLink(page, ANA);
    const { code } = await waitForSignInEmail(ANA);
    const wrong = code === '000000' ? '111111' : '000000';
    await page.getByLabel('Código de 6 números').fill(wrong);
    await page.getByRole('button', { name: 'Entrar' }).click();

    await expect(alertOf(page)).toContainText('Esse código ou link não é válido');
    await page.getByLabel('Código de 6 números').fill(code);
    await page.getByRole('button', { name: 'Entrar' }).click();
    await expect(
      page.getByRole('heading', { level: 1, name: 'Como podemos te chamar?' }),
    ).toBeVisible();
    await context.close();
  });

  test('the link only asks for confirmation when opened, and signs in on Entrar', async ({
    browser,
  }) => {
    const { context, page } = await signedOutPage(browser);

    await requestLink(page, BRUNO);
    const { link } = await waitForSignInEmail(BRUNO);
    await page.goto(link);
    await page.reload();

    await expect(page.getByRole('heading', { level: 1, name: 'Confirmar o acesso' })).toBeVisible();
    expect((await page.request.get('/api/auth/me')).status()).toBe(401);
    await page.getByRole('button', { name: 'Entrar' }).click();
    await expect(
      page.getByRole('heading', { level: 1, name: 'Como podemos te chamar?' }),
    ).toBeVisible();
    await page.getByRole('button', { name: 'Continuar' }).click();

    await expect(page.getByRole('button', { name: 'Menu da conta' })).toBeVisible();
    await expect(page).toHaveURL(/\/$/);
    await context.close();
  });

  test('a link that was already used says so and offers a new one', async ({ browser }) => {
    const { context, page } = await signedOutPage(browser);
    await requestLink(page, BRUNO);
    const { link } = await waitForSignInEmail(BRUNO);
    await page.goto(link);
    await page.getByRole('button', { name: 'Entrar' }).click();
    await page.getByRole('button', { name: 'Continuar' }).click();
    await expect(page.getByRole('button', { name: 'Menu da conta' })).toBeVisible();

    const other = await newSignedOutContext(browser);
    const again = await other.newPage();
    await again.goto(link);
    await again.getByRole('button', { name: 'Entrar' }).click();

    await expect(alertOf(again)).toContainText('Esse código ou link');
    await expect(again.getByRole('link', { name: 'Pedir um novo link' })).toBeVisible();
    await other.close();
    await context.close();
  });

  test('an email without an invite gets the same message and no email arrives', async ({
    browser,
  }) => {
    const { context, page } = await signedOutPage(browser);
    const stranger = 'stranger@example.test';
    await clearMailbox(stranger);

    await page.goto('/entrar');
    await page.getByLabel('E-mail').fill(stranger);
    await page.getByRole('button', { name: 'Receber link de acesso' }).click();

    await expect(
      page.getByRole('heading', { level: 1, name: `Enviamos um link para ${stranger}` }),
    ).toBeVisible();
    await page.waitForTimeout(1500);
    expect(await mailCount(stranger)).toBe(0);
    await context.close();
  });

  test('Google sign-in is offered only when the API has it configured', async ({ page }) => {
    const config = page.waitForResponse('**/api/auth/config');
    await page.goto('/entrar');
    const { googleEnabled } = (await (await config).json()) as { googleEnabled: boolean };

    await expect(page.getByRole('link', { name: 'Entrar com Google' })).toHaveCount(
      googleEnabled ? 1 : 0,
    );
  });

  test('visiting an app page signed out lands on sign-in, remembering where to come back to', async ({
    page,
  }) => {
    await page.goto('/semana');
    await expect(page).toHaveURL(/\/entrar\?volta=%2Fsemana$/);
    await page.goto('/conta');
    await expect(page).toHaveURL(/\/entrar\?volta=%2Fconta$/);
    await page.goto('/');
    await expect(page).toHaveURL(/\/entrar$/);
    await expect(page.getByRole('heading', { level: 1, name: 'Entrar' })).toBeVisible();
  });

  test('a return path to another site is ignored after signing in', async ({ browser }) => {
    const { context, page } = await signedOutPage(browser);
    await page.goto('/entrar?volta=%2F%09%2Fevil.example%2Fphish');
    await requestLink(page, ANA, { visit: false });
    const { code } = await waitForSignInEmail(ANA);
    await page.getByLabel('Código de 6 números').fill(code);
    await page.getByRole('button', { name: 'Entrar' }).click();
    await page.getByRole('button', { name: 'Continuar' }).click();

    await expect(page.getByRole('button', { name: 'Menu da conta' })).toBeVisible();
    expect(new URL(page.url()).origin).toBe(
      new URL(process.env.E2E_BASE_URL ?? 'http://localhost:3000').origin,
    );
    await context.close();
  });

  test('a failed Google sign-in says so', async ({ page }) => {
    await page.goto('/entrar?erro=google');

    await expect(alertOf(page)).toContainText('Não foi possível entrar com o Google.');
  });

  test('a turned-away Google sign-in explains the invite rule', async ({ page }) => {
    await page.goto('/entrar?erro=convite');

    await expect(alertOf(page)).toContainText('não tem convite');
  });
});

test.describe('sessions', () => {
  test.use({ storageState: SIGNED_OUT });

  test('signing out ends the session and the guard asks for a new one', async ({ browser }) => {
    const { context, page } = await signedOutPage(browser);
    await signInWithCode(page, ANA, 'Ana');

    await page.getByRole('button', { name: 'Menu da conta' }).click();
    await page.getByRole('menuitem', { name: 'Sair' }).click();

    await expect(page).toHaveURL(/\/entrar$/);
    await expectSignedOut(page);
    await page.goto('/semana');
    await expect(page).toHaveURL(/\/entrar\?volta=%2Fsemana$/);
    await context.close();
  });

  test('signing out everywhere ends the other devices too', async ({ browser }) => {
    const { context, page } = await signedOutPage(browser);
    await signInWithCode(page, BRUNO, 'Bruno');
    const otherDevice = await browser.newContext({ storageState: await context.storageState() });
    const other = await otherDevice.newPage();
    await other.goto('/');
    await expect(other.getByRole('button', { name: 'Menu da conta' })).toBeVisible();

    await page.goto('/conta');
    await page.getByRole('button', { name: 'Sair de todos os aparelhos' }).click();

    await expect(page).toHaveURL(/\/entrar$/);
    await other.reload();
    await expect(other).toHaveURL(/\/entrar/);
    await otherDevice.close();
    await context.close();
  });

  test('the account page renames, and the new name shows in the menu', async ({ browser }) => {
    const { context, page } = await signedOutPage(browser);
    await signInWithCode(page, ANA, 'Ana');

    await page.goto('/conta');
    await expect(page.getByText(ANA, { exact: true })).toBeVisible();
    const name = page.getByRole('textbox', { name: 'Nome' });
    await name.fill('Aninha');
    await name.press('Enter');
    await page.getByRole('button', { name: 'Menu da conta' }).click();

    await expect(page.getByRole('menu')).toContainText('Aninha');
    await context.close();
  });

  test('deleting the account signs out with a notice, and signing in again cancels it', async ({
    browser,
  }) => {
    const { context, page } = await signedOutPage(browser);
    await signInWithCode(page, ANA, 'Ana');
    await page.goto('/conta');

    await page.getByRole('button', { name: 'Excluir conta' }).click();
    const dialog = page.getByRole('alertdialog', { name: 'Excluir sua conta?' });
    await expect(dialog).toContainText('30 dias');
    await expect(dialog.getByRole('button', { name: 'Cancelar' })).toBeFocused();
    await dialog.getByRole('button', { name: 'Excluir minha conta' }).click();

    await expect(page).toHaveURL(/\/entrar\?aviso=conta-excluida$/);
    await expect(page.getByText(/Sua conta foi excluída/)).toBeVisible();
    await expectSignedOut(page);

    await signInWithCode(page, ANA);
    expect((await page.request.get('/api/auth/me')).status()).toBe(200);
    await context.close();
  });
});

test.describe('Google sign-in through the stub', () => {
  test.use({ storageState: SIGNED_OUT });

  test.beforeEach(async ({ page }) => {
    const config = await page.request.get('/api/auth/config');
    const { googleEnabled } = (await config.json()) as { googleEnabled: boolean };
    // CI configures Google, so a missing client there is a slip, not a reason to skip.
    if (process.env.CI) expect(googleEnabled).toBe(true);
    else test.skip(!googleEnabled, 'The API has no Google client configured.');
  });

  test('an invited email gets an account named by Google and lands on the board', async ({
    browser,
  }) => {
    const { context, page } = await signedOutPage(browser);
    await signInToGoogleAs({ sub: 'google-ana', email: ANA, name: 'Ana do Google' });

    await page.goto('/api/auth/google/start');

    await expect(page).toHaveURL(/\/$/);
    await page.getByRole('button', { name: 'Menu da conta' }).click();
    await expect(page.getByRole('menu')).toContainText('Ana do Google');
    await expect(page.getByRole('menu')).toContainText(ANA);
    await context.close();
  });

  test('an email without an invite is turned away with the invite message', async ({ browser }) => {
    const { context, page } = await signedOutPage(browser);
    await signInToGoogleAs({ sub: 'google-stranger', email: 'stranger@example.test', name: 'X' });

    await page.goto('/api/auth/google/start');

    await expect(page).toHaveURL(/\/entrar\?erro=convite$/);
    await expect(alertOf(page)).toContainText('não tem convite');
    await context.close();
  });

  test('the owner’s email links Google to the owner account and shows its data', async ({
    browser,
  }) => {
    const owner = await browser.newContext({ storageState: 'e2e/.auth/owner.json' });
    await seedInitiative((await owner.newPage()).request, 'Reforma do dono', [{ title: 'Pintar' }]);
    await owner.close();
    const { context, page } = await signedOutPage(browser);
    await signInToGoogleAs({ sub: 'google-owner', email: OWNER_EMAIL, name: 'Dono' });

    await page.goto('/api/auth/google/start');

    await expect(page).toHaveURL(/\/$/);
    await expect(page.getByRole('navigation', { name: 'Iniciativas' })).toContainText(
      'Reforma do dono',
    );
    await context.close();
  });
});

test.describe('isolation', () => {
  test.use({ storageState: SIGNED_OUT });

  test('two accounts never see each other’s initiatives', async ({ browser }) => {
    const ana = await signedOutPage(browser);
    const bruno = await signedOutPage(browser);
    await signInWithCode(ana.page, ANA, 'Ana');
    await signInWithCode(bruno.page, BRUNO, 'Bruno');

    const { initiativeId } = await seedInitiative(ana.page.request, 'Horta da Ana', [
      { title: 'Plantar alface' },
    ]);
    await seedInitiative(bruno.page.request, 'Oficina do Bruno', [{ title: 'Afiar serra' }]);
    await ana.page.goto('/');
    await bruno.page.goto('/');

    const anaIndex = ana.page.getByRole('navigation', { name: 'Iniciativas' });
    const brunoIndex = bruno.page.getByRole('navigation', { name: 'Iniciativas' });
    await expect(anaIndex).toContainText('Horta da Ana');
    await expect(anaIndex).not.toContainText('Oficina do Bruno');
    await expect(brunoIndex).toContainText('Oficina do Bruno');
    await expect(brunoIndex).not.toContainText('Horta da Ana');
    const peek = await bruno.page.request.get(`/api/initiatives/${initiativeId}`);
    expect(peek.status()).toBe(404);
    await ana.context.close();
    await bruno.context.close();
  });
});

for (const { name, size, touch } of VIEWPORTS) {
  test.describe(`accessibility at ${name} size`, () => {
    test.use({ viewport: size, hasTouch: touch, storageState: SIGNED_OUT });

    test('the sign-in pages have no serious violations', async ({ browser }) => {
      const { context, page } = await signedOutPage(browser);

      await page.goto('/entrar');
      await expect(page.getByRole('heading', { level: 1, name: 'Entrar' })).toBeVisible();
      await expectNoSeriousViolations(page);

      await page.goto('/entrar?erro=convite');
      await expect(alertOf(page)).toBeVisible();
      await expectNoSeriousViolations(page);

      await requestLink(page, ANA);
      await expectNoSeriousViolations(page);

      await page.goto('/entrar/confirmar?token=unused');
      await expect(page.getByRole('button', { name: 'Entrar' })).toBeVisible();
      await expectNoSeriousViolations(page);
      await context.close();
    });

    test('the first-sign-in step has no serious violations', async ({ browser }) => {
      const { context, page } = await signedOutPage(browser);
      await requestLink(page, ANA);
      const { code } = await waitForSignInEmail(ANA);
      await page.getByLabel('Código de 6 números').fill(code);
      await page.getByRole('button', { name: 'Entrar' }).click();

      await expect(
        page.getByRole('heading', { level: 1, name: 'Como podemos te chamar?' }),
      ).toBeVisible();
      await expectNoSeriousViolations(page);
      await context.close();
    });
  });

  test.describe(`signed-in accessibility at ${name} size`, () => {
    test.use({ viewport: size, hasTouch: touch });

    test('the account page, its menu and its dialog have no serious violations', async ({
      page,
    }) => {
      await page.goto('/conta');
      await expect(page.getByRole('heading', { level: 1, name: 'Minha conta' })).toBeVisible();
      await expectNoSeriousViolations(page);

      await page.getByRole('button', { name: 'Menu da conta' }).click();
      await expect(page.getByRole('menu')).toBeVisible();
      await expectNoSeriousViolations(page);
      await page.keyboard.press('Escape');

      await page.getByRole('button', { name: 'Excluir conta' }).click();
      await expect(page.getByRole('alertdialog')).toBeVisible();
      await expectNoSeriousViolations(page);
    });
  });
}
