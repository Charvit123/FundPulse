import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { demoBody, fundRisk } from '../src/test/fixtures';

// Invented funds and figures in the shape of the real endpoints. No backend is needed for these tests.
test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/**', (route) =>
    route.fulfill({ json: demoBody(route.request().url()) }),
  );
});

const phone = { width: 360, height: 740 };
const desktop = { width: 1440, height: 900 };
const pages = {
  sectors: ['/sectors?schemes=DEMO-1,DEMO-2,DEMO-3,DEMO-4,DEMO-5', 'Sector by sector'],
  risk: ['/risk', 'How these figures are worked out'],
  'sectors of a fund': ['/funds/DEMO-101/sectors', 'Estimated contribution by sector'],
  'risk of a fund': ['/funds/DEMO-101/risk', 'Fall from the previous peak'],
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

test('the chart of falls is read with the keyboard and as a table', async ({ page }) => {
  await page.setViewportSize(desktop);
  await open(page, pages['risk of a fund']);
  const chart = page.getByRole('slider', { name: /Fall from the previous peak/ });
  await chart.press('Home');
  await expect(chart).toHaveAttribute('aria-valuetext', /22 Dec 2023, .*%/);
  await page.getByRole('button', { name: 'View as table' }).press('Enter');
  await expect(
    page.getByRole('table', { name: 'Fall from the previous peak by day' }),
  ).toBeVisible();
});

test('the period and the fund stay in the address', async ({ page }) => {
  await page.setViewportSize(desktop);
  await open(page, pages.risk);
  await page.getByRole('button', { name: '1 year' }).press('Enter');
  await expect(page).toHaveURL(/period=1Y/);
  await page.getByRole('link', { name: 'Demo Alpha Large Cap Fund' }).first().press('Enter');
  await expect(page).toHaveURL(/\/funds\/DEMO-101\/risk$/);
});

test('seven metrics fit on a phone', async ({ page }) => {
  await page.route('**/risk-metrics', (route) => route.fulfill({ json: fundRisk(true) }));
  await page.setViewportSize(phone);
  await open(page, pages['risk of a fund']);
  await expect(page.getByRole('list', { name: 'Risk figures' }).getByRole('listitem')).toHaveCount(
    7,
  );
});
