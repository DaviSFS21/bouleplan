'use client';

import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { useState } from 'react';
import { useVerifyEmail } from '@/api/auth';
import type { AuthUser } from '@/api/auth-paths';
import { signInMessage } from '@/api/messages';
import { goTo } from '@/api/session-redirect';
import { AuthFrame } from './auth-frame';
import { NameStep } from './name-step';
import styles from './auth.module.css';

const MISSING_TOKEN_MESSAGE = 'Esse link não é válido. Peça um novo.';

export function ConfirmScreen() {
  const token = useSearchParams().get('token');
  const verify = useVerifyEmail();
  const [error, setError] = useState<string | null>(token ? null : MISSING_TOKEN_MESSAGE);
  const [newUser, setNewUser] = useState<AuthUser | null>(null);

  async function confirm() {
    try {
      const { user, isNew } = await verify.mutateAsync({ token: token ?? '' });
      if (isNew) setNewUser(user);
      else goTo('/');
    } catch (failure) {
      setError(signInMessage(failure));
    }
  }

  if (newUser) {
    return (
      <NameStep
        user={newUser}
        onDone={() => {
          goTo('/');
        }}
      />
    );
  }

  return (
    <AuthFrame>
      <h1 className={styles.title}>Confirmar o acesso</h1>
      {error ? (
        <>
          <p role="alert" className={[styles.notice, styles.noticeError].join(' ')}>
            {error}
          </p>
          <Link href="/entrar" className={styles.secondary}>
            Pedir um novo link
          </Link>
        </>
      ) : (
        <>
          <p className={styles.lede}>Toque em Entrar para abrir o Bouléplan neste aparelho.</p>
          <button
            type="button"
            className={styles.primary}
            disabled={verify.isPending}
            onClick={() => void confirm()}
          >
            Entrar
          </button>
        </>
      )}
    </AuthFrame>
  );
}
