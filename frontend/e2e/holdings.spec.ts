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
const latest = '/funds/DEMO-101/holdings';
const paths = [latest, `${latest}?asOf=2026-10-31`];

async function open(page: Page, path: string) {
  await page.goto(path);
  await expect(page.getByRole('table').first()).toBeVisible();
}

for (const colorScheme of ['light', 'dark'] as const) {
  for (const [name, viewport] of Object.entries({ phone, desktop })) {
    for (const path of paths) {
      test(`${path} has no accessibility violations, ${colorScheme}, ${name}`, async ({ page }) => {
        await page.setViewportSize(viewport);
        await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
        await open(page, path);
        const { violations } = await new AxeBuilder({ page })
          .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'])
          .analyze();
        expect(violations).toEqual([]);
      });
    }
  }
}

for (const width of [320, 761, 1081]) {
  test(`holdings do not scroll sideways at ${width} px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 });
    for (const path of paths) {
      await open(page, path);
      const wide = await page.evaluate(() =>
        [...document.querySelectorAll('main *')]
          .filter((element) => !element.closest('.overflow-x-auto, .sr-only'))
          .filter((element) => element.getBoundingClientRect().right > window.innerWidth + 1)
          .map((element) => element.outerHTML.slice(0, 120)),
      );
      expect(wide, path).toEqual([]);
    }
  });
}

test('another portfolio date is in the address and has a notice', async ({ page }) => {
  await open(page, latest);
  await page.getByLabel('Portfolio date').selectOption('2026-10-31');
  await expect(page).toHaveURL(/asOf=2026-10-31$/);
  await expect(page.getByText('You are viewing the portfolio of 31 Oct 2026.')).toBeVisible();
});
