import { createHash, createSign, generateKeyPairSync, randomUUID } from 'node:crypto';
import { createServer, type IncomingMessage, type Server, type ServerResponse } from 'node:http';

export const GOOGLE_STUB_PORT = Number(process.env.GOOGLE_STUB_PORT ?? 9099);
export const GOOGLE_STUB_URL = `http://localhost:${String(GOOGLE_STUB_PORT)}`;
const CLIENT_ID = 'e2e-client-id';
const CLIENT_SECRET = 'e2e-client-secret';
const KEY_ID = 'e2e-key';

export interface GoogleIdentity {
  sub: string;
  email: string;
  name: string;
}

interface Grant {
  challenge: string;
  nonce: string;
  redirectUri: string;
  identity: GoogleIdentity;
}

function base64url(input: Buffer | string): string {
  return Buffer.from(input).toString('base64url');
}

async function readBody(request: IncomingMessage): Promise<string> {
  const chunks: Buffer[] = [];
  for await (const chunk of request) chunks.push(chunk as Buffer);
  return Buffer.concat(chunks).toString('utf8');
}

function clientCredentials(request: IncomingMessage, form: URLSearchParams) {
  const basic = /^Basic (.+)$/.exec(request.headers.authorization ?? '')?.[1];
  if (basic) {
    const [id, secret] = Buffer.from(basic, 'base64').toString('utf8').split(':');
    return { id, secret };
  }
  return { id: form.get('client_id'), secret: form.get('client_secret') };
}

// A stand-in for Google's authorization server: it signs in as whoever the specs said, over the
// same code + PKCE flow, and signs the ID token with a key made at start.
export function startGoogleStub(): Promise<{ stop: () => Promise<void> }> {
  const { publicKey, privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
  const jwk = { ...publicKey.export({ format: 'jwk' }), kid: KEY_ID, alg: 'RS256', use: 'sig' };
  const grants = new Map<string, Grant>();
  let identity: GoogleIdentity = { sub: 'stub-sub', email: 'nobody@example.test', name: 'Nobody' };

  function idToken({ identity: who, nonce }: Grant): string {
    const header = base64url(JSON.stringify({ alg: 'RS256', typ: 'JWT', kid: KEY_ID }));
    const now = Math.floor(Date.now() / 1000);
    const claims = base64url(
      JSON.stringify({
        iss: GOOGLE_STUB_URL,
        aud: CLIENT_ID,
        sub: who.sub,
        email: who.email,
        email_verified: true,
        name: who.name,
        nonce,
        iat: now,
        exp: now + 3600,
      }),
    );
    const signature = createSign('RSA-SHA256').update(`${header}.${claims}`).sign(privateKey);
    return `${header}.${claims}.${base64url(signature)}`;
  }

  function json(response: ServerResponse, status: number, body: unknown) {
    response.writeHead(status, { 'content-type': 'application/json' });
    response.end(JSON.stringify(body));
  }

  function authorize(url: URL, response: ServerResponse) {
    const { searchParams: query } = url;
    const redirectUri = query.get('redirect_uri');
    if (query.get('client_id') !== CLIENT_ID || !redirectUri) {
      json(response, 400, { error: 'invalid_request' });
      return;
    }
    const code = randomUUID();
    grants.set(code, {
      challenge: query.get('code_challenge') ?? '',
      nonce: query.get('nonce') ?? '',
      redirectUri,
      identity,
    });
    const back = new URL(redirectUri);
    back.searchParams.set('code', code);
    back.searchParams.set('state', query.get('state') ?? '');
    response.writeHead(302, { location: back.toString() });
    response.end();
  }

  async function token(request: IncomingMessage, response: ServerResponse) {
    const form = new URLSearchParams(await readBody(request));
    const { id, secret } = clientCredentials(request, form);
    const grant = grants.get(form.get('code') ?? '');
    grants.delete(form.get('code') ?? '');
    const verifier = form.get('code_verifier') ?? '';
    const proven = createHash('sha256').update(verifier).digest('base64url') === grant?.challenge;
    const valid =
      id === CLIENT_ID &&
      secret === CLIENT_SECRET &&
      grant !== undefined &&
      proven &&
      form.get('redirect_uri') === grant.redirectUri;
    if (!valid) {
      json(response, 400, { error: 'invalid_grant' });
      return;
    }
    json(response, 200, {
      access_token: randomUUID(),
      token_type: 'Bearer',
      expires_in: 3600,
      id_token: idToken(grant),
    });
  }

  async function handle(request: IncomingMessage, response: ServerResponse) {
    const url = new URL(request.url ?? '/', GOOGLE_STUB_URL);
    if (request.method === 'GET' && url.pathname === '/authorize') authorize(url, response);
    else if (request.method === 'POST' && url.pathname === '/token') await token(request, response);
    else if (request.method === 'GET' && url.pathname === '/jwks')
      json(response, 200, { keys: [jwk] });
    else if (request.method === 'POST' && url.pathname === '/__identity') {
      identity = JSON.parse(await readBody(request)) as GoogleIdentity;
      json(response, 200, identity);
    } else json(response, 404, { error: 'not_found' });
  }

  return new Promise((resolve, reject) => {
    const server: Server = createServer((request, response) => {
      void handle(request, response);
    });
    server.once('error', reject);
    server.listen(GOOGLE_STUB_PORT, '0.0.0.0', () => {
      resolve({
        stop: () =>
          new Promise<void>((done) => {
            server.close(() => {
              done();
            });
            server.closeAllConnections();
          }),
      });
    });
  });
}

// Chooses who the stub signs in as next; the specs run in other processes than the stub.
export async function signInToGoogleAs(identity: GoogleIdentity): Promise<void> {
  const response = await fetch(`${GOOGLE_STUB_URL}/__identity`, {
    method: 'POST',
    body: JSON.stringify(identity),
  });
  if (!response.ok) throw new Error(`Google stub answered ${String(response.status)}`);
}
