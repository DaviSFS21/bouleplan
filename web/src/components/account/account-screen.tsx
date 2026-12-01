'use client';

import { useState } from 'react';
import { useDeleteAccount, useMe, useSignOutEverywhere, useUpdateAccountName } from '@/api/auth';
import {
  BLANK_ACCOUNT_NAME_MESSAGE,
  DELETE_ACCOUNT_FAILED_MESSAGE,
  LOAD_ACCOUNT_FAILED_MESSAGE,
  SIGN_OUT_EVERYWHERE_FAILED_MESSAGE,
  accountNameMessage,
} from '@/api/messages';
import { goTo } from '@/api/session-redirect';
import { ConfirmDialog } from '@/components/confirm-dialog/confirm-dialog';
import { InlineText } from '@/components/inline-text/inline-text';
import { Loading } from '@/components/loading/loading';
import { Presence } from '@/components/motion/presence';
import { useToast } from '@/components/toast/toast';
import styles from './account-screen.module.css';

const NAME_MAX_LENGTH = 120;

export function AccountScreen() {
  const me = useMe();
  const rename = useUpdateAccountName();
  const signOutEverywhere = useSignOutEverywhere();
  const deleteAccount = useDeleteAccount();
  const toast = useToast();
  const [nameError, setNameError] = useState<string | null>(null);
  const [confirming, setConfirming] = useState(false);

  if (!me.data) {
    if (!me.isError) {
      return (
        <main className={styles.status}>
          <div role="status" aria-label="Carregando a conta">
            <Loading />
          </div>
        </main>
      );
    }
    return (
      <main className={styles.status}>
        <p role="alert" className={styles.message}>
          {LOAD_ACCOUNT_FAILED_MESSAGE}
        </p>
        <button
          type="button"
          className={styles.action}
          onClick={() => {
            void me.refetch();
          }}
        >
          Tentar de novo
        </button>
      </main>
    );
  }

  async function saveName(name: string) {
    setNameError(null);
    try {
      await rename.mutateAsync(name);
    } catch (failure) {
      setNameError(accountNameMessage(failure));
    }
  }

  async function leaveEverywhere() {
    try {
      await signOutEverywhere.mutateAsync();
      goTo('/entrar');
    } catch {
      toast.show({ message: SIGN_OUT_EVERYWHERE_FAILED_MESSAGE });
    }
  }

  async function confirmDeletion() {
    try {
      await deleteAccount.mutateAsync();
      goTo('/entrar?aviso=conta-excluida');
    } catch {
      setConfirming(false);
      toast.show({ message: DELETE_ACCOUNT_FAILED_MESSAGE });
    }
  }

  return (
    <main className={styles.screen}>
      <div className={styles.sheet}>
        <header>
          <p className={styles.overline}>Conta</p>
          <h1 className={styles.title}>Minha conta</h1>
        </header>
        <dl className={styles.fields}>
          <div>
            <dt className={styles.fieldLabel}>Nome</dt>
            <dd className={styles.fieldValue}>
              <InlineText
                label="Nome"
                value={me.data.name}
                trim
                maxLength={NAME_MAX_LENGTH}
                error={nameError}
                validate={(value) => (value === '' ? BLANK_ACCOUNT_NAME_MESSAGE : null)}
                onCommit={(name) => void saveName(name)}
              />
            </dd>
          </div>
          <div>
            <dt className={styles.fieldLabel}>E-mail</dt>
            <dd className={styles.fieldValue}>
              <span className={styles.email}>{me.data.email}</span>
            </dd>
          </div>
        </dl>
        <section className={styles.section} aria-labelledby="sessions-heading">
          <h2 id="sessions-heading" className={styles.heading}>
            Aparelhos
          </h2>
          <p className={styles.text}>
            Encerra o acesso neste e em todos os outros aparelhos. Para voltar, é só pedir um novo
            link.
          </p>
          <button
            type="button"
            className={styles.action}
            disabled={signOutEverywhere.isPending}
            onClick={() => void leaveEverywhere()}
          >
            Sair de todos os aparelhos
          </button>
        </section>
        <section className={styles.section} aria-labelledby="deletion-heading">
          <h2 id="deletion-heading" className={styles.heading}>
            Excluir conta
          </h2>
          <p className={styles.text}>
            Sua conta e tudo o que há nela deixam de aparecer na hora e são apagados de vez em 30
            dias.
          </p>
          <button
            type="button"
            className={styles.action}
            onClick={() => {
              setConfirming(true);
            }}
          >
            Excluir conta
          </button>
        </section>
      </div>
      <Presence>
        {confirming ? (
          <ConfirmDialog
            key="delete-account"
            title="Excluir sua conta?"
            confirmLabel="Excluir minha conta"
            pending={deleteAccount.isPending}
            onConfirm={() => void confirmDeletion()}
            onCancel={() => {
              setConfirming(false);
            }}
          >
            <p>Você sai agora, e sua conta e todos os seus dados são apagados de vez em 30 dias.</p>
            <p>Se mudar de ideia nesse prazo, é só entrar de novo para cancelar a exclusão.</p>
          </ConfirmDialog>
        ) : null}
      </Presence>
    </main>
  );
}
