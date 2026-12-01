import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { goTo } from '@/api/session-redirect';
import { navigateTo } from '@/test/next-navigation';
import { renderWithQuery } from '@/test/render';
import { server } from '@/test/server';
import { RESEND_AFTER_MS } from './code-form';
import { SignInScreen } from './sign-in-screen';

vi.mock('next/navigation', () => import('@/test/next-navigation'));
vi.mock('@/api/session-redirect');

const ana = { id: 'u1', name: 'ana', email: 'ana@example.test' };

function problem(code: string, status = 400) {
  return HttpResponse.json(
    { type: '/problems/rule-violation', title: 'Rule', status, detail: 'English', code },
    { status, headers: { 'content-type': 'application/problem+json' } },
  );
}

function backend({ google = false }: { google?: boolean } = {}) {
  const starts: unknown[] = [];
  const verifies: unknown[] = [];
  server.use(
    http.get('*/api/auth/config', () => HttpResponse.json({ googleEnabled: google })),
    http.post('*/api/auth/email/start', async ({ request }) => {
      starts.push(await request.json());
      return new HttpResponse(null, { status: 202 });
    }),
    http.post('*/api/auth/email/verify', async ({ request }) => {
      verifies.push(await request.json());
      return HttpResponse.json({ user: ana, isNew: false });
    }),
  );
  return { starts, verifies };
}

async function sendLink(user: ReturnType<typeof userEvent.setup>, email = 'ana@example.test') {
  await user.type(screen.getByLabelText('E-mail'), email);
  await user.click(screen.getByRole('button', { name: 'Receber link de acesso' }));
}

beforeEach(() => {
  navigateTo('/entrar');
});

afterEach(() => {
  vi.useRealTimers();
  vi.mocked(goTo).mockClear();
});

