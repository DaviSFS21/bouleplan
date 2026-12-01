const MAILPIT_URL = process.env.MAILPIT_URL ?? 'http://localhost:8025';

interface Message {
  ID: string;
}

interface Email {
  Text: string;
}

export interface SignInEmail {
  code: string;
  link: string;
}

function search(address: string): string {
  return `${MAILPIT_URL}/api/v1/search?query=${encodeURIComponent(`to:${address}`)}`;
}

export async function clearMailbox(address: string): Promise<void> {
  await fetch(search(address), { method: 'DELETE' });
}

async function messagesTo(address: string): Promise<Message[]> {
  const response = await fetch(search(address));
  return ((await response.json()) as { messages: Message[] }).messages;
}

export async function mailCount(address: string): Promise<number> {
  return (await messagesTo(address)).length;
}

export async function waitForSignInEmail(address: string): Promise<SignInEmail> {
  const deadline = Date.now() + 15_000;
  while (Date.now() < deadline) {
    const [latest] = await messagesTo(address);
    if (latest) {
      const response = await fetch(`${MAILPIT_URL}/api/v1/message/${latest.ID}`);
      const { Text } = (await response.json()) as Email;
      const code = /\b(\d{6})\b/.exec(Text)?.[1];
      const link = /https?:\/\/\S*\/entrar\/confirmar\?token=\S+/.exec(Text)?.[0];
      if (code && link) return { code, link };
    }
    await new Promise((resolve) => setTimeout(resolve, 250));
  }
  throw new Error(`No sign-in email arrived for ${address}.`);
}
