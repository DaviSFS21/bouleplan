'use client';

import { useSearchParams } from 'next/navigation';
import { useEffect, useRef, useState } from 'react';
import type { AuthUser, SignedIn } from '@/api/types';
import { goTo } from '@/api/session-redirect';
import { AuthFrame } from './auth-frame';
import { CodeForm } from './code-form';
import { safeDestination } from './destination';
import { EmailForm, type SignInNotice } from './email-form';
import { NameStep } from './name-step';
import styles from './auth.module.css';

function noticeOf(params: URLSearchParams): SignInNotice {
  if (params.get('erro') === 'convite') return 'invite';
  if (params.get('erro') === 'google') return 'google';
  if (params.get('aviso') === 'conta-excluida') return 'account-deleted';
  return null;
}

export function SignInScreen() {
  const params = useSearchParams();
  const destination = safeDestination(params.get('volta'));
  const [email, setEmail] = useState('');
  const [sent, setSent] = useState(false);
  const [newUser, setNewUser] = useState<AuthUser | null>(null);
  const heading = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    if (sent) heading.current?.focus();
  }, [sent]);

  function finish({ user, isNew }: SignedIn) {
    if (isNew) setNewUser(user);
    else goTo(destination);
  }

  if (newUser) {
    return (
      <NameStep
        user={newUser}
        onDone={() => {
          goTo(destination);
        }}
      />
    );
  }

  return (
    <AuthFrame>
      {sent ? (
        <>
          <h1 ref={heading} tabIndex={-1} className={styles.title}>
            Enviamos um link para {email}
          </h1>
          <p className={styles.lede}>
            Abra o link neste aparelho ou digite aqui o código de 6 números que veio no mesmo
            e-mail. Vale por 15 minutos.
          </p>
          <CodeForm
            email={email}
            onSignedIn={finish}
            onChangeEmail={() => {
              setSent(false);
            }}
          />
        </>
      ) : (
        <EmailForm
          initialEmail={email}
          notice={noticeOf(params)}
          onSent={(sentTo) => {
            setEmail(sentTo);
            setSent(true);
          }}
        />
      )}
    </AuthFrame>
  );
}
