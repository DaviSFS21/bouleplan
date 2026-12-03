import { NextRequest } from 'next/server';
import { describe, expect, it, vi } from 'vitest';
import { config, proxy } from './proxy';

function visit(path: string, cookie?: string) {
  return proxy(
    new NextRequest(`http://web.test${path}`, cookie ? { headers: { cookie } } : undefined),
  );
}

function covered(path: string): boolean {
  const pattern = config.matcher.at(0) ?? '';
  return new RegExp(`^${pattern}$`).test(path);
}

function guarded(path: string): boolean {
  return covered(path) && visit(path).status === 307;
}

describe('route guard', () => {
  it('redirects a visit without a session cookie to the sign-in page, remembering the path', () => {
    const response = visit('/semana?semana=2026-11-16');

    expect(response.status).toBe(307);
    expect(response.headers.get('location')).toBe(
      'http://web.test/entrar?volta=%2Fsemana%3Fsemana%3D2026-11-16',
    );
  });

  it('sends the board to the sign-in page without a return path', () => {
    expect(visit('/').headers.get('location')).toBe('http://web.test/entrar');
  });

  it('lets a visit with the session cookie through', () => {
    const response = visit('/semana', 'theme=dark; __Host-bp_session=abc');

    expect(response.headers.get('location')).toBeNull();
    expect(response.headers.get('x-middleware-next')).toBe('1');
  });

  it('does not accept a cookie that only ends with the session name', () => {
    expect(visit('/', 'x__Host-bp_session=abc').status).toBe(307);
  });

  it.each(['/', '/semana', '/introspecto', '/conta'])('guards the app route %s', (path) => {
    expect(guarded(path)).toBe(true);
  });

  it.each(['/entrar', '/entrar/confirmar'])(
    'lets %s through without a session cookie, with the CSP',
    (path) => {
      const response = visit(path);

      expect(response.status).toBe(200);
      expect(response.headers.get('location')).toBeNull();
      expect(response.headers.get('content-security-policy')).toContain("script-src 'self'");
    },
  );

  it.each([
    '/entrar',
    '/entrar/confirmar',
    '/api/initiatives',
    '/healthz',
    '/api/auth/google/start',
    '/_next/static/chunks/app.js',
    '/_next/image',
    '/icon.svg',
    '/apple-icon.png',
    '/manifest.webmanifest',
    '/brand/bouleplan-lockup-horizontal-small.svg',
    '/icon-192.png',
  ])('does not guard %s', (path) => {
    expect(guarded(path)).toBe(false);
  });

  it.each(['/', '/semana', '/conta', '/entrar', '/entrar/confirmar'])(
    'covers the page %s with the CSP',
    (path) => {
      expect(covered(path)).toBe(true);
    },
  );

  it.each([
    '/api/initiatives',
    '/healthz',
    '/_next/static/chunks/app.js',
    '/icon.svg',
    '/manifest.webmanifest',
  ])('does not cover %s', (path) => {
    expect(covered(path)).toBe(false);
  });
});

describe('content security policy', () => {
  const signedIn = 'theme=dark; __Host-bp_session=abc';

  it('sets the same nonce policy on the response and on the request headers', () => {
    const response = visit('/semana', signedIn);
    const csp = response.headers.get('content-security-policy') ?? '';
    const nonce = /'nonce-([^']+)'/.exec(csp)?.[1];

    expect(nonce).toBeTruthy();
    expect(response.headers.get('x-middleware-request-content-security-policy')).toBe(csp);
    expect(response.headers.get('x-middleware-request-x-nonce')).toBe(nonce);
    expect(csp).toContain("'strict-dynamic'");
    expect(csp).not.toContain('unsafe-eval');
  });

  it('uses a new nonce on every request', () => {
    const nonceOf = () =>
      /'nonce-([^']+)'/.exec(
        visit('/', signedIn).headers.get('content-security-policy') ?? '',
      )?.[1];

    expect(nonceOf()).not.toBe(nonceOf());
  });

  it('allows the Sentry origin from SENTRY_DSN, read per request', () => {
    vi.stubEnv('SENTRY_DSN', 'https://key@o1.ingest.sentry.io/2');

    expect(visit('/', signedIn).headers.get('content-security-policy')).toContain(
      "connect-src 'self' https://o1.ingest.sentry.io;",
    );
    vi.unstubAllEnvs();
  });

  it('allows eval only in development', () => {
    vi.stubEnv('NODE_ENV', 'development');

    expect(visit('/', signedIn).headers.get('content-security-policy')).toContain("'unsafe-eval'");
    vi.unstubAllEnvs();
  });

  it('puts no policy on a redirect', () => {
    expect(visit('/semana').headers.get('content-security-policy')).toBeNull();
  });
});
