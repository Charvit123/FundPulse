import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { adminBody, nobody, operator } from '../src/test/admin-fixtures';

// Invented data in the shape of the real endpoints. No backend is needed for these tests.
async function stub(page: Page, session: unknown) {
  await page.route('**/api/v1/admin/**', (route) =>
    route.fulfill({ json: adminBody(route.request().url(), session) }),
  );
}

const phone = { width: 360, height: 740 };
const desktop = { width: 1440, height: 900 };
const pages = {
  'sign-in': ['/admin', 'Sign in', nobody],
  overview: ['/admin', 'Application', operator],
  jobs: ['/admin/jobs', 'Run for chosen days', operator],
  'rejected data': ['/admin/rejected-data?kind=PORTFOLIO_DISCLOSURE', 'Rejected data', operator],
  'data sources': ['/admin/providers', 'Demo NAV source', operator],
  'audit log': ['/admin/audit-log', 'Audit log', operator],
} as const;

async function open(page: Page, [path, heading, session]: readonly [string, string, unknown]) {
  await stub(page, session);
  await page.goto(path);
  await expect(page.getByRole('heading', { name: heading })).toBeVisible();
  await expect(page.getByText(/^Loading/)).toHaveCount(0);
}

async function expectNoViolations(page: Page) {
  const { violations } = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'])
    .analyze();
  expect(violations).toEqual([]);
}

for (const [title, target] of Object.entries(pages)) {
  for (const colorScheme of ['light', 'dark'] as const) {
    for (const [name, viewport] of Object.entries({ phone, desktop })) {
      test(`${title} has no accessibility violations, ${colorScheme}, ${name}`, async ({
        page,
      }) => {
        await page.setViewportSize(viewport);
        await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
        await open(page, target);
        await expectNoViolations(page);
      });
    }
  }

  for (const width of [320, 761, 1081]) {
    test(`${title} does not scroll sideways at ${width} px`, async ({ page }) => {
      await page.setViewportSize({ width, height: 800 });
      await open(page, target);
      const wide = await page.evaluate(() =>
        [...document.querySelectorAll('header *, main *')]
          .filter((element) => !element.closest('.overflow-x-auto, .sr-only'))
          .filter((element) => element.getBoundingClientRect().right > window.innerWidth + 1)
          .map((element) => element.outerHTML.slice(0, 120)),
      );
      expect(wide).toEqual([]);
    });
  }
}

test('rights are changed with the keyboard, and focus returns', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await open(page, pages['data sources']);
  const change = page.getByRole('button', { name: 'Change recorded rights: Demo NAV source' });
  await change.press('Enter');
  await expect(
    page.getByRole('dialog', { name: 'Recorded rights: Demo NAV source' }),
  ).toBeVisible();
  await expectNoViolations(page);
  await page.getByRole('checkbox', { name: /I have read/ }).press('Space');
  await expect(page.getByRole('button', { name: 'Save rights' })).toBeEnabled();
  await page.keyboard.press('Escape');
  await expect(change).toBeFocused();
});
