import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Page } from '@playwright/test';
import { demoBody } from '../src/test/fixtures';

// Invented funds, NAVs and returns in the shape of the real endpoints. No backend is needed for these tests.
test.beforeEach(async ({ page }) => {
  await page.route('**/api/v1/**', (route) =>
    route.fulfill({ json: demoBody(route.request().url()) }),
  );
});

const phone = { width: 360, height: 740 };
const desktop = { width: 1440, height: 900 };
const paths = ['/performance', '/funds/DEMO-101/performance'];

async function open(page: Page, path: string) {
  await page.goto(path);
  await expect(page.getByRole('table').first()).toBeVisible();
  if (path.startsWith('/funds')) await expect(page.locator('main canvas')).not.toHaveCount(0);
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
  test(`performance pages do not scroll sideways at ${width} px`, async ({ page }) => {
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

test('the chart follows the pointer and the arrow keys', async ({ page }) => {
  await page.setViewportSize(desktop);
  await open(page, '/funds/DEMO-101/performance?period=max');
  const chart = page.getByRole('slider', { name: /Official NAV over time/ });
  await expect(chart).toHaveAttribute('aria-valuetext', '24 Dec 2026, ₹24.0000');
  await chart.scrollIntoViewIfNeeded();
  const box = (await chart.boundingBox())!;
  await page.mouse.move(box.x + 3, box.y + box.height / 2);
  await expect(chart).toHaveAttribute('aria-valuetext', '2 Jun 2025, ₹21.10');
  await page.mouse.move(0, 0);
  await expect(chart).toHaveAttribute('aria-valuetext', '24 Dec 2026, ₹24.0000');
  await chart.focus();
  await page.keyboard.press('ArrowLeft');
  await expect(chart).toHaveAttribute('aria-valuetext', '22 Dec 2026, ₹23.88');
});

test('the chart is drawn again in the colours of a new theme', async ({ page }) => {
  /** Whether any chart has a pixel in the line colour of the active theme. */
  const hasLineColour = () =>
    page.evaluate(() => {
      const hex = getComputedStyle(document.documentElement)
        .getPropertyValue('--fp-series-1')
        .trim();
      const [red, green, blue] = [1, 3, 5].map((at) => parseInt(hex.slice(at, at + 2), 16));
      return [...document.querySelectorAll<HTMLCanvasElement>('main canvas')].some((canvas) => {
        if (canvas.width === 0 || canvas.height === 0) return false;
        const { data } = canvas.getContext('2d')!.getImageData(0, 0, canvas.width, canvas.height);
        for (let at = 0; at < data.length; at += 4) {
          if (data[at] === red && data[at + 1] === green && data[at + 2] === blue) return true;
        }
        return false;
      });
    });
  await page.emulateMedia({ colorScheme: 'light', reducedMotion: 'reduce' });
  await open(page, '/funds/DEMO-101/performance');
  await expect.poll(hasLineColour).toBe(true);
  await page.getByRole('button', { name: 'Switch to the dark theme' }).click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  await expect.poll(hasLineColour).toBe(true);
});
