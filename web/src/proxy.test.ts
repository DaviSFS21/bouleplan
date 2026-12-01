import { NextRequest } from 'next/server';
import { describe, expect, it } from 'vitest';
import { config, proxy } from './proxy';

function visit(path: string, cookie?: string) {
  return proxy(
    new NextRequest(`http://web.test${path}`, cookie ? { headers: { cookie } } : undefined),
  );
}

function guarded(path: string): boolean {
  const pattern = config.matcher.at(0) ?? '';
  return new RegExp(`^${pattern}$`).test(path);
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

  it.each([
    '/entrar',
    '/entrar/confirmar',
    '/api/initiatives',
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
});
