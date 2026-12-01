import { Suspense } from 'react';
import { SignInScreen } from '@/components/auth/sign-in-screen';

export default function SignIn() {
  return (
    <Suspense>
      <SignInScreen />
    </Suspense>
  );
}
