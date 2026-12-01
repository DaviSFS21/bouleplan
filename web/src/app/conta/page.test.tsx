import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { renderWithQuery } from '@/test/render';
import Account from './page';

describe('Account', () => {
  it('renders the account screen', async () => {
    renderWithQuery(<Account />);

    expect(await screen.findByRole('heading', { level: 1, name: 'Minha conta' })).toBeVisible();
  });
});
