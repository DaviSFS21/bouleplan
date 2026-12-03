import * as Sentry from '@sentry/nextjs';
import { render } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { SentryClient } from './sentry-client';

vi.mock('@sentry/nextjs', () => ({ init: vi.fn(), getClient: vi.fn() }));

beforeEach(() => {
  vi.mocked(Sentry.init).mockClear();
  vi.mocked(Sentry.getClient).mockReturnValue(undefined);
});

describe('SentryClient', () => {
  it('does nothing without a DSN', () => {
    render(<SentryClient />);

    expect(Sentry.init).not.toHaveBeenCalled();
  });

  it('starts Sentry once with the values it receives', () => {
    const { rerender } = render(
      <SentryClient dsn="https://key@o1.ingest.sentry.io/2" environment="staging" release="sha1" />,
    );
    vi.mocked(Sentry.getClient).mockReturnValue({} as ReturnType<typeof Sentry.getClient>);
    rerender(
      <SentryClient dsn="https://key@o1.ingest.sentry.io/2" environment="staging" release="s2" />,
    );

    expect(Sentry.init).toHaveBeenCalledTimes(1);
    expect(Sentry.init).toHaveBeenCalledWith(
      expect.objectContaining({ environment: 'staging', release: 'sha1', sendDefaultPii: false }),
    );
  });
});
