'use client';

import * as Sentry from '@sentry/nextjs';
import { useEffect } from 'react';
import { sentryOptions } from '@/sentry/options';

export function SentryClient({
  dsn,
  environment,
  release,
}: Readonly<{ dsn?: string; environment?: string; release?: string }>) {
  useEffect(() => {
    const options = sentryOptions({ dsn, environment, release });
    if (options && !Sentry.getClient()) Sentry.init(options);
  }, [dsn, environment, release]);
  return null;
}
