import { describe, expect, it } from 'vitest';
import { buildCsp } from './csp';

function directive(csp: string, name: string): string[] {
  const found = csp.split('; ').find((part) => part.startsWith(`${name} `));
  return found?.split(' ').slice(1) ?? [];
}

describe('buildCsp', () => {
  it('builds the enforcing policy with the nonce', () => {
    expect(buildCsp({ nonce: 'abc', development: false })).toBe(
      [
        "default-src 'self'",
        "script-src 'self' 'nonce-abc' 'strict-dynamic'",
        "style-src 'self' 'unsafe-inline'",
        "img-src 'self' data: blob:",
        "font-src 'self'",
        "connect-src 'self'",
        "frame-ancestors 'none'",
        "base-uri 'self'",
        "form-action 'self'",
        "object-src 'none'",
      ].join('; '),
    );
  });

  it('allows eval only in development', () => {
    expect(directive(buildCsp({ nonce: 'n', development: true }), 'script-src')).toContain(
      "'unsafe-eval'",
    );
    expect(buildCsp({ nonce: 'n', development: false })).not.toContain('unsafe-eval');
  });

  it('adds only the origin of the Sentry DSN to connect-src', () => {
    const csp = buildCsp({
      nonce: 'n',
      development: false,
      sentryDsn: 'https://key@o123.ingest.sentry.io/456',
    });

    expect(directive(csp, 'connect-src')).toEqual(["'self'", 'https://o123.ingest.sentry.io']);
  });

  it.each([undefined, '', 'not a url'])('ignores the DSN %j', (sentryDsn) => {
    const csp = buildCsp({ nonce: 'n', development: false, sentryDsn });

    expect(directive(csp, 'connect-src')).toEqual(["'self'"]);
  });
});