describe('sign-in page', () => {
  it('shows the lockup, the email form and the beta note, without Google when it is off', async () => {
    backend();

    renderWithQuery(<SignInScreen />);

    expect(screen.getByRole('img', { name: 'Bouléplan' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'Entrar' })).toBeInTheDocument();
    expect(screen.getByLabelText('E-mail')).toHaveAttribute('type', 'email');
    expect(screen.getByLabelText('E-mail')).toHaveAttribute('autocomplete', 'email');
    expect(screen.getByRole('button', { name: 'Receber link de acesso' })).toBeInTheDocument();
    expect(
      screen.getByText('Ainda em beta fechado: se você recebeu convite, use o e-mail do convite.'),
    ).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByRole('link', { name: 'Entrar com Google' })).not.toBeInTheDocument();
    });
  });

  it('offers Google as a plain link when it is enabled', async () => {
    backend({ google: true });

    renderWithQuery(<SignInScreen />);

    expect(await screen.findByRole('link', { name: 'Entrar com Google' })).toHaveAttribute(
      'href',
      '/api/auth/google/start',
    );
  });

  it('explains the invite rule after a Google sign-in is turned away', () => {
    backend();
    navigateTo('/entrar?erro=convite');

    renderWithQuery(<SignInScreen />);

    expect(screen.getByRole('alert')).toHaveTextContent('Esse e-mail não tem convite');
  });

  it('says so when Google sign-in failed', () => {
    backend();
    navigateTo('/entrar?erro=google');

    renderWithQuery(<SignInScreen />);

    expect(screen.getByRole('alert')).toHaveTextContent('Não foi possível entrar com o Google.');
  });

  it('tells a visitor whose account was deleted that signing in again cancels it', () => {
    backend();
    navigateTo('/entrar?aviso=conta-excluida');

    renderWithQuery(<SignInScreen />);

    const notice = screen.getByText(/Sua conta foi excluída/);
    expect(notice).toHaveAttribute('role', 'status');
    expect(notice).toHaveTextContent('30 dias');
  });

  it('asks for the email when it is blank, without calling the API', async () => {
    const { starts } = backend();
    const user = userEvent.setup();
    renderWithQuery(<SignInScreen />);

    await user.click(screen.getByRole('button', { name: 'Receber link de acesso' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Informe seu e-mail.');
    expect(screen.getByLabelText('E-mail')).toHaveFocus();
    expect(screen.getByLabelText('E-mail')).toBeInvalid();
    expect(starts).toEqual([]);
  });

  it('sends the trimmed email and moves on to the code step, focusing its heading', async () => {
    const { starts } = backend();
    const user = userEvent.setup();
    renderWithQuery(<SignInScreen />);

    await sendLink(user, '  ana@example.test ');

    const heading = await screen.findByRole('heading', {
      level: 1,
      name: 'Enviamos um link para ana@example.test',
    });
    expect(heading).toHaveFocus();
    expect(starts).toEqual([{ email: 'ana@example.test' }]);
    const code = screen.getByLabelText('Código de 6 números');
    expect(code).toHaveAttribute('inputmode', 'numeric');
    expect(code).toHaveAttribute('autocomplete', 'one-time-code');
  });

  it.each([
    ['a rate limit', problem('auth.rate-limited', 429), 'Muitas tentativas'],
    ['a server failure', new HttpResponse(null, { status: 500 }), 'Não foi possível enviar'],
  ])('keeps the form and explains %s', async (_name, response, message) => {
    backend();
    server.use(http.post('*/api/auth/email/start', () => response));
    const user = userEvent.setup();
    renderWithQuery(<SignInScreen />);

    await sendLink(user);

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    expect(screen.getByLabelText('E-mail')).toHaveFocus();
  });

  it('goes back to the email, kept, to use another address', async () => {
    backend();
    const user = userEvent.setup();
    renderWithQuery(<SignInScreen />);
    await sendLink(user);

    await user.click(await screen.findByRole('button', { name: 'Usar outro e-mail' }));

    expect(screen.getByLabelText('E-mail')).toHaveValue('ana@example.test');
  });
});

describe('code step', () => {
  async function toCodeStep() {
    const world = backend();
    const user = userEvent.setup();
    renderWithQuery(<SignInScreen />);
    await sendLink(user);
    await screen.findByLabelText('Código de 6 números');
    return { ...world, user };
  }

  it('keeps only digits and signs in with the email and the code', async () => {
    const { user, verifies } = await toCodeStep();

    await user.type(screen.getByLabelText('Código de 6 números'), '12a3 456');
    expect(screen.getByLabelText('Código de 6 números')).toHaveValue('123456');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    await waitFor(() => {
      expect(goTo).toHaveBeenCalledWith('/');
    });
    expect(verifies).toEqual([{ email: 'ana@example.test', code: '123456' }]);
  });

  it('comes back to the page the guard remembered', async () => {
    navigateTo('/entrar?volta=%2Fsemana%3Fsemana%3D2026-11-16');
    const { user } = await toCodeStep();

    await user.type(screen.getByLabelText('Código de 6 números'), '123456');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    await waitFor(() => {
      expect(goTo).toHaveBeenCalledWith('/semana?semana=2026-11-16');
    });
  });

  it('never comes back to another site', async () => {
    navigateTo('/entrar?volta=https%3A%2F%2Fevil.example%2F');
    const { user } = await toCodeStep();

    await user.type(screen.getByLabelText('Código de 6 números'), '123456');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    await waitFor(() => {
      expect(goTo).toHaveBeenCalledWith('/');
    });
  });

  it('asks for all six digits before calling the API', async () => {
    const { user, verifies } = await toCodeStep();

    await user.type(screen.getByLabelText('Código de 6 números'), '123');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Digite os 6 números do código.');
    expect(verifies).toEqual([]);
  });

  it.each([
    ['auth.code.invalid', 'Esse código ou link não é válido'],
    ['auth.code.expired', 'Esse código ou link expirou'],
  ])('explains %s and keeps the field focused for another try', async (code, message) => {
    const { user } = await toCodeStep();
    server.use(http.post('*/api/auth/email/verify', () => problem(code)));

    await user.type(screen.getByLabelText('Código de 6 números'), '123456');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    expect(screen.getByLabelText('Código de 6 números')).toHaveFocus();
    expect(goTo).not.toHaveBeenCalled();
  });

  it('asks a first-time user how to be called, then goes on', async () => {
    const { user } = await toCodeStep();
    let renamed: unknown;
    server.use(
      http.post('*/api/auth/email/verify', () => HttpResponse.json({ user: ana, isNew: true })),
      http.patch('*/api/account', async ({ request }) => {
        renamed = await request.json();
        return HttpResponse.json({ ...ana, name: 'Ana Souza' });
      }),
    );

    await user.type(screen.getByLabelText('Código de 6 números'), '123456');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Como podemos te chamar?' }),
    ).toBeInTheDocument();
    const name = screen.getByLabelText('Nome');
    expect(name).toHaveValue('ana');
    await user.clear(name);
    await user.type(name, ' Ana Souza ');
    await user.click(screen.getByRole('button', { name: 'Continuar' }));

    await waitFor(() => {
      expect(goTo).toHaveBeenCalledWith('/');
    });
    expect(renamed).toEqual({ name: 'Ana Souza' });
  });

  it('offers Reenviar only after 60 seconds, and sends a new link', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const { user, starts } = await toCodeStep();
    expect(screen.queryByRole('button', { name: 'Reenviar' })).not.toBeInTheDocument();

    act(() => {
      vi.advanceTimersByTime(RESEND_AFTER_MS);
    });
    await user.click(await screen.findByRole('button', { name: 'Reenviar' }));

    await waitFor(() => {
      expect(starts).toHaveLength(2);
    });
    expect(await screen.findByText('Enviamos um novo link.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Reenviar' })).not.toBeInTheDocument();
    act(() => {
      vi.advanceTimersByTime(RESEND_AFTER_MS);
    });
    expect(await screen.findByRole('button', { name: 'Reenviar' })).toBeInTheDocument();
  });

  it('keeps Reenviar available when sending again fails', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const { user } = await toCodeStep();
    server.use(http.post('*/api/auth/email/start', () => problem('auth.rate-limited', 429)));

    act(() => {
      vi.advanceTimersByTime(RESEND_AFTER_MS);
    });
    await user.click(await screen.findByRole('button', { name: 'Reenviar' }));

    expect(await screen.findByText(/Muitas tentativas/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Reenviar' })).toBeInTheDocument();
  });
});
