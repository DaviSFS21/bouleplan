import { screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { describe, expect, it, vi } from 'vitest';
import { renderWithQuery } from '@/test/render';
import { server } from '@/test/server';
import SignIn from './page';

vi.mock('next/navigation', () => import('@/test/next-navigation'));

describe('SignIn', () => {
  it('renders the sign-in screen', () => {
    server.use(http.get('*/api/auth/config', () => HttpResponse.json({ googleEnabled: false })));

    renderWithQuery(<SignIn />);

    expect(screen.getByRole('heading', { level: 1, name: 'Entrar' })).toBeVisible();
  });
});
