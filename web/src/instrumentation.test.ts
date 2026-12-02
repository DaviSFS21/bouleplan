import * as Sentry from '@sentry/nextjs';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { register } from './instrumentation';

vi.mock('@sentry/nextjs', () => ({ init: vi.fn(), captureRequestError: vi.fn() }));

afterEach(() => {
  vi.unstubAllEnvs();
  vi.mocked(Sentry.init).mockClear();
});

describe('register', () => {
  it('does not start Sentry without a DSN', () => {
    vi.stubEnv('SENTRY_DSN', '');

    register();

    expect(Sentry.init).not.toHaveBeenCalled();
  });

  it('starts Sentry from the runtime variables', () => {
    vi.stubEnv('SENTRY_DSN', 'https://key@o1.ingest.sentry.io/2');
    vi.stubEnv('SENTRY_ENVIRONMENT', 'production');
    vi.stubEnv('APP_VERSION', 'sha1');

    register();

    expect(Sentry.init).toHaveBeenCalledWith(
      expect.objectContaining({
        dsn: 'https://key@o1.ingest.sentry.io/2',
        environment: 'production',
        release: 'sha1',
      }),
    );
  });
});
