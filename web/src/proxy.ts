import { NextResponse, type NextRequest } from 'next/server';

export const SESSION_COOKIE = '__Host-bp_session';

// Only the cookie's presence is checked: the API stays the real gate.
export function proxy(request: NextRequest) {
  if (request.cookies.has(SESSION_COOKIE)) return NextResponse.next();
  const { pathname, search } = request.nextUrl;
  const target =
    pathname === '/' && search === '' ? '' : `?volta=${encodeURIComponent(pathname + search)}`;
  return new NextResponse(null, { status: 307, headers: { location: `/entrar${target}` } });
}

export const config = {
  matcher: ['/((?!api(?:/|$)|_next/|entrar(?:/|$)|.*\\..*).*)'],
};
