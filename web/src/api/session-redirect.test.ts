import { afterEach, describe, expect, it, vi } from 'vitest';
import { goTo, redirectToSignIn, signInUrl } from './session-redirect';

const assign = vi.fn();

function stubLocation(pathname: string, search = '') {
  vi.stubGlobal('location', { pathname, search, assign });
}

afterEach(() => {
  vi.unstubAllGlobals();
  assign.mockReset();
});

describe('session redirect', () => {
  it('builds the sign-in URL with the page to come back to', () => {
    expect(signInUrl('/semana?semana=2026-11-16')).toBe(
      '/entrar?volta=%2Fsemana%3Fsemana%3D2026-11-16',
    );
    expect(signInUrl('/')).toBe('/entrar');
  });

  it('navigates to the sign-in page from an app page', () => {
    stubLocation('/introspecto', '?semana=2026-11-16');

    redirectToSignIn();

    expect(assign).toHaveBeenCalledWith('/entrar?volta=%2Fintrospecto%3Fsemana%3D2026-11-16');
  });

  it.each(['/entrar', '/entrar/confirmar'])('does nothing on the sign-in page %s', (path) => {
    stubLocation(path);

    redirectToSignIn();

    expect(assign).not.toHaveBeenCalled();
  });

  it('goes to a URL with a full navigation', () => {
    stubLocation('/conta');

    goTo('/entrar');

    expect(assign).toHaveBeenCalledWith('/entrar');
  });
});
