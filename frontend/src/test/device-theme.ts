import { vi } from 'vitest';
import type { Theme } from '@/lib/theme';

/** Pretends the device uses a theme. The returned function changes it, as a reader would. */
export function stubDeviceTheme(initial: Theme): (theme: Theme) => void {
  const media = Object.assign(new EventTarget(), { matches: initial === 'dark' });
  vi.stubGlobal(
    'matchMedia',
    vi.fn(() => media),
  );
  return (theme) => {
    media.matches = theme === 'dark';
    media.dispatchEvent(new Event('change'));
  };
}
