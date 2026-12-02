function originOf(dsn: string | undefined): string | undefined {
  if (!dsn) return undefined;
  try {
    return new URL(dsn).origin;
  } catch {
    return undefined;
  }
}

export function buildCsp({
  nonce,
  development,
  sentryDsn,
}: {
  nonce: string;
  development: boolean;
  sentryDsn?: string;
}): string {
  const sentryOrigin = originOf(sentryDsn);
  const scriptSrc = ["'self'", `'nonce-${nonce}'`, "'strict-dynamic'"];
  if (development) scriptSrc.push("'unsafe-eval'");
  const connectSrc = ["'self'"];
  if (sentryOrigin) connectSrc.push(sentryOrigin);
  return [
    "default-src 'self'",
    `script-src ${scriptSrc.join(' ')}`,
    "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data: blob:",
    "font-src 'self'",
    `connect-src ${connectSrc.join(' ')}`,
    "frame-ancestors 'none'",
    "base-uri 'self'",
    "form-action 'self'",
    "object-src 'none'",
  ].join('; ');
}
