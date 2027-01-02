'use client';

import { CircleAlert, Save } from 'lucide-react';
import {
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
  type KeyboardEvent,
  type ReactNode,
} from 'react';
import { Icon } from '@/components/icon/icon';
import { CANCEL_ON_DISMISS } from '@/components/focus-trap/cancel-editing';
import styles from './quick-create-field.module.css';

const DEFAULT_MAX_LENGTH = 200;

interface QuickCreateFieldProps {
  triggerLabel: string;
  inputLabel: string;
  placeholder: string;
  blankMessage: string;
  errorMessage: (failure: unknown) => string;
  onCreate: (name: string) => Promise<void>;
  keepOpen?: boolean;
  // Each new positive value opens the field and focuses it.
  openSignal?: number;
  variant?: 'index' | 'task';
  maxLength?: number;
  // Extra controls shown under the input, inside the same field.
  children?: ReactNode;
  triggerData?: string;
}

export function QuickCreateField({
  triggerLabel,
  inputLabel,
  placeholder,
  blankMessage,
  errorMessage,
  onCreate,
  keepOpen = false,
  openSignal = 0,
  variant = 'index',
  maxLength = DEFAULT_MAX_LENGTH,
  children,
  triggerData,
}: Readonly<QuickCreateFieldProps>) {
  const [open, setOpen] = useState(false);
  const [handledSignal, setHandledSignal] = useState(0);
  const [name, setName] = useState('');
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const restoreFocus = useRef(false);
  const input = useRef<HTMLInputElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const field = useRef<HTMLDivElement>(null);
  const errorId = useId();
  const hintId = useId();

  if (openSignal !== handledSignal) {
    setHandledSignal(openSignal);
    if (openSignal > 0) setOpen(true);
  }

  const wraps = variant === 'task';
  const Control = (wraps ? 'textarea' : 'input') as 'input';

  useLayoutEffect(() => {
    const element = input.current;
    if (!wraps || !element) return;
    element.style.height = 'auto';
    if (element.scrollHeight > 0) element.style.height = `${String(element.scrollHeight)}px`;
  }, [name, open, wraps]);

  useEffect(() => {
    if (open) input.current?.focus();
  }, [open, openSignal]);

  useEffect(() => {
    if (!open && restoreFocus.current) {
      trigger.current?.focus();
      restoreFocus.current = false;
    }
  }, [open]);

  function close() {
    setOpen(false);
    setName('');
    setError(null);
  }

  async function submit() {
    const trimmed = name.trim();
    if (trimmed === '') {
      setError(blankMessage);
      return;
    }
    setPending(true);
    setError(null);
    try {
      await onCreate(trimmed);
      if (keepOpen) setName('');
      else close();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setPending(false);
    }
  }

  function handleKeyDown(event: KeyboardEvent<HTMLElement>) {
    if (pending) return;
    // Enter on a select would reopen its options instead of saving.
    const submits =
      event.ctrlKey ||
      event.metaKey ||
      event.target === input.current ||
      event.target instanceof HTMLSelectElement;
    if (event.key === 'Enter' && submits && !event.nativeEvent.isComposing) {
      event.preventDefault();
      void submit();
    } else if (event.key === 'Escape') {
      event.stopPropagation();
      close();
      restoreFocus.current = true;
    }
  }

  if (!open) {
    return (
      <button
        ref={trigger}
        type="button"
        className={[styles.new, styles[variant]].join(' ')}
        data-quick-create={triggerData}
        onClick={() => {
          setOpen(true);
        }}
      >
        {triggerLabel}
      </button>
    );
  }

  return (
    <div
      ref={field}
      className={[styles.field, styles[variant]].join(' ')}
      onKeyDown={handleKeyDown}
      onBlur={(event) => {
        const leaving = !field.current?.contains(event.relatedTarget);
        if (leaving && !pending && name === '') close();
      }}
    >
      <Control
        ref={input}
        className={error ? [styles.input, styles.inputError].join(' ') : styles.input}
        {...(wraps ? { rows: 1 } : { type: 'text' })}
        {...CANCEL_ON_DISMISS}
        maxLength={maxLength}
        placeholder={placeholder}
        aria-label={inputLabel}
        aria-invalid={error ? true : undefined}
        aria-busy={pending ? true : undefined}
        aria-describedby={error ? `${errorId} ${hintId}` : hintId}
        value={name}
        readOnly={pending}
        onChange={(event) => {
          setName(wraps ? event.target.value.replaceAll(/[\r\n]+/g, ' ') : event.target.value);
          setError(null);
        }}
      />
      {error ? (
        <p id={errorId} role="alert" className={styles.error}>
          <Icon icon={CircleAlert} size={14} />
          {error}
        </p>
      ) : null}
      {children}
      <div className={styles.foot}>
        <span id={hintId} className={styles.meta}>
          Enter cria · Esc cancela
        </span>
        {wraps ? (
          <button
            type="button"
            className={styles.save}
            aria-label="Salvar tarefa"
            disabled={pending}
            onMouseDown={(event) => {
              event.preventDefault();
            }}
            onClick={() => {
              void submit();
            }}
          >
            <Icon icon={Save} size={16} />
          </button>
        ) : null}
      </div>
    </div>
  );
}
