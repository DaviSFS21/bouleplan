// Hand-written until the contract carries /auth and /account; replaced by schema.d.ts then.
export interface AuthUser {
  id: string;
  name: string;
  email: string;
}

export interface SignedIn {
  user: AuthUser;
  isNew: boolean;
}

interface Parameters {
  query?: never;
  header?: never;
  path?: never;
  cookie?: never;
}

interface Call<Result> {
  parameters: Parameters;
  requestBody?: never;
  responses: Result;
}

interface CallWith<Body, Result> {
  parameters: Parameters;
  requestBody: { content: { 'application/json': Body } };
  responses: Result;
}

interface Json<T> {
  headers: Record<string, unknown>;
  content: { 'application/json': T };
}
interface Empty {
  headers: Record<string, unknown>;
  content?: never;
}

export interface AuthPaths {
  '/auth/config': { get: Call<{ 200: Json<{ googleEnabled: boolean }> }> };
  '/auth/me': { get: Call<{ 200: Json<AuthUser> }> };
  '/auth/email/start': { post: CallWith<{ email: string }, { 202: Empty }> };
  '/auth/email/verify': {
    post: CallWith<{ token: string } | { email: string; code: string }, { 200: Json<SignedIn> }>;
  };
  '/auth/sign-out': { post: Call<{ 204: Empty }> };
  '/auth/sign-out-everywhere': { post: Call<{ 204: Empty }> };
  '/account': {
    patch: CallWith<{ name: string }, { 200: Json<AuthUser> }>;
    delete: Call<{ 204: Empty }>;
  };
}
