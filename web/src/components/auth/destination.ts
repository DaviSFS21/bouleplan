// Only a path of this app: a full URL here would send the signed-in visitor to another site.
export function safeDestination(requested: string | null): string {
  if (!requested?.startsWith('/')) return '/';
  if (requested.startsWith('//') || requested.startsWith('/\\')) return '/';
  if (requested === '/entrar' || requested.startsWith('/entrar/')) return '/';
  if (requested.startsWith('/entrar?')) return '/';
  return requested;
}
