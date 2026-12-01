import { QueryClientProvider } from '@tanstack/react-query';
import { renderHook, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import type { ReactNode } from 'react';
import { describe, expect, it } from 'vitest';
import { createQueryClient } from '@/components/providers/providers';
import { server } from '@/test/server';
import {
  useAuthConfig,
  useDeleteAccount,
  useMe,
  useSignOut,
  useSignOutEverywhere,
  useStartEmailSignIn,
  useUpdateAccountName,
  useVerifyEmail,
} from './auth';
import { ApiError } from './problem';

const ana = { id: 'u1', name: 'Ana', email: 'ana@example.test' };

function setup() {
  const client = createQueryClient({ retry: false });
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={client}>{children}</QueryClientProvider>
  );
  return { client, wrapper };
}

describe('auth hooks', () => {
  it('reads the signed-in user', async () => {
    server.use(http.get('*/api/auth/me', () => HttpResponse.json(ana)));
    const { wrapper } = setup();

    const { result } = renderHook(() => useMe(), { wrapper });

    await waitFor(() => {
      expect(result.current.data).toEqual(ana);
    });
  });

  it('reads whether Google sign-in is enabled', async () => {
    server.use(http.get('*/api/auth/config', () => HttpResponse.json({ googleEnabled: true })));
    const { wrapper } = setup();

    const { result } = renderHook(() => useAuthConfig(), { wrapper });

    await waitFor(() => {
      expect(result.current.data).toEqual({ googleEnabled: true });
    });
  });

  it('asks for a link by posting the email', async () => {
    let body: unknown;
    server.use(
      http.post('*/api/auth/email/start', async ({ request }) => {
        body = await request.json();
        return new HttpResponse(null, { status: 202 });
      }),
    );
    const { wrapper } = setup();
    const { result } = renderHook(() => useStartEmailSignIn(), { wrapper });

    await result.current.mutateAsync('ana@example.test');

    expect(body).toEqual({ email: 'ana@example.test' });
  });

  it.each([
    ['a token', { token: 'abc' }],
    ['an email and a code', { email: 'ana@example.test', code: '123456' }],
  ])('verifies %s and caches the user', async (_name, credential) => {
    let body: unknown;
    server.use(
      http.post('*/api/auth/email/verify', async ({ request }) => {
        body = await request.json();
        return HttpResponse.json({ user: ana, isNew: true });
      }),
    );
    const { client, wrapper } = setup();
    const { result } = renderHook(() => useVerifyEmail(), { wrapper });

    const signedIn = await result.current.mutateAsync(credential);

    expect(signedIn).toEqual({ user: ana, isNew: true });
    expect(body).toEqual(credential);
    expect(client.getQueryData(['me'])).toEqual(ana);
  });

  it('turns a rejected code into an ApiError', async () => {
    server.use(
      http.post('*/api/auth/email/verify', () =>
        HttpResponse.json(
          {
            type: '/problems/rule-violation',
            title: 'Rule violation',
            status: 400,
            detail: 'Invalid',
            code: 'auth.code.invalid',
          },
          { status: 400, headers: { 'content-type': 'application/problem+json' } },
        ),
      ),
    );
    const { wrapper } = setup();
    const { result } = renderHook(() => useVerifyEmail(), { wrapper });

    const failure = await result.current
      .mutateAsync({ token: 'x' })
      .catch((error: unknown) => error);

    expect(failure).toBeInstanceOf(ApiError);
    expect((failure as ApiError).code).toBe('auth.code.invalid');
  });

  it('renames the account and caches the new user', async () => {
    server.use(
      http.patch('*/api/account', async ({ request }) =>
        HttpResponse.json({ ...ana, ...((await request.json()) as object) }),
      ),
    );
    const { client, wrapper } = setup();
    const { result } = renderHook(() => useUpdateAccountName(), { wrapper });

    await result.current.mutateAsync('Aninha');

    expect(client.getQueryData(['me'])).toEqual({ ...ana, name: 'Aninha' });
  });

  it.each([
    ['sign-out', '*/api/auth/sign-out', 'post', useSignOut],
    ['sign-out-everywhere', '*/api/auth/sign-out-everywhere', 'post', useSignOutEverywhere],
    ['account deletion', '*/api/account', 'delete', useDeleteAccount],
  ] as const)('runs %s', async (_name, path, method, hook) => {
    let called = false;
    server.use(
      http[method](path, () => {
        called = true;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { wrapper } = setup();
    const { result } = renderHook(() => hook(), { wrapper });

    await result.current.mutateAsync();

    expect(called).toBe(true);
  });
});
