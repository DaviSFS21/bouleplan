import { NextResponse, type NextRequest } from 'next/server';
import { buildCsp } from '@/csp';

export const SESSION_COOKIE = '__Host-bp_session';

const PUBLIC_PATH = /^\/entrar(?:\/|$)/;

function withCsp(request: NextRequest): NextResponse {
  const nonce = btoa(crypto.randomUUID());
  const csp = buildCsp({
    nonce,
    development: process.env.NODE_ENV === 'development',
    sentryDsn: process.env.SENTRY_DSN,
  });
  const headers = new Headers(request.headers);
  headers.set('x-nonce', nonce);
  headers.set('Content-Security-Policy', csp);
  const response = NextResponse.next({ request: { headers } });
  response.headers.set('Content-Security-Policy', csp);
  return response;
}

// Only the cookie's presence is checked: the API stays the real gate.
export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  if (PUBLIC_PATH.test(pathname) || request.cookies.has(SESSION_COOKIE)) {
    return withCsp(request);
  }
  const target = request.nextUrl.clone();
  target.pathname = '/entrar';
  target.search =
    pathname === '/' && search === '' ? '' : `?volta=${encodeURIComponent(pathname + search)}`;
  return NextResponse.redirect(target);
}

export const config = {
  matcher: ['/((?!api(?:/|$)|_next/|healthz(?:/|$)|.*[.].*).*)'],
};
