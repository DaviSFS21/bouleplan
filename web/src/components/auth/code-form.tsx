'use client';

import { useEffect, useRef, useState, type SubmitEvent } from 'react';
import { useStartEmailSignIn, useVerifyEmail } from '@/api/auth';
import type { SignedIn } from '@/api/auth-paths';
import {
  CODE_INCOMPLETE_MESSAGE,
  RESENT_LINK_MESSAGE,
  signInMessage,
  startEmailMessage,
} from '@/api/messages';
import { useToast } from '@/components/toast/toast';
import { TextField } from './text-field';
import styles from './auth.module.css';

export const RESEND_AFTER_MS = 60_000;
const CODE_LENGTH = 6;

interface CodeFormProps {
  email: string;
  onSignedIn: (signedIn: SignedIn) => void;
  onChangeEmail: () => void;
}

export function CodeForm({ email, onSignedIn, onChangeEmail }: Readonly<CodeFormProps>) {
  const [code, setCode] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [canResend, setCanResend] = useState(false);
  const [resends, setResends] = useState(0);
  const field = useRef<HTMLInputElement>(null);
  const verify = useVerifyEmail();
  const start = useStartEmailSignIn();
  const toast = useToast();

  useEffect(() => {
    const timer = setTimeout(() => {
      setCanResend(true);
    }, RESEND_AFTER_MS);
    return () => {
      clearTimeout(timer);
    };
  }, [resends]);

  async function submit(event: SubmitEvent) {
    event.preventDefault();
    if (code.length !== CODE_LENGTH) {
      setError(CODE_INCOMPLETE_MESSAGE);
      field.current?.focus();
      return;
    }
    try {
      onSignedIn(await verify.mutateAsync({ email, code }));
    } catch (failure) {
      setError(signInMessage(failure));
      field.current?.focus();
    }
  }

  async function resend() {
    try {
      await start.mutateAsync(email);
      setCanResend(false);
      setResends((count) => count + 1);
      toast.show({ message: RESENT_LINK_MESSAGE });
    } catch (failure) {
      toast.show({ message: startEmailMessage(failure) });
    }
  }

  return (
    <>
      <form className={styles.form} onSubmit={(event) => void submit(event)} noValidate>
        <TextField
          ref={field}
          label="Código de 6 números"
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={CODE_LENGTH}
          value={code}
          inputClassName={styles.code}
          error={error}
          onChange={(event) => {
            setCode(event.target.value.replace(/\D/g, ''));
            setError(null);
          }}
        />
        <button type="submit" className={styles.primary} disabled={verify.isPending}>
          Entrar
        </button>
      </form>
      <div className={styles.row}>
        {canResend ? (
          <button
            type="button"
            className={styles.link}
            disabled={start.isPending}
            onClick={() => void resend()}
          >
            Reenviar
          </button>
        ) : (
          <p className={styles.note}>Não chegou? Dá para pedir outro em 1 minuto.</p>
        )}
        <button type="button" className={styles.link} onClick={onChangeEmail}>
          Usar outro e-mail
        </button>
      </div>
    </>
  );
}
