import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { goTo } from '@/api/session-redirect';
import { navigateTo } from '@/test/next-navigation';
import { renderWithQuery } from '@/test/render';
import { server } from '@/test/server';
import { ConfirmScreen } from './confirm-screen';

vi.mock('next/navigation', () => import('@/test/next-navigation'));
vi.mock('@/api/session-redirect');

const ana = { id: 'u1', name: 'ana', email: 'ana@example.test' };

afterEach(() => {
  vi.mocked(goTo).mockClear();
});

describe('link confirmation page', () => {
  it('does nothing until the visitor presses Entrar, so a scanner opening the link uses nothing', () => {
    let calls = 0;
    server.use(
      http.post('*/api/auth/email/verify', () => {
        calls += 1;
        return HttpResponse.json({ user: ana, isNew: false });
      }),
    );
    navigateTo('/entrar/confirmar?token=abc');

    renderWithQuery(<ConfirmScreen />);

    expect(screen.getByRole('heading', { level: 1, name: 'Confirmar o acesso' })).toBeVisible();
    expect(calls).toBe(0);
  });

  it('posts the token on Entrar and goes to the board', async () => {
    let body: unknown;
    server.use(
      http.post('*/api/auth/email/verify', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json({ user: ana, isNew: false });
      }),
    );
    navigateTo('/entrar/confirmar?token=abc');
    const user = userEvent.setup();
    renderWithQuery(<ConfirmScreen />);

    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    await waitFor(() => {
      expect(goTo).toHaveBeenCalledWith('/');
    });
    expect(body).toEqual({ token: 'abc' });
  });

  it('asks a first-time user how to be called before the board', async () => {
    server.use(
      http.post('*/api/auth/email/verify', () => HttpResponse.json({ user: ana, isNew: true })),
    );
    navigateTo('/entrar/confirmar?token=abc');
    const user = userEvent.setup();
    renderWithQuery(<ConfirmScreen />);

    await user.click(screen.getByRole('button', { name: 'Entrar' }));
    await user.click(await screen.findByRole('button', { name: 'Continuar' }));

    await waitFor(() => {
      expect(goTo).toHaveBeenCalledWith('/');
    });
  });

  it.each([
    ['auth.code.invalid', 400, 'Esse código ou link não é válido'],
    ['auth.code.expired', 400, 'Esse código ou link expirou'],
    ['auth.rate-limited', 429, 'Muitas tentativas'],
  ])('shows %s with a way back to ask for a new link', async (code, status, message) => {
    server.use(
      http.post('*/api/auth/email/verify', () =>
        HttpResponse.json(
          { type: '/p', title: 'Rule', status, detail: 'English', code },
          { status, headers: { 'content-type': 'application/problem+json' } },
        ),
      ),
    );
    navigateTo('/entrar/confirmar?token=abc');
    const user = userEvent.setup();
    renderWithQuery(<ConfirmScreen />);

    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(message);
    expect(screen.getByRole('link', { name: 'Pedir um novo link' })).toHaveAttribute(
      'href',
      '/entrar',
    );
    expect(goTo).not.toHaveBeenCalled();
  });

  it('treats a link without a token as invalid', () => {
    navigateTo('/entrar/confirmar');

    renderWithQuery(<ConfirmScreen />);

    expect(screen.getByRole('alert')).toHaveTextContent('Esse link não é válido.');
    expect(screen.queryByRole('button', { name: 'Entrar' })).not.toBeInTheDocument();
  });
});
