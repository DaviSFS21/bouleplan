import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it, vi } from 'vitest';
import { renderWithQuery } from '@/test/render';
import { server } from '@/test/server';
import { NameStep } from './name-step';

const ana = { id: 'u1', name: 'ana', email: 'ana@example.test' };

function setup() {
  const onDone = vi.fn();
  const user = userEvent.setup();
  renderWithQuery(<NameStep user={ana} onDone={onDone} />);
  return { user, onDone };
}

describe('NameStep', () => {
  it('goes on without a request when the suggested name is kept', async () => {
    let calls = 0;
    server.use(
      http.patch('*/api/account', () => {
        calls += 1;
        return HttpResponse.json(ana);
      }),
    );
    const { user, onDone } = setup();

    await user.click(screen.getByRole('button', { name: 'Continuar' }));

    expect(onDone).toHaveBeenCalledOnce();
    expect(calls).toBe(0);
  });

  it('asks for a name when the field is blank', async () => {
    const { user, onDone } = setup();

    await user.clear(screen.getByLabelText('Nome'));
    await user.click(screen.getByRole('button', { name: 'Continuar' }));

    expect(screen.getByRole('alert')).toHaveTextContent('Informe como podemos te chamar.');
    expect(screen.getByLabelText('Nome')).toHaveFocus();
    expect(onDone).not.toHaveBeenCalled();
  });

  it('keeps the step open and explains a name the API refuses', async () => {
    server.use(
      http.patch('*/api/account', () =>
        HttpResponse.json(
          {
            type: '/p',
            title: 'Rule',
            status: 400,
            detail: 'English',
            code: 'account.name.too-long',
          },
          { status: 400, headers: { 'content-type': 'application/problem+json' } },
        ),
      ),
    );
    const { user, onDone } = setup();

    await user.type(screen.getByLabelText('Nome'), ' Souza');
    await user.click(screen.getByRole('button', { name: 'Continuar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Use no máximo 120 caracteres.');
    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Continuar' })).toBeEnabled();
    });
    expect(onDone).not.toHaveBeenCalled();
  });
});
