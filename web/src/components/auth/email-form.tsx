'use client';

import { useRef, useState, type SubmitEvent } from 'react';
import { useAuthConfig, useStartEmailSignIn } from '@/api/auth';
import {
  ACCOUNT_DELETED_NOTICE,
  GOOGLE_FAILED_MESSAGE,
  BLANK_EMAIL_MESSAGE,
  INVITE_ONLY_MESSAGE,
  startEmailMessage,
} from '@/api/messages';
import { TextField } from './text-field';
import styles from './auth.module.css';

export type SignInNotice = 'invite' | 'google' | 'account-deleted' | null;

interface EmailFormProps {
  initialEmail: string;
  notice: SignInNotice;
  onSent: (email: string) => void;
}

export function EmailForm({ initialEmail, notice, onSent }: Readonly<EmailFormProps>) {
  const [email, setEmail] = useState(initialEmail);
  const [error, setError] = useState<string | null>(null);
  const field = useRef<HTMLInputElement>(null);
  const start = useStartEmailSignIn();
  const config = useAuthConfig();

  async function submit(event: SubmitEvent) {
    event.preventDefault();
    const trimmed = email.trim();
    if (trimmed === '') {
      setError(BLANK_EMAIL_MESSAGE);
      field.current?.focus();
      return;
    }
    try {
      await start.mutateAsync(trimmed);
      onSent(trimmed);
    } catch (failure) {
      setError(startEmailMessage(failure));
      field.current?.focus();
    }
  }

  return (
    <>
      <h1 className={styles.title}>Entrar</h1>
      <p className={styles.lede}>Sem senha: enviamos um link de acesso para o seu e-mail.</p>
      {notice === 'invite' ? (
        <p role="alert" className={[styles.notice, styles.noticeError].join(' ')}>
          {INVITE_ONLY_MESSAGE}
        </p>
      ) : null}
      {notice === 'google' ? (
        <p role="alert" className={[styles.notice, styles.noticeError].join(' ')}>
          {GOOGLE_FAILED_MESSAGE}
        </p>
      ) : null}
      {notice === 'account-deleted' ? (
        <p role="status" className={styles.notice}>
          {ACCOUNT_DELETED_NOTICE}
        </p>
      ) : null}
      <form className={styles.form} onSubmit={(event) => void submit(event)} noValidate>
        <TextField
          ref={field}
          label="E-mail"
          type="email"
          inputMode="email"
          autoComplete="email"
          value={email}
          error={error}
          onChange={(event) => {
            setEmail(event.target.value);
            setError(null);
          }}
        />
        <button type="submit" className={styles.primary} disabled={start.isPending}>
          Receber link de acesso
        </button>
      </form>
      {config.data?.googleEnabled === true ? (
        <>
          <p className={styles.divider} aria-hidden="true">
            ou
          </p>
          {/* eslint-disable-next-line @next/next/no-html-link-for-pages -- a full navigation: the API redirects to Google */}
          <a href="/api/auth/google/start" className={styles.secondary}>
            Entrar com Google
          </a>
        </>
      ) : null}
      <p className={styles.note}>
        Ainda em beta fechado: se você recebeu convite, use o e-mail do convite.
      </p>
    </>
  );
}
