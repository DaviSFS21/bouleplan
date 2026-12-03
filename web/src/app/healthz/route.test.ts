import { delay, http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { server } from '@/test/server';
import { GET } from './route';

afterEach(() => {
  vi.unstubAllEnvs();
  vi.useRealTimers();
});

describe('/healthz', () => {
  it('answers 200 when the API is ready', async () => {
    server.use(
      http.get('http://localhost:8080/q/health/ready', () => HttpResponse.json({ status: 'UP' })),
    );

    const response = await GET();

    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ status: 'ok' });
    expect(response.headers.get('cache-control')).toBe('no-store');
  });

  it('reads API_URL on every request', async () => {
    vi.stubEnv('API_URL', 'http://api.internal:9000/');
    server.use(http.get('http://api.internal:9000/q/health/ready', () => new HttpResponse('ok')));

    expect((await GET()).status).toBe(200);
  });

  it('answers 503 when the API is not ready', async () => {
    server.use(
      http.get(
        'http://localhost:8080/q/health/ready',
        () => new HttpResponse(null, { status: 503 }),
      ),
    );

    const response = await GET();

    expect(response.status).toBe(503);
    expect(await response.json()).toEqual({ status: 'unavailable' });
    expect(response.headers.get('cache-control')).toBe('no-store');
  });

  it('answers 503 when the API cannot be reached', async () => {
    server.use(http.get('http://localhost:8080/q/health/ready', () => HttpResponse.error()));

    expect((await GET()).status).toBe(503);
  });

  it('answers 503 when the API takes too long', async () => {
    vi.useFakeTimers({ toFake: ['setTimeout'] });
    server.use(
      http.get('http://localhost:8080/q/health/ready', async () => {
        await delay(10_000);
        return new HttpResponse('ok');
      }),
    );

    const pending = GET();
    await vi.advanceTimersByTimeAsync(3_100);

    expect((await pending).status).toBe(503);
  });
});
