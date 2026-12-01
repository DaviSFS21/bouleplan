import Image from 'next/image';
import type { ReactNode } from 'react';
import styles from './auth.module.css';

const LOCKUP = { width: 200, height: 40 } as const;

export function AuthFrame({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <main className={styles.screen}>
      <div className={styles.card}>
        <div role="img" aria-label="Bouléplan" className={styles.lockup}>
          <Image
            src="/brand/bouleplan-lockup-horizontal-small.svg"
            alt=""
            unoptimized
            className={styles.light}
            {...LOCKUP}
          />
          <Image
            src="/brand/bouleplan-lockup-horizontal-small-grafite.svg"
            alt=""
            unoptimized
            className={styles.dark}
            {...LOCKUP}
          />
        </div>
        {children}
      </div>
    </main>
  );
}
