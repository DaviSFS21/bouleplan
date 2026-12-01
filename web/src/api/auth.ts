import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, unwrap } from './client';
import type { AuthUser } from './types';

const meKey = ['me'] as const;

export function useMe() {
  return useQuery({ queryKey: meKey, queryFn: () => unwrap(api.GET('/auth/me')) });
}

export function useAuthConfig() {
  return useQuery({
    queryKey: ['auth-config'],
    queryFn: () => unwrap(api.GET('/auth/config')),
    staleTime: Infinity,
  });
}

export function useStartEmailSignIn() {
  return useMutation({
    mutationFn: (email: string) => unwrap(api.POST('/auth/email/start', { body: { email } })),
  });
}

export type Credential = { token: string } | { email: string; code: string };

export function useVerifyEmail() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (credential: Credential) =>
      unwrap(api.POST('/auth/email/verify', { body: credential })),
    onSuccess: ({ user }) => {
      queryClient.setQueryData<AuthUser>(meKey, user);
    },
  });
}

export function useUpdateAccountName() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (name: string) => unwrap(api.PATCH('/account', { body: { name } })),
    onSuccess: (user) => {
      queryClient.setQueryData<AuthUser>(meKey, user);
    },
  });
}

export function useSignOut() {
  return useMutation({ mutationFn: () => unwrap(api.POST('/auth/sign-out')) });
}

export function useSignOutEverywhere() {
  return useMutation({ mutationFn: () => unwrap(api.POST('/auth/sign-out-everywhere')) });
}

export function useDeleteAccount() {
  return useMutation({ mutationFn: () => unwrap(api.DELETE('/account')) });
}
