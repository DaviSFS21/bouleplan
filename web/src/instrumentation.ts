import * as Sentry from '@sentry/nextjs';
import { sentryOptions } from '@/sentry/options';

export function register() {
  const options = sentryOptions({
    dsn: process.env.SENTRY_DSN,
    environment: process.env.SENTRY_ENVIRONMENT,
    release: process.env.APP_VERSION,
  });
  if (options) Sentry.init(options);
}

export const onRequestError = Sentry.captureRequestError;
