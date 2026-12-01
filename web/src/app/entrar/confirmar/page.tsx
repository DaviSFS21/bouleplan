import { Suspense } from 'react';
import { ConfirmScreen } from '@/components/auth/confirm-screen';

export default function Confirm() {
  return (
    <Suspense>
      <ConfirmScreen />
    </Suspense>
  );
}
