import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import {
  alphaEstimate,
  contributions,
  demoBody,
  estimateBasis,
  estimateDetail,
  noContributions,
  noEstimate,
} from '../src/test/fixtures';

// Invented funds, prices and estimates in the shape of the real endpoints. No backend is needed for these tests.
test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/**', (route) =>
    route.fulfill({ json: demoBody(route.request().url()) }),
  );
});

const phone = { width: 360, height: 740 };
const desktop = { width: 1440, height: 900 };
const paths = ['/inav', '/funds/DEMO-101/estimate', '/funds/DEMO-101'];

async function open(page: Page, path: string) {
  await page.goto(path);
  await expect(page.getByText(/^Indicative NAV is an estimate, not/).first()).toBeVisible();
  await expect(page.getByRole('table').first()).toBeVisible();
  if (path.endsWith('/estimate')) {
    await expect(page.locator('main canvas')).not.toHaveCount(0);
    await expect(page.getByRole('table', { name: 'Shares without a usable price' })).toBeVisible();
  }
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
  test(`estimates do not scroll sideways at ${width} px`, async ({ page }) => {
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

const states: [string, object][] = [
  ['delayed', { status: 'COMPLETE' }],
  ['stale', { basis: { ...estimateBasis, freshness: 'STALE' } }],
  ['withheld', noEstimate('WITHHELD', 'LOW_COVERAGE', 'DEMO-101')],
];
for (const colorScheme of ['light', 'dark'] as const) {
  for (const [state, change] of states) {
    test(`a ${state} estimate has no accessibility violations, ${colorScheme}`, async ({
      page,
    }) => {
      await page.route('**/funds/DEMO-101/indicative-nav', (route) =>
        route.fulfill({ json: estimateDetail({ ...alphaEstimate, ...change }) }),
      );
      const estimate = { ...alphaEstimate, ...change };
      await page.route('**/indicative-nav/contributions', (route) =>
        route.fulfill({
          json:
            state === 'withheld'
              ? noContributions('ESTIMATE_WITHHELD', estimate)
              : contributions({ estimate }),
        }),
      );
      await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
      await open(page, '/funds/DEMO-101/estimate');
      await expect(page.getByText('Estimated contribution by share')).toBeVisible();
      await page.getByRole('button', { name: 'View as table' }).click();
      const { violations } = await new AxeBuilder({ page })
        .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'])
        .analyze();
      expect(violations).toEqual([]);
    });
  }
}

test('a fund in the tracker opens its estimate, and switching the plan stays there', async ({
  page,
}) => {
  await open(page, '/inav');
  await page.getByRole('link', { name: 'Demo Alpha Large Cap Fund' }).first().click();
  await expect(page).toHaveURL(/\/funds\/DEMO-101\/estimate$/);
  await page.getByRole('link', { name: /Regular, Monthly IDCW/ }).click();
  await expect(page).toHaveURL(/\/funds\/DEMO-102\/estimate$/);
});
