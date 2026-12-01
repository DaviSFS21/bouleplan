export function signInUrl(back: string): string {
  return back === '/' ? '/entrar' : `/entrar?volta=${encodeURIComponent(back)}`;
}

// A full navigation, so nothing the signed-out session cached survives.
export function goTo(url: string) {
  window.location.assign(url);
}

export function redirectToSignIn() {
  const { pathname, search } = window.location;
  if (pathname === '/entrar' || pathname.startsWith('/entrar/')) return;
  goTo(signInUrl(pathname + search));
}
