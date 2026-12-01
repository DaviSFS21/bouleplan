import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { goTo } from '@/api/session-redirect';
import { renderWithQuery } from '@/test/render';
import { server } from '@/test/server';
import { AccountScreen } from './account-screen';

vi.mock('@/api/session-redirect');

const ana = { id: 'user-1', name: 'Ana Souza', email: 'ana@example.test' };

afterEach(() => {
  vi.mocked(goTo).mockClear();
});

async function open() {
  const user = userEvent.setup();
  renderWithQuery(<AccountScreen />);
  await screen.findByRole('heading', { level: 1, name: 'Minha conta' });
  return user;
}

function problem(code: string) {
  return HttpResponse.json(
    { type: '/problems/rule-violation', title: 'Rule', status: 400, detail: 'English', code },
    { status: 400, headers: { 'content-type': 'application/problem+json' } },
  );
}

describe('account page', () => {
  it('shows a loader while the account loads', () => {
    renderWithQuery(<AccountScreen />);

    expect(screen.getByRole('status', { name: 'Carregando a conta' })).toBeInTheDocument();
  });

  it('shows the name to edit and the email as plain text', async () => {
    await open();

    expect(screen.getByRole('textbox', { name: 'Nome' })).toHaveValue('Ana Souza');
    expect(screen.getByText('ana@example.test')).toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: 'E-mail' })).not.toBeInTheDocument();
  });

  it('offers a retry when the account does not load', async () => {
    server.use(http.get('*/api/auth/me', () => new HttpResponse(null, { status: 500 })));
    const user = userEvent.setup();
    renderWithQuery(<AccountScreen />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar sua conta.',
    );
    server.use(http.get('*/api/auth/me', () => HttpResponse.json(ana)));
    await user.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByRole('heading', { level: 1, name: 'Minha conta' })).toBeVisible();
  });

  it('renames the account on blur, trimmed', async () => {
    let body: unknown;
    server.use(
      http.patch('*/api/account', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json({ ...ana, name: 'Aninha' });
      }),
    );
    const user = await open();

    const name = screen.getByRole('textbox', { name: 'Nome' });
    await user.clear(name);
    await user.type(name, '  Aninha ');
    await user.tab();

    await waitFor(() => {
      expect(body).toEqual({ name: 'Aninha' });
    });
    await waitFor(() => {
      expect(screen.getByRole('textbox', { name: 'Nome' })).toHaveValue('Aninha');
    });
  });

  it('refuses a blank name without calling the API', async () => {
    let calls = 0;
    server.use(
      http.patch('*/api/account', () => {
        calls += 1;
        return HttpResponse.json(ana);
      }),
    );
    const user = await open();

    await user.clear(screen.getByRole('textbox', { name: 'Nome' }));
    await user.tab();

    expect(await screen.findByRole('alert')).toHaveTextContent('Informe como podemos te chamar.');
    expect(calls).toBe(0);
  });

  it('explains a name the API refuses', async () => {
    server.use(http.patch('*/api/account', () => problem('account.name.too-long')));
    const user = await open();

    const name = screen.getByRole('textbox', { name: 'Nome' });
    await user.clear(name);
    await user.type(name, 'Outro');
    await user.tab();

    expect(await screen.findByRole('alert')).toHaveTextContent('Use no máximo 120 caracteres.');
  });

  it('signs out of every device and leaves for the sign-in page', async () => {
    let called = false;
    server.use(
      http.post('*/api/auth/sign-out-everywhere', () => {
        called = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const user = await open();

    await user.click(screen.getByRole('button', { name: 'Sair de todos os aparelhos' }));

    await waitFor(() => {
      expect(goTo).toHaveBeenCalledWith('/entrar');
    });
    expect(called).toBe(true);
  });

  it('says so when signing out of every device fails', async () => {
    server.use(
      http.post('*/api/auth/sign-out-everywhere', () => new HttpResponse(null, { status: 500 })),
    );
    const user = await open();

    await user.click(screen.getByRole('button', { name: 'Sair de todos os aparelhos' }));

    expect(
      await screen.findByText('Não foi possível sair dos outros aparelhos. Tente de novo.'),
    ).toBeInTheDocument();
    expect(goTo).not.toHaveBeenCalled();
  });
});

describe('account deletion', () => {
  async function ask() {
    const user = await open();
    await user.click(screen.getByRole('button', { name: 'Excluir conta' }));
    return { user, dialog: await screen.findByRole('alertdialog') };
  }

  it('asks first, explaining the 30 days and that signing in again cancels', async () => {
    const { dialog } = await ask();

    expect(dialog).toHaveAccessibleName('Excluir sua conta?');
    expect(dialog).toHaveTextContent('30 dias');
    expect(dialog).toHaveTextContent('entrar de novo');
    expect(within(dialog).getByRole('button', { name: 'Cancelar' })).toHaveFocus();
  });

  it('deletes nothing when cancelled, and returns focus to the button', async () => {
    let calls = 0;
    server.use(
      http.delete('*/api/account', () => {
        calls += 1;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { user } = await ask();

    await user.click(screen.getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });
    expect(screen.getByRole('button', { name: 'Excluir conta' })).toHaveFocus();
    expect(calls).toBe(0);
  });

  it('deletes the account and leaves for the sign-in page with a notice', async () => {
    server.use(http.delete('*/api/account', () => new HttpResponse(null, { status: 204 })));
    const { user } = await ask();

    await user.click(screen.getByRole('button', { name: 'Excluir minha conta' }));

    await waitFor(() => {
      expect(goTo).toHaveBeenCalledWith('/entrar?aviso=conta-excluida');
    });
  });

  it('closes and says so when deleting fails', async () => {
    server.use(http.delete('*/api/account', () => new HttpResponse(null, { status: 500 })));
    const { user } = await ask();

    await user.click(screen.getByRole('button', { name: 'Excluir minha conta' }));

    expect(
      await screen.findByText('Não foi possível excluir a conta. Tente de novo.'),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });
    expect(goTo).not.toHaveBeenCalled();
  });
});
