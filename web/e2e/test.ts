import {
  expect,
  test as base,
  type Browser,
  type BrowserContext,
  type Locator,
  type Page,
} from '@playwright/test';

const violations: string[] = [];

const WATCHER = `
  document.addEventListener('securitypolicyviolation', (event) => {
    window.reportCspViolation(event.violatedDirective + ' ' + event.blockedURI);
  });
`;

async function watch(context: BrowserContext) {
  await context.exposeBinding('reportCspViolation', (_source, text: string) => {
    violations.push(text);
  });
  await context.addInitScript(WATCHER);
  const listen = (page: Page) => {
    page.on('console', (message) => {
      if (/content security policy/i.test(message.text())) violations.push(message.text());
    });
  };
  context.pages().forEach((page) => {
    listen(page);
  });
  context.on('page', listen);
}

// Every spec imports this test, so a CSP violation in any context (including the ones a spec opens itself) fails it.
export const test = base.extend<{ cspGuard: boolean }, { browser: Browser }>({
  browser: [
    async ({ browser }, use) => {
      const newContext = browser.newContext.bind(browser);
      browser.newContext = async (options) => {
        const context = await newContext(options);
        await watch(context);
        return context;
      };
      await use(browser);
      browser.newContext = newContext;
    },
    { scope: 'worker' },
  ],
  cspGuard: [
    async ({ browser }, use) => {
      // Depending on the worker's browser makes sure its contexts are watched.
      expect(browser.isConnected()).toBe(true);
      violations.length = 0;
      await use(true);
      expect(violations, 'Content Security Policy violations').toEqual([]);
    },
    { auto: true },
  ],
});

export { expect };
export type { Locator, Page };
