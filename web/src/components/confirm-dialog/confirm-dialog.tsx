'use client';

import { motion, useIsPresent } from 'motion/react';
import { useCallback, useId, useLayoutEffect, useRef, useState, type ReactNode } from 'react';
import { useModalKeys } from '@/components/focus-trap/use-modal-keys';
import { useRestoreFocus } from '@/components/focus-trap/use-restore-focus';
import { useRegisterModal } from '@/components/modal-host/modal-host';
import { FADE, POP, preset } from '@/components/motion/tokens';
import styles from './confirm-dialog.module.css';

interface ConfirmDialogProps {
  title: string;
  confirmLabel: string;
  onConfirm: () => void;
  onCancel: () => void;
  pending?: boolean;
  children: ReactNode;
}

// For what cannot be taken back at once; render it inside Presence so it leaves with its veil.
export function ConfirmDialog({
  title,
  confirmLabel,
  onConfirm,
  onCancel,
  pending = false,
  children,
}: Readonly<ConfirmDialogProps>) {
  const [node, setNode] = useState<HTMLElement | null>(null);
  const attach = useCallback((element: HTMLDivElement | null) => {
    setNode(element);
  }, []);
  const cancel = useRef<HTMLButtonElement>(null);
  const titleId = useId();
  const textId = useId();
  const present = useIsPresent();
  useRegisterModal(present ? node : null);
  useRestoreFocus(present, (previous) => [previous]);
  useLayoutEffect(() => {
    cancel.current?.focus();
  }, []);
  useModalKeys(node, { onEscape: onCancel, trap: true });

  return (
    <>
      <motion.button
        type="button"
        className={styles.veil}
        aria-hidden="true"
        tabIndex={-1}
        onClick={onCancel}
        {...preset(FADE)}
      />
      <motion.div
        ref={attach}
        role="alertdialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={textId}
        inert={!present}
        className={styles.dialog}
        {...preset(POP)}
      >
        <h2 id={titleId} className={styles.title}>
          {title}
        </h2>
        <div id={textId} className={styles.text}>
          {children}
        </div>
        <div className={styles.actions}>
          <button
            ref={cancel}
            type="button"
            className={styles.secondary}
            disabled={pending}
            onClick={onCancel}
          >
            Cancelar
          </button>
          <button type="button" className={styles.primary} disabled={pending} onClick={onConfirm}>
            {confirmLabel}
          </button>
        </div>
      </motion.div>
    </>
  );
}
