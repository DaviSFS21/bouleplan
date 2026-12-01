import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { goTo } from '@/api/session-redirect';
import { navigateTo } from '@/test/next-navigation';
import { renderWithQuery } from '@/test/render';
import { server } from '@/test/server';
import { AccountMenu } from './account-menu';

vi.mock('next/navigation', () => import('@/test/next-navigation'));
vi.mock('@/api/session-redirect');

function signedInAs(name: string) {
  server.use(
    http.get('*/api/auth/me', () =>
      HttpResponse.json({ id: 'u1', name, email: 'ana@example.test' }),
    ),
  );
}

afterEach(() => {
  vi.mocked(goTo).mockClear();
  navigateTo('/');
});

describe('AccountMenu', () => {
  it('shows the initial of the name on the avatar', async () => {
    signedInAs('ana souza');

    renderWithQuery(<AccountMenu />);

    const avatar = await screen.findByRole('button', { name: 'Menu da conta' });
    expect(avatar).toHaveTextContent('A');
    expect(avatar).toHaveAttribute('aria-haspopup', 'menu');
  });

  it('falls back to the email when the name is blank', async () => {
    signedInAs('');

    renderWithQuery(<AccountMenu />);

    expect(await screen.findByRole('button', { name: 'Menu da conta' })).toHaveTextContent('A');
  });

  it('shows nothing until the user is known, and nothing when the lookup fails', async () => {
    server.use(http.get('*/api/auth/me', () => new HttpResponse(null, { status: 500 })));

    renderWithQuery(<AccountMenu />);

    await waitFor(() => {
      expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });
  });

  it('opens with the name and the email, then Minha conta and Sair', async () => {
    signedInAs('Ana');
    const user = userEvent.setup();
    renderWithQuery(<AccountMenu />);

    await user.click(await screen.findByRole('button', { name: 'Menu da conta' }));

    const menu = screen.getByRole('menu');
    expect(menu).toHaveTextContent('Ana');
    expect(menu).toHaveTextContent('ana@example.test');
    expect(screen.getAllByRole('menuitem').map((item) => item.textContent)).toEqual([
      'Minha conta',
      'Sair',
    ]);
  });

  it('goes to the account page', async () => {
    signedInAs('Ana');
    const user = userEvent.setup();
    renderWithQuery(<AccountMenu />);

    await user.click(await screen.findByRole('button', { name: 'Menu da conta' }));
    await user.click(screen.getByRole('menuitem', { name: 'Minha conta' }));

    expect(window.location.pathname).toBe('/conta');
  });

  it('signs out and leaves for the sign-in page', async () => {
    signedInAs('Ana');
    let signedOut = false;
    server.use(
      http.post('*/api/auth/sign-out', () => {
        signedOut = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const user = userEvent.setup();
    renderWithQuery(<AccountMenu />);

    await user.click(await screen.findByRole('button', { name: 'Menu da conta' }));
    await user.click(screen.getByRole('menuitem', { name: 'Sair' }));

    await waitFor(() => {
      expect(goTo).toHaveBeenCalledWith('/entrar');
    });
    expect(signedOut).toBe(true);
  });

  it('stays where it is and says so when signing out fails', async () => {
    signedInAs('Ana');
    server.use(http.post('*/api/auth/sign-out', () => new HttpResponse(null, { status: 500 })));
    const user = userEvent.setup();
    renderWithQuery(<AccountMenu />);

    await user.click(await screen.findByRole('button', { name: 'Menu da conta' }));
    await user.click(screen.getByRole('menuitem', { name: 'Sair' }));

    expect(await screen.findByText('Não foi possível sair. Tente de novo.')).toBeInTheDocument();
    expect(goTo).not.toHaveBeenCalled();
  });
});
