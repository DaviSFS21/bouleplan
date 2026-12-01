import { Client } from 'pg';

const OWNER_EMAIL = process.env.E2E_OWNER_EMAIL ?? 'owner@example.test';

// Wipes everything the specs create. The owner and its sessions stay, because the global setup
// signed in once and every spec reuses that session.
export async function resetDatabase(): Promise<void> {
  const connectionString = process.env.E2E_DATABASE_URL;
  if (!connectionString) throw new Error('Set E2E_DATABASE_URL to reset the database.');

  const client = new Client({ connectionString });
  await client.connect();
  try {
    await client.query('truncate initiative cascade');
    await client.query('delete from calendar_event');
    await client.query('delete from introspection');
    await client.query('delete from login_token');
    await client.query(
      'delete from user_identity where user_id in (select id from app_user where email <> $1)',
      [OWNER_EMAIL],
    );
    await client.query(
      'delete from user_session where user_id in (select id from app_user where email <> $1)',
      [OWNER_EMAIL],
    );
    await client.query('delete from app_user where email <> $1', [OWNER_EMAIL]);
    await client.query('update app_user set deletion_requested_at = null where email = $1', [
      OWNER_EMAIL,
    ]);
  } finally {
    await client.end();
  }
}
