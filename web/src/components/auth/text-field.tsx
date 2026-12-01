import { CircleAlert } from 'lucide-react';
import { useId, type ComponentProps } from 'react';
import { Icon } from '@/components/icon/icon';
import styles from './auth.module.css';

interface TextFieldProps extends Omit<ComponentProps<'input'>, 'id' | 'className'> {
  label: string;
  error?: string | null;
  inputClassName?: string;
}

export function TextField({ label, error, inputClassName, ...input }: Readonly<TextFieldProps>) {
  const id = useId();
  const errorId = useId();
  return (
    <div className={styles.field}>
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      <input
        {...input}
        id={id}
        className={[styles.input, inputClassName ?? ''].join(' ').trim()}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? errorId : undefined}
      />
      {error ? (
        <p id={errorId} role="alert" className={styles.error}>
          <Icon icon={CircleAlert} size={14} />
          {error}
        </p>
      ) : null}
    </div>
  );
}
