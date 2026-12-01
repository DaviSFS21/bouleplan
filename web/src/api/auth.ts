import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import createClient from 'openapi-fetch';
import type { AuthPaths, AuthUser } from './auth-paths';
import { signInOnUnauthorized, unwrap } from './client';

const authApi = createClient<AuthPaths>({ baseUrl: '/api' });
authApi.use(signInOnUnauthorized);

const meKey = ['me'] as const;

export function useMe() {
  return useQuery({ queryKey: meKey, queryFn: () => unwrap(authApi.GET('/auth/me')) });
}

export function useAuthConfig() {
  return useQuery({
    queryKey: ['auth-config'],
    queryFn: () => unwrap(authApi.GET('/auth/config')),
    staleTime: Infinity,
  });
}

export function useStartEmailSignIn() {
  return useMutation({
    mutationFn: (email: string) => unwrap(authApi.POST('/auth/email/start', { body: { email } })),
  });
}

export type Credential = { token: string } | { email: string; code: string };

export function useVerifyEmail() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (credential: Credential) =>
      unwrap(authApi.POST('/auth/email/verify', { body: credential })),
    onSuccess: ({ user }) => {
      queryClient.setQueryData<AuthUser>(meKey, user);
    },
  });
}

export function useUpdateAccountName() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (name: string) => unwrap(authApi.PATCH('/account', { body: { name } })),
    onSuccess: (user) => {
      queryClient.setQueryData<AuthUser>(meKey, user);
    },
  });
}

export function useSignOut() {
  return useMutation({ mutationFn: () => unwrap(authApi.POST('/auth/sign-out')) });
}

export function useSignOutEverywhere() {
  return useMutation({ mutationFn: () => unwrap(authApi.POST('/auth/sign-out-everywhere')) });
}

export function useDeleteAccount() {
  return useMutation({ mutationFn: () => unwrap(authApi.DELETE('/account')) });
}
