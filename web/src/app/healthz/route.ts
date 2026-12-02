export const dynamic = 'force-dynamic';

const TIMEOUT_MS = 3_000;

async function apiIsReady(): Promise<boolean> {
  const base = (process.env.API_URL ?? 'http://localhost:8080').replace(/\/+$/, '');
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
