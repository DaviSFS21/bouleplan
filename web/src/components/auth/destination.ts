// A fixed base: only whether the target stays on it matters, so this runs on the server too.
const BASE = 'https://bouleplan.invalid';

// Only a path of this app. The URL parser is the judge, because it strips tabs and line breaks
// and reads `\` as `/`, so "/\t/evil.example" is a link to another site.
export function safeDestination(requested: string | null): string {
  if (!requested?.startsWith('/')) return '/';
  let target: URL;
  try {
    target = new URL(requested, BASE);
  } catch {
    return '/';
  }
  if (target.origin !== BASE) return '/';
  if (target.pathname === '/entrar' || target.pathname.startsWith('/entrar/')) return '/';
  return `${target.pathname}${target.search}${target.hash}`;
}
