import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { demoBody } from '../src/test/fixtures';

// Invented funds and figures in the shape of the real endpoints. No backend is needed for these tests.
test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/**', (route) =>
    route.fulfill({ json: demoBody(route.request().url()) }),
  );
});

const phone = { width: 360, height: 740 };
const desktop = { width: 1440, height: 900 };
const pages = {
  'accuracy of all funds': ['/accuracy', 'Error on each day'],
  'accuracy of a fund': ['/accuracy?scheme=DEMO-101', 'Estimate and official change'],
} as const;

async function open(page: Page, [path, heading]: readonly [string, string]) {
  await page.goto(path);
  await expect(page.getByRole('heading', { name: heading })).toBeVisible();
  await expect(page.getByText(/^Loading/)).toHaveCount(0);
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

test('the days are read with the keyboard and as a table', async ({ page }) => {
  await page.setViewportSize(desktop);
  await open(page, pages['accuracy of a fund']);
  const chart = page.getByRole('slider', { name: /Error on each day/ });
  await chart.press('End');
  await expect(chart).toHaveAttribute('aria-valuetext', /24 Dec 2026.*Error of the estimate: .*%/);
  await page.getByRole('button', { name: 'View as table' }).press('Enter');
  await expect(page.getByRole('table', { name: 'Error on each day' })).toBeVisible();
});

test('a fund and the period stay in the address', async ({ page }) => {
  await page.setViewportSize(desktop);
  await open(page, pages['accuracy of all funds']);
  await page.getByRole('button', { name: '6 months' }).press('Enter');
  // The address changes first, and the link when the page is drawn again some milliseconds later.
  const fund = page.getByRole('link', { name: 'Demo Alpha Large Cap Fund' });
  await expect(fund).toHaveAttribute('href', /period=6M/);
  await fund.press('Enter');
  await expect(page).toHaveURL(/period=6M&scheme=DEMO-101$/);
  await page.getByRole('link', { name: 'All funds' }).press('Enter');
  await expect(page).toHaveURL(/\/accuracy\?period=6M$/);
});
