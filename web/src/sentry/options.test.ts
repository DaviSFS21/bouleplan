import type { ErrorEvent } from '@sentry/nextjs';
import { describe, expect, it } from 'vitest';
import { scrubEvent, sentryOptions } from './options';

describe('sentryOptions', () => {
  it('is null without a DSN', () => {
    expect(sentryOptions({})).toBeNull();
    expect(sentryOptions({ dsn: '' })).toBeNull();
  });

  it('keeps PII, tracing and replay off', () => {
    const options = sentryOptions({
      dsn: 'https://key@o1.ingest.sentry.io/2',
      environment: 'staging',
      release: 'abc123',
    });

    expect(options).toMatchObject({
      dsn: 'https://key@o1.ingest.sentry.io/2',
      environment: 'staging',
      release: 'abc123',
      sendDefaultPii: false,
      tracesSampleRate: 0,
    });
    expect(options?.beforeSend).toBe(scrubEvent);
    expect(options).not.toHaveProperty('replaysSessionSampleRate');
  });

  it('omits an empty environment and release', () => {
    const options = sentryOptions({ dsn: 'https://key@o1.ingest.sentry.io/2', environment: '' });

    expect(options?.environment).toBeUndefined();
    expect(options?.release).toBeUndefined();
  });
});

describe('scrubEvent', () => {
  it('drops request cookies, headers and body and keeps the rest', () => {
    const event: ErrorEvent = {
      type: undefined,
      request: {
        url: 'https://app.test/semana',
        method: 'POST',
        cookies: { a: 'b' },
        headers: { cookie: 'x=y' },
        data: { email: 'ana@example.test' },
      },
      user: { email: 'ana@example.test', ip_address: '1.2.3.4' },
    };

    expect(scrubEvent(event).request).toEqual({ url: 'https://app.test/semana', method: 'POST' });
    expect(scrubEvent(event).user).toBeUndefined();
  });

  it('scrubs email addresses from messages and exception values', () => {
    const event: ErrorEvent = {
      type: undefined,
      message: 'Failed for ana@example.test',
      logentry: { message: 'Failed for %s', params: ['bruno@example.test'] },
      exception: {
        values: [{ value: 'Invalid ana.souza+x@mail.example.com or bruno@example.test' }, {}],
      },
    };

    const scrubbed = scrubEvent(event);

    expect(scrubbed.message).toBe('Failed for [email]');
    expect(scrubbed.logentry?.message).toBe('Failed for %s');
    expect(scrubbed.exception?.values?.[0]?.value).toBe('Invalid [email] or [email]');
    expect(scrubbed.exception?.values?.[1]?.value).toBeUndefined();
  });

  it('accepts an event with nothing to scrub', () => {
    expect(scrubEvent({ type: undefined })).toEqual({ type: undefined });
  });
});
