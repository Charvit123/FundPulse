import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';
import { demoBody } from '../src/test/fixtures';

// Invented funds in the shape of the real endpoints. No backend is needed for these tests.
test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/**', (route) =>
    route.fulfill({ json: demoBody(route.request().url()) }),
  );
});

const phone = { width: 360, height: 740 };
const desktop = { width: 1440, height: 900 };

for (const colorScheme of ['light', 'dark'] as const) {
  for (const [name, viewport] of Object.entries({ phone, desktop })) {
    test(`explorer has no accessibility violations, ${colorScheme}, ${name}`, async ({ page }) => {
      await page.setViewportSize(viewport);
      await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
      await page.goto('/funds?plan=direct');
      await expect(page.getByText('60 funds')).toBeVisible();
      const { violations } = await new AxeBuilder({ page })
        .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'])
        .analyze();
      expect(violations).toEqual([]);
    });
  }
}

for (const width of [320, 761, 1081]) {
  test(`explorer does not scroll sideways at ${width} px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 });
    await page.goto('/funds');
    await expect(page.getByText('60 funds')).toBeVisible();
    const wide = await page.evaluate(() =>
      [...document.querySelectorAll('main *')]
        .filter((element) => !element.closest('.overflow-x-auto, .sr-only'))
        .filter((element) => element.getBoundingClientRect().right > window.innerWidth + 1)
        .map((element) => element.outerHTML.slice(0, 120)),
    );
    expect(wide).toEqual([]);
  });
}

test('filters and pages are in the address, and Back restores them', async ({ page }) => {
  await page.goto('/funds');
  await page.getByLabel('Category').selectOption({ label: 'Equity Scheme: Large Cap Fund' });
  await expect(page).toHaveURL('/funds?category=large-cap');
  await page.getByRole('button', { name: 'Next' }).click();
  await expect(page).toHaveURL('/funds?category=large-cap&page=2');
  await page.getByLabel('Plan', { exact: true }).selectOption('Direct');
  await expect(page).toHaveURL('/funds?category=large-cap&plan=direct');
  await page.goBack();
  await expect(page.getByText('Page 2 of 3')).toBeVisible();
  await expect(page.getByLabel('Plan', { exact: true })).toHaveValue('');
});
