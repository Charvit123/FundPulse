import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { demoBody } from '../src/test/fixtures';

// Invented funds and portfolios in the shape of the real endpoints. No backend is needed for these tests.
test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/**', (route) =>
    route.fulfill({ json: demoBody(route.request().url()) }),
  );
});

const phone = { width: 360, height: 740 };
const desktop = { width: 1440, height: 900 };
const pages = {
  overlap: [
    '/overlap?schemes=DEMO-1,DEMO-2,DEMO-3,DEMO-4,DEMO-5',
    'Weight of each shared stock by fund',
  ],
  changes: ['/funds/DEMO-101/holdings?view=changes', 'Changes by security'],
} as const;

async function open(page: Page, [path, table]: readonly [string, string]) {
  await page.goto(path);
  await expect(page.getByRole('table', { name: table })).toBeVisible();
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
        const { violations } = await new AxeBuilder({ page })
          .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'])
          .analyze();
        expect(violations).toEqual([]);
      });
    }
  }

  for (const width of [320, 761, 1081]) {
    test(`${title} does not scroll sideways at ${width} px`, async ({ page }) => {
      await page.setViewportSize({ width, height: 800 });
      await open(page, target);
      const wide = await page.evaluate(() =>
        [...document.querySelectorAll('main *')]
          .filter((element) => !element.closest('.overflow-x-auto, .sr-only'))
          .filter((element) => element.getBoundingClientRect().right > window.innerWidth + 1)
          .map((element) => element.outerHTML.slice(0, 120)),
      );
      expect(wide).toEqual([]);
    });
  }
}

test('a pair is chosen with the keyboard and kept in the address', async ({ page }) => {
  await page.setViewportSize(desktop);
  await open(page, pages.overlap);
  const pair = page.getByRole('list', { name: 'Pairs of funds' }).getByRole('button').nth(1);
  await pair.press('Enter');
  await expect(pair).toHaveAttribute('aria-pressed', 'true');
  await expect(page).toHaveURL(/&pair=/);
});

test('the changes are opened, filtered and given other days', async ({ page }) => {
  await page.setViewportSize(desktop);
  await page.goto('/funds/DEMO-101/holdings');
  await page.getByRole('button', { name: 'Changes between dates' }).press('Enter');
  await page.getByRole('button', { name: /No longer listed/ }).press('Enter');
  const table = page.getByRole('table', { name: 'Changes by security' });
  await expect(table.getByRole('rowheader')).toHaveCount(1);
  await expect(page.getByLabel('Earlier portfolio')).toHaveValue('2026-10-31');
});
