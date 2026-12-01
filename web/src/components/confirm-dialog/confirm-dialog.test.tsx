import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { findVeil } from '@/test/viewport';
import { ConfirmDialog } from './confirm-dialog';

function setup(overrides: { pending?: boolean } = {}) {
  const onConfirm = vi.fn();
  const onCancel = vi.fn();
  const user = userEvent.setup();
  render(
    <>
      <button type="button">Abrir</button>
      <ConfirmDialog
        title="Excluir sua conta?"
        confirmLabel="Excluir minha conta"
        onConfirm={onConfirm}
        onCancel={onCancel}
        pending={overrides.pending}
      >
        <p>Os dados somem em 30 dias.</p>
      </ConfirmDialog>
    </>,
  );
  return { user, onConfirm, onCancel };
}

describe('ConfirmDialog', () => {
  it('is a modal alert dialog named by its title and described by its text', () => {
    setup();

    const dialog = screen.getByRole('alertdialog', { name: 'Excluir sua conta?' });
    expect(dialog).toHaveAttribute('aria-modal', 'true');
    expect(dialog).toHaveAccessibleDescription('Os dados somem em 30 dias.');
  });

  it('starts focus on Cancel so a hasty Enter deletes nothing', async () => {
    const { user, onCancel, onConfirm } = setup();

    expect(screen.getByRole('button', { name: 'Cancelar' })).toHaveFocus();
    await user.keyboard('{Enter}');

    expect(onCancel).toHaveBeenCalledOnce();
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it('confirms with the action button', async () => {
    const { user, onConfirm } = setup();

    await user.click(screen.getByRole('button', { name: 'Excluir minha conta' }));

    expect(onConfirm).toHaveBeenCalledOnce();
  });

  it('cancels on Escape and on a click on the veil', async () => {
    const { user, onCancel } = setup();

    await user.keyboard('{Escape}');
    await user.click(findVeil());

    expect(onCancel).toHaveBeenCalledTimes(2);
  });

  it('keeps Tab inside the dialog', async () => {
    const { user } = setup();

    await user.tab();
    expect(screen.getByRole('button', { name: 'Excluir minha conta' })).toHaveFocus();
    await user.tab();
    expect(screen.getByRole('button', { name: 'Cancelar' })).toHaveFocus();
  });

  it('disables both actions while it works', () => {
    setup({ pending: true });

    expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Excluir minha conta' })).toBeDisabled();
  });
});
