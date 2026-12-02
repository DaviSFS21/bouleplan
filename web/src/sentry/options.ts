import type { ErrorEvent } from '@sentry/nextjs';

const EMAIL = /[\w.+-]+@[\w-]+(?:\.[\w-]+)+/g;

function scrub(text: string | undefined): string | undefined {
  return text?.replace(EMAIL, '[email]');
}

export function scrubEvent(event: ErrorEvent): ErrorEvent {
  if (event.request) {
    delete event.request.cookies;
    delete event.request.headers;
    delete event.request.data;
  }
  delete event.user;
  if (event.message) event.message = scrub(event.message);
  if (event.logentry?.message) event.logentry.message = scrub(event.logentry.message) ?? '';
  for (const exception of event.exception?.values ?? []) {
    if (exception.value) exception.value = scrub(exception.value);
  }
  return event;
}

function nonEmpty(value: string | undefined): string | undefined {
  return value === '' ? undefined : value;
}

export function sentryOptions({
  dsn,
  environment,
  release,
}: {
  dsn?: string;
  environment?: string;
  release?: string;
}) {
  if (!dsn) return null;
  return {
    dsn,
    environment: nonEmpty(environment),
    release: nonEmpty(release),
    sendDefaultPii: false,
    tracesSampleRate: 0,
    beforeSend: scrubEvent,
  };
}
