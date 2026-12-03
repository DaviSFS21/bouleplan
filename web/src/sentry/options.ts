import type { ErrorEvent } from '@sentry/nextjs';

const LOCAL_PART_END = /[\w.+-]/;

function looksLikeEmail(token: string): boolean {
  const at = token.indexOf('@');
  if (at < 1 || !LOCAL_PART_END.test(token.charAt(at - 1))) return false;
  const domain = token.slice(at + 1);
  return !domain.includes('/') && domain.indexOf('.') > 0;
}

function scrub(text: string | undefined): string | undefined {
  return text
    ?.split(/(\s+)/)
    .map((token) => (looksLikeEmail(token) ? '[email]' : token))
    .join('');
}

function stripQuery(url: string): string {
  return url.split('#')[0]?.split('?')[0] ?? '';
}

function scrubParam(param: unknown): unknown {
  return typeof param === 'string' ? scrub(param) : param;
}

export function scrubEvent(event: ErrorEvent): ErrorEvent {
  if (event.request) {
    delete event.request.cookies;
    delete event.request.headers;
    delete event.request.data;
    delete event.request.query_string;
    if (event.request.url) event.request.url = stripQuery(event.request.url);
  }
  delete event.user;
  if (event.message) event.message = scrub(event.message);
  if (event.logentry?.message) event.logentry.message = scrub(event.logentry.message) ?? '';
  if (event.logentry?.params) {
    event.logentry.params = event.logentry.params.map((param) => scrubParam(param));
  }
  for (const exception of event.exception?.values ?? []) {
    if (exception.value) exception.value = scrub(exception.value);
    for (const frame of exception.stacktrace?.frames ?? []) {
      if (frame.filename) frame.filename = stripQuery(frame.filename);
      if (frame.abs_path) frame.abs_path = stripQuery(frame.abs_path);
    }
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
    maxBreadcrumbs: 0,
    beforeSend: scrubEvent,
  };
}
