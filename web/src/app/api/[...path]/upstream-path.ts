const MAX_DECODINGS = 5;

function decodeFully(path: string): string | null {
  let current = path;
  for (let round = 0; round < MAX_DECODINGS; round++) {
    let next: string;
    try {
      next = decodeURIComponent(current);
    } catch {
      return null;
    }
    if (next === current) return current;
    current = next;
  }
  return null;
}

// The path as any layer behind this one could read it: decoded until stable, without `;params`,
// with backslashes as slashes and dot segments resolved. Null when it cannot be read at all.
export function normalizeApiPath(rawPath: string): string[] | null {
  const decoded = decodeFully(rawPath);
  if (decoded === null) return null;
  const segments: string[] = [];
  for (const piece of decoded.replaceAll('\\', '/').split('/')) {
    const segment = piece.split(';')[0] ?? '';
    if (segment === '' || segment === '.') continue;
    if (segment === '..') segments.pop();
    else segments.push(segment);
  }
  return segments;
}

// Only the health probe of the API's management paths is reachable.
export function isManagementPath(segments: readonly string[]): boolean {
  const [first, second] = segments;
  return first?.toLowerCase() === 'q' && second?.toLowerCase() !== 'health';
}

export function upstreamPath(segments: readonly string[], keepTrailingSlash: boolean): string {
  const path = `/${segments.map((segment) => encodeURIComponent(segment)).join('/')}`;
  return keepTrailingSlash && segments.length > 0 ? `${path}/` : path;
}
