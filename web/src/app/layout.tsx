import type { Metadata } from 'next';
import { Fraunces, Spectral, Work_Sans } from 'next/font/google';
import type { ReactNode } from 'react';
import { AppShell } from '@/components/app-nav/app-shell';
import { SentryClient } from '@/components/sentry/sentry-client';
import { Providers } from '@/components/providers/providers';
import '@/styles/globals.css';

const display = Fraunces({
  subsets: ['latin'],
  style: ['normal', 'italic'],
  weight: ['400', '600'],
  variable: '--font-display',
  fallback: ['Georgia', 'serif'],
});

const body = Spectral({
  subsets: ['latin'],
  style: ['normal', 'italic'],
  weight: ['400', '500', '600'],
  variable: '--font-body',
  fallback: ['Georgia', 'serif'],
});

const ui = Work_Sans({
  subsets: ['latin'],
  style: ['normal', 'italic'],
  weight: ['300', '400', '500', '600'],
  variable: '--font-ui',
  fallback: ['-apple-system', 'BlinkMacSystemFont', 'sans-serif'],
});

// Rendered per request: the CSP nonce and the Sentry settings are runtime values.
export const dynamic = 'force-dynamic';

export const metadata: Metadata = {
  title: 'Bouléplan',
  description: 'Gerenciador pessoal de iniciativas e tarefas.',
};

export default function RootLayout({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <html lang="pt-BR" className={`${display.variable} ${body.variable} ${ui.variable}`}>
      <body>
        <SentryClient
          dsn={process.env.SENTRY_DSN}
          environment={process.env.SENTRY_ENVIRONMENT}
          release={process.env.APP_VERSION}
        />
        <Providers>
          <AppShell>{children}</AppShell>
        </Providers>
      </body>
    </html>
  );
}
