'use client';

import { useRouter } from 'next/navigation';
import { useMe, useSignOut } from '@/api/auth';
import { SIGN_OUT_FAILED_MESSAGE } from '@/api/messages';
import { goTo } from '@/api/session-redirect';
import { ActionMenu } from '@/components/action-menu/action-menu';
import { useToast } from '@/components/toast/toast';
import styles from './account-menu.module.css';

export function AccountMenu() {
  const me = useMe();
  const signOut = useSignOut();
  const router = useRouter();
  const toast = useToast();
  if (!me.data) return null;
  const { name, email } = me.data;

  async function leave() {
    try {
      await signOut.mutateAsync();
      goTo('/entrar');
    } catch {
      toast.show({ message: SIGN_OUT_FAILED_MESSAGE });
    }
  }

  return (
    <ActionMenu
      label="Menu da conta"
      trigger={{
        className: styles.avatar ?? '',
        children: <span aria-hidden="true">{initialOf(name || email)}</span>,
      }}
      items={[
        { heading: name, detail: email },
        { separator: true },
        {
          label: 'Minha conta',
          onSelect: () => {
            router.push('/conta');
          },
        },
        { label: 'Sair', onSelect: () => void leave() },
      ]}
    />
  );
}

function initialOf(text: string): string {
  return text.trim().charAt(0).toLocaleUpperCase('pt-BR');
}
