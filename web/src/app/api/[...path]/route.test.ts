import { delay, http, HttpResponse } from 'msw';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { server } from '@/test/server';
import { DELETE, GET, PATCH, POST, PUT } from './route';

const upstream = 'http://localhost:8080';

afterEach(() => {
  vi.unstubAllEnvs();
});

describe('API proxy', () => {
  it('forwards a GET with its query string and returns the upstream body', async () => {
    server.use(
      http.get(`${upstream}/initiatives`, ({ request }) =>
        HttpResponse.json({ q: new URL(request.url).search }),
      ),
    );

    const response = await GET(new Request('http://web.test/api/initiatives?archived=true'));

    expect(response.status).toBe(200);
    expect(response.headers.get('content-type')).toContain('application/json');
    expect(await response.json()).toEqual({ q: '?archived=true' });
  });

  it('reads API_URL on every request', async () => {
    vi.stubEnv('API_URL', 'http://api.internal:9000');
    server.use(http.get('http://api.internal:9000/initiatives', () => HttpResponse.json(['ok'])));

    const response = await GET(new Request('http://web.test/api/initiatives'));

    expect(await response.json()).toEqual(['ok']);
  });

  it.each([
    ['POST', POST],
    ['PUT', PUT],
    ['PATCH', PATCH],
  ])('forwards the %s body and content type', async (method, handler) => {
    server.use(
      http.all(`${upstream}/tasks`, async ({ request }) =>
        HttpResponse.json({
          method: request.method,
          type: request.headers.get('content-type'),
          body: await request.json(),
        }),
      ),
    );

    const response = await handler(
      new Request('http://web.test/api/tasks', {
        method,
        headers: { 'content-type': 'application/json' },
        body: JSON.stringify({ title: 'Write' }),
      }),
    );

    expect(await response.json()).toEqual({
      method,
      type: 'application/json',
      body: { title: 'Write' },
    });
  });

  it('passes through an empty response with its status', async () => {
    server.use(http.delete(`${upstream}/tasks/1`, () => new HttpResponse(null, { status: 204 })));

    const response = await DELETE(new Request('http://web.test/api/tasks/1', { method: 'DELETE' }));

    expect(response.status).toBe(204);
    expect(await response.text()).toBe('');
  });

  it('passes through error statuses and problem bodies', async () => {
    server.use(
      http.get(`${upstream}/tasks/9`, () =>
        HttpResponse.json(
          { title: 'Not found' },
          { status: 404, headers: { 'content-type': 'application/problem+json' } },
        ),
      ),
    );

    const response = await GET(new Request('http://web.test/api/tasks/9'));

    expect(response.status).toBe(404);
    expect(response.headers.get('content-type')).toBe('application/problem+json');
    expect(await response.json()).toEqual({ title: 'Not found' });
  });

  it.each([
    ['an absolute upstream URL', `${upstream}/initiatives/42`],
    ['a relative upstream path', '/initiatives/42'],
  ])('rewrites the Location header of %s to the /api prefix', async (_name, location) => {
    server.use(
      http.post(
        `${upstream}/initiatives`,
        () => new HttpResponse(null, { status: 201, headers: { location } }),
      ),
    );

    const response = await POST(new Request('http://web.test/api/initiatives', { method: 'POST' }));

    expect(response.status).toBe(201);
    expect(response.headers.get('location')).toBe('/api/initiatives/42');
  });

  it('does not forward the browser host header', async () => {
    server.use(
      http.get(`${upstream}/initiatives`, ({ request }) =>
        HttpResponse.json({ host: request.headers.get('host') }),
      ),
    );

    const response = await GET(
      new Request('http://web.test/api/initiatives', { headers: { host: 'web.test' } }),
    );

    expect(await response.json()).toEqual({ host: 'localhost:8080' });
  });

  it('forwards X-Forwarded-For as received: the edge proxy in front must overwrite it with the real client address', async () => {
    server.use(
      http.post(`${upstream}/auth/me`, ({ request }) =>
        HttpResponse.json(
          Object.fromEntries(
            ['cookie', 'origin', 'user-agent', 'x-forwarded-for'].map((name) => [
              name,
              request.headers.get(name),
            ]),
          ),
        ),
      ),
    );

    const response = await POST(
      new Request('http://web.test/api/auth/me', {
        method: 'POST',
        headers: {
          cookie: '__Host-bp_session=abc',
          origin: 'http://web.test',
          'user-agent': 'Browser/1.0',
          'x-forwarded-for': '203.0.113.7',
        },
      }),
    );

    expect(await response.json()).toEqual({
      cookie: '__Host-bp_session=abc',
      origin: 'http://web.test',
      'user-agent': 'Browser/1.0',
      'x-forwarded-for': '203.0.113.7',
    });
  });

  it('returns every Set-Cookie header of the API', async () => {
    server.use(
      http.post(`${upstream}/auth/email/verify`, () => {
        const headers = new Headers();
        headers.append('set-cookie', '__Host-bp_session=abc; Path=/; HttpOnly; Secure');
        headers.append('set-cookie', '__Host-bp_oauth=; Path=/; Max-Age=0');
        return new HttpResponse(null, { status: 200, headers });
      }),
    );

    const response = await POST(
      new Request('http://web.test/api/auth/email/verify', { method: 'POST' }),
    );

    expect(response.headers.getSetCookie()).toEqual([
      '__Host-bp_session=abc; Path=/; HttpOnly; Secure',
      '__Host-bp_oauth=; Path=/; Max-Age=0',
    ]);
  });

  it.each([
    ['an external URL', 'https://accounts.google.com/o/oauth2/v2/auth?x=1'],
    ['a path of the web app', '/entrar?erro=convite'],
  ])(
    'passes a redirect to %s through untouched and without following it',
    async (_name, location) => {
      server.use(
        http.get(
          `${upstream}/auth/google/start`,
          () => new HttpResponse(null, { status: 302, headers: { location } }),
        ),
      );

      const response = await GET(new Request('http://web.test/api/auth/google/start'));

      expect(response.status).toBe(302);
      expect(response.headers.get('location')).toBe(location);
    },
  );

  it.each([
    '/api/q/dev',
    '/api/q',
    '/api/q/openapi',
    '/api/q/metrics',
    '/api//q/dev',
    '/api/Q/dev',
    '/api/q/health-ui',
    '/api/q/health/../dev',
    '/api/%71/openapi',
    '/api/%51/openapi',
    '/api/q%2Fopenapi',
    '/api/q;x/openapi',
    '/api/%2571/openapi',
    '/api/q%5Cdev',
    '/api/foo/../q/dev',
    '/api/./q/dev',
  ])('blocks the management path %s without reaching the API', async (path) => {
    let reached = false;
    server.use(
      http.all(`${upstream}/*`, () => {
        reached = true;
        return HttpResponse.json({});
      }),
    );

    const response = await GET(new Request(`http://web.test${path}`));

    expect(response.status).toBe(404);
    expect(reached).toBe(false);
  });

  it.each(['/api/q/health/live', '/api/q/health/ready', '/api/q/health'])(
    'lets the health path %s through',
    async (path) => {
      server.use(http.get(`${upstream}/q/health*`, () => HttpResponse.json({ status: 'UP' })));

      const response = await GET(new Request(`http://web.test${path}`));

      expect(response.status).toBe(200);
    },
  );

  it('answers 400 for a path that cannot be read', async () => {
    const response = await GET(new Request('http://web.test/api/%E0%A4%A'));

    expect(response.status).toBe(400);
  });

  it('forwards the normalised path, so the API reads what was checked', async () => {
    server.use(http.get(`${upstream}/initiatives/42`, () => HttpResponse.json({ ok: true })));

    const response = await GET(new Request('http://web.test/api/initiatives//./x/../42'));

    expect(await response.json()).toEqual({ ok: true });
  });

  it('answers 502 when the API is unreachable', async () => {
    server.use(http.get(`${upstream}/initiatives`, () => HttpResponse.error()));

    const response = await GET(new Request('http://web.test/api/initiatives'));

    expect(response.status).toBe(502);
  });

  it('drops hop-by-hop request headers, including those named in Connection', async () => {
    server.use(
      http.get(`${upstream}/initiatives`, ({ request }) =>
        HttpResponse.json(
          Object.fromEntries(
            ['keep-alive', 'te', 'upgrade', 'expect', 'x-private', 'x-keep'].map((name) => [
              name,
              request.headers.get(name),
            ]),
          ),
        ),
      ),
    );

    const response = await GET(
      new Request('http://web.test/api/initiatives', {
        headers: {
          connection: 'keep-alive, x-private',
          'keep-alive': 'timeout=5',
          te: 'trailers',
          upgrade: 'websocket',
          expect: '100-continue',
          'x-private': 'secret',
          'x-keep': 'yes',
        },
      }),
    );

    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      'keep-alive': null,
      te: null,
      upgrade: null,
      expect: null,
      'x-private': null,
      'x-keep': 'yes',
    });
  });

  it('drops hop-by-hop response headers, including those named in Connection', async () => {
    server.use(
      http.get(
        `${upstream}/initiatives`,
        () =>
          new HttpResponse('[]', {
            headers: {
              connection: 'x-private',
              'keep-alive': 'timeout=5',
              'x-private': 'secret',
              'x-keep': 'yes',
            },
          }),
      ),
    );

    const response = await GET(new Request('http://web.test/api/initiatives'));

    expect(response.headers.get('connection')).toBeNull();
    expect(response.headers.get('keep-alive')).toBeNull();
    expect(response.headers.get('x-private')).toBeNull();
    expect(response.headers.get('x-keep')).toBe('yes');
  });

  it('answers 504 when the API does not answer within 30 seconds', async () => {
    const timeout = vi.spyOn(AbortSignal, 'timeout');
    const expired = new AbortController();
    timeout.mockReturnValue(expired.signal);
    server.use(
      http.get(`${upstream}/initiatives`, async () => {
        await delay('infinite');
        return HttpResponse.json([]);
      }),
    );

    const pending = GET(new Request('http://web.test/api/initiatives'));
    await vi.waitFor(() => {
      expect(timeout).toHaveBeenCalledWith(30_000);
    });
    expired.abort(new DOMException('timed out', 'TimeoutError'));

    expect((await pending).status).toBe(504);
    timeout.mockRestore();
  });

  it('aborts the upstream request when the client disconnects', async () => {
    let upstreamSignal: AbortSignal | undefined;
    server.use(
      http.get(`${upstream}/initiatives`, async ({ request }) => {
        upstreamSignal = request.signal;
        await delay('infinite');
        return HttpResponse.json([]);
      }),
    );
    const client = new AbortController();

    const pending = GET(new Request('http://web.test/api/initiatives', { signal: client.signal }));
    await vi.waitFor(() => {
      expect(upstreamSignal).toBeDefined();
    });
    client.abort();
    await pending;

    expect(upstreamSignal?.aborted).toBe(true);
  });
});
