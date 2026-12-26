import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import {
  demoBody,
  emptyMarketOverview,
  marketEstimates,
  marketOverview,
} from '../src/test/fixtures';

// Invented funds and figures in the shape of the real endpoints. No backend is needed for these tests.
test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/**', (route) =>
    route.fulfill({ json: demoBody(route.request().url()) }),
  );
});

const phone = { width: 360, height: 740 };
const desktop = { width: 1440, height: 900 };
const paths = ['/', '/market'];

const overviewIs = (page: Page, body: object) =>
  page.route('**/market/overview', (route) => route.fulfill({ json: body }));

async function open(page: Page, path: string) {
  await page.goto(path);
  await expect(page.getByText(/^Indicative NAV is an estimate, not/)).toBeVisible();
  await expect(page.locator('main canvas')).not.toHaveCount(0);
}

const check = async (page: Page) => {
  const { violations } = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'])
    .analyze();
  expect(violations).toEqual([]);
};

for (const colorScheme of ['light', 'dark'] as const) {
  for (const [name, viewport] of Object.entries({ phone, desktop })) {
    for (const path of paths) {
      test(`${path} has no accessibility violations, ${colorScheme}, ${name}`, async ({ page }) => {
        await page.setViewportSize(viewport);
        await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
        await open(page, path);
        await check(page);
      });
    }
  }

  for (const path of paths) {
    test(`${path} with old prices has no violations, ${colorScheme}`, async ({ page }) => {
      const basis = { ...marketEstimates.basis, freshness: 'STALE' };
      await overviewIs(
        page,
        marketOverview({
          estimates: { ...marketEstimates, basis },
          notices: [{ kind: 'ESTIMATES_STALE', funds: null }],
        }),
      );
      await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
      await open(page, path);
      await check(page);
    });

    test(`${path} without data has no violations, ${colorScheme}`, async ({ page }) => {
      await overviewIs(page, emptyMarketOverview());
      await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
      await page.goto(path);
      await expect(page.getByText(/^Index levels such as those of Nifty/)).toBeVisible();
      await check(page);
    });
  }
}

for (const width of [320, 761, 1081, 1440]) {
  test(`the overview does not scroll sideways at ${width} px`, async ({ page }) => {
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

test('the dashboard and the overview share one request', async ({ page }) => {
  const requests: string[] = [];
  page.on('request', (request) => {
    const { pathname } = new URL(request.url());
    if (pathname.includes('/api/')) requests.push(pathname);
  });
  await open(page, '/');
  // The header has its own, on every page.
  expect([...requests].sort()).toEqual(['/api/v1/market-data/status', '/api/v1/market/overview']);
  await page.getByRole('link', { name: 'See every sector' }).click();
  await expect(page).toHaveURL('/market#sectors');
  await expect(
    page.getByRole('heading', { name: 'Estimated movement by sector' }),
  ).toBeInViewport();
  expect(requests).toHaveLength(2);
});

test('a mover leads to its estimate, and a category stays in the address', async ({ page }) => {
  await open(page, '/market');
  await page.getByRole('combobox', { name: 'Category' }).selectOption('flexi-cap');
  await expect(page.getByText('No fund is estimated to be down.')).toBeVisible();
  await page.reload();
  await expect(page.getByRole('combobox', { name: 'Category' })).toHaveValue('flexi-cap');
  await page.getByRole('link', { name: 'Demo North Flexi Cap Fund' }).click();
  await expect(page).toHaveURL('/funds/DEMO-111/estimate');
});
