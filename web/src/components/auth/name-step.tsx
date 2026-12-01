'use client';

import { useRef, useState, type SubmitEvent } from 'react';
import { useUpdateAccountName } from '@/api/auth';
import type { AuthUser } from '@/api/auth-paths';
import { BLANK_ACCOUNT_NAME_MESSAGE, accountNameMessage } from '@/api/messages';
import { AuthFrame } from './auth-frame';
import { TextField } from './text-field';
import styles from './auth.module.css';

interface NameStepProps {
  user: AuthUser;
  onDone: () => void;
}

export function NameStep({ user, onDone }: Readonly<NameStepProps>) {
  const [name, setName] = useState(user.name);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const field = useRef<HTMLInputElement>(null);
  const rename = useUpdateAccountName();

  async function submit(event: SubmitEvent) {
    event.preventDefault();
    const trimmed = name.trim();
    if (trimmed === '') {
      setError(BLANK_ACCOUNT_NAME_MESSAGE);
      field.current?.focus();
      return;
    }
    if (trimmed === user.name) {
      onDone();
      return;
    }
    setPending(true);
    try {
      await rename.mutateAsync(trimmed);
      onDone();
    } catch (failure) {
      setError(accountNameMessage(failure));
      setPending(false);
      field.current?.focus();
    }
  }

  return (
    <AuthFrame>
      <h1 className={styles.title}>Como podemos te chamar?</h1>
      <p className={styles.lede}>Você pode mudar isso depois, em Minha conta.</p>
      <form className={styles.form} onSubmit={(event) => void submit(event)} noValidate>
        <TextField
          ref={field}
          label="Nome"
          value={name}
          maxLength={120}
          autoComplete="name"
          error={error}
          onChange={(event) => {
            setName(event.target.value);
            setError(null);
          }}
        />
        <button type="submit" className={styles.primary} disabled={pending}>
          Continuar
        </button>
      </form>
    </AuthFrame>
  );
}
