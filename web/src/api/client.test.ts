import { http, HttpResponse } from 'msw';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { server } from '@/test/server';
import { api } from './client';
import { redirectToSignIn } from './session-redirect';

vi.mock('./session-redirect');

beforeEach(() => {
  vi.mocked(redirectToSignIn).mockClear();
});

describe('API client', () => {
  it('sends the visitor to the sign-in page when any call answers 401', async () => {
    server.use(http.get('*/api/initiatives', () => new HttpResponse(null, { status: 401 })));

    const { response } = await api.GET('/initiatives');

    expect(response.status).toBe(401);
    expect(redirectToSignIn).toHaveBeenCalledOnce();
  });

  it('leaves other failures alone', async () => {
    server.use(http.get('*/api/initiatives', () => new HttpResponse(null, { status: 500 })));

    await api.GET('/initiatives');

    expect(redirectToSignIn).not.toHaveBeenCalled();
  });
});
