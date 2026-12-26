import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';

// Invented values in the shape of the real endpoint. No backend is needed for these tests.
const status = {
  demo: true,
  source: 'Simulated prices',
  attribution: 'Simulated',
  delayMinutes: 15,
  status: 'DELAYED',
  unavailableReason: null,
  message: 'Simulated data, not real market prices.',
  marketOpen: true,
  pricesAsOf: '2026-12-24T08:50:00Z',
  receivedAt: '2026-12-24T09:05:00Z',
};

const themes = ['light', 'dark'] as const;
const phone = { width: 360, height: 740 };
const desktop = { width: 1440, height: 900 };

const theme = (page: Page) => page.locator('html').getAttribute('data-theme');

test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/market-data/status', (route) => route.fulfill({ json: status }));
});

for (const colorScheme of themes) {
  for (const [name, viewport] of Object.entries({ phone, desktop })) {
    for (const path of ['/', '/inav', '/design-system', '/no-such-page']) {
      test(`${path} has no accessibility violations, ${colorScheme}, ${name}`, async ({ page }) => {
        await page.setViewportSize(viewport);
        await page.emulateMedia({ colorScheme, reducedMotion: 'reduce' });
        await page.goto(path);
        await expect(page.getByText('Demo data, not real funds')).toBeVisible();
        await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
        const { violations } = await new AxeBuilder({ page })
          .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa', 'best-practice'])
          .analyze();
        expect(violations).toEqual([]);
      });
    }
  }
}

for (const width of [320, 390, 761, 1080, 1081, 1440]) {
  test(`nothing scrolls sideways at ${width} px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 });
    for (const path of ['/', '/market', '/design-system']) {
      await page.goto(path);
      await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
      // body clips overflow, so each element is measured instead of the scroll width.
      const wide = await page.evaluate(() =>
        [...document.querySelectorAll('header *, main *, footer *')]
          .filter((element) => !element.closest('.overflow-x-auto, .sr-only, table'))
          .filter((element) => element.getBoundingClientRect().right > window.innerWidth + 1)
          .map((element) => element.outerHTML.slice(0, 120)),
      );
      expect(wide, path).toEqual([]);
    }
  });
}

test('desktop menus open with the pointer and stay open after a click', async ({ page }) => {
  await page.setViewportSize(desktop);
  await page.goto('/');
  const button = page.getByRole('button', { name: 'Funds' });
  const link = page.getByRole('banner').getByRole('link', { name: /Fund Holdings/ });
  await button.hover();
  await expect(link).toBeVisible();
  await page.mouse.move(700, 700);
  await expect(link).toBeHidden();
  await button.click();
  await page.mouse.move(700, 700);
  await page.waitForTimeout(300);
  await link.click();
  await expect(page.getByRole('heading', { level: 1, name: 'Fund Holdings' })).toBeFocused();
  await expect(link).toBeHidden();
});

test('phone menu holds focus, closes with Escape and reaches every page', async ({ page }) => {
  await page.setViewportSize(phone);
  await page.goto('/');
  const menu = page.getByRole('button', { name: 'Menu' });
  await menu.click();
  const dialog = page.getByRole('dialog', { name: 'All pages' });
  await expect(dialog.getByRole('link')).toHaveCount(11);
  await page.keyboard.press('Escape');
  await expect(dialog).toBeHidden();
  await expect(menu).toBeFocused();
  await menu.click();
  await dialog.getByRole('link', { name: 'Stock Overlap' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Stock Overlap' })).toBeVisible();
  await expect(dialog).toBeHidden();
  await expect(page.getByRole('heading', { level: 1, name: 'Stock Overlap' })).toBeFocused();
});

test('phone search opens the explorer', async ({ page }) => {
  await page.setViewportSize(phone);
  await page.goto('/');
  await page.getByRole('button', { name: 'Search funds or AMCs' }).click();
  await page.getByRole('dialog').getByRole('searchbox').fill('demo');
  await page.keyboard.press('Enter');
  await expect(page).toHaveURL('/funds?q=demo');
  await expect(page.getByRole('dialog')).toBeHidden();
});

test('theme follows the device, then remembers a choice', async ({ page }) => {
  await page.emulateMedia({ colorScheme: 'dark' });
  await page.goto('/');
  expect(await theme(page)).toBe('dark');
  await page.getByRole('button', { name: 'Switch to the light theme' }).click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'light');
  // Checked before the application starts, so a flash of the wrong theme would fail.
  await page.route('**/assets/*.js', (route) => route.abort());
  await page.reload();
  expect(await theme(page)).toBe('light');
});

test('reduced motion removes every animation', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto('/design-system');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  expect(await page.evaluate(() => document.getAnimations().length)).toBe(0);
});

test('header stays in view, and the skip link leads past it', async ({ page }) => {
  await page.setViewportSize(desktop);
  await page.goto('/design-system');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await page.keyboard.press('Tab');
  await expect(page.getByRole('link', { name: 'Skip to main content' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.locator('main')).toBeFocused();
  await page.evaluate(() => window.scrollTo(0, 900));
  await expect(page.getByText(/^Market open/)).toBeInViewport();
});

test('a faulty panel does not blank the page', async ({ page }) => {
  await page.goto('/design-system');
  await page.getByRole('button', { name: 'Break this panel' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Design system' })).toBeVisible();
  await expect(page.getByRole('alert')).toHaveCount(2);
});

test('fonts come from this site only', async ({ page, baseURL }) => {
  const foreign: string[] = [];
  page.on('request', (request) => {
    if (!request.url().startsWith(baseURL!) && !request.url().startsWith('data:')) {
      foreign.push(request.url());
    }
  });
  await page.goto('/design-system', { waitUntil: 'networkidle' });
  expect(await page.evaluate(() => document.fonts.check('16px "Figtree Variable"'))).toBe(true);
  expect(foreign).toEqual([]);
});
