export const dynamic = 'force-dynamic';

const TIMEOUT_MS = 3_000;

function withoutTrailingSlashes(url: string): string {
  let end = url.length;
  while (end > 0 && url[end - 1] === '/') end -= 1;
  return url.slice(0, end);
}

async function apiIsReady(): Promise<boolean> {
  const base = withoutTrailingSlashes(process.env.API_URL ?? 'http://localhost:8080');
  try {
    const response = await fetch(`${base}/q/health/ready`, {
      cache: 'no-store',
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
    return response.ok;
  } catch {
    return false;
  }
}

export async function GET() {
  const ready = await apiIsReady();
  return Response.json(
    { status: ready ? 'ok' : 'unavailable' },
    { status: ready ? 200 : 503, headers: { 'Cache-Control': 'no-store' } },
  );
}
