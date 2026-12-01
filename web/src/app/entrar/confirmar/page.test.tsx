import { screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { renderWithQuery } from '@/test/render';
import Confirm from './page';

vi.mock('next/navigation', () => import('@/test/next-navigation'));

describe('Confirm', () => {
  it('renders the link confirmation screen', () => {
    renderWithQuery(<Confirm />);

    expect(screen.getByRole('heading', { level: 1, name: 'Confirmar o acesso' })).toBeVisible();
  });
});
