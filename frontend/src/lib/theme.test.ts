import { afterEach, describe, expect, it } from 'vitest';
import { stubDeviceTheme } from '@/test/device-theme';
import { chooseTheme, startThemeSync } from './theme';

const shown = () => document.documentElement.dataset.theme;
let stop = () => {};

afterEach(() => stop());

describe('theme', () => {
  it('follows the device until the reader chooses', () => {
    const changeDevice = stubDeviceTheme('dark');
    stop = startThemeSync();
    expect(shown()).toBe('dark');
    changeDevice('light');
    expect(shown()).toBe('light');

    chooseTheme('light');
    changeDevice('dark');
    expect(shown()).toBe('light');
  });

  it('uses the remembered choice, and ignores an unknown stored value', () => {
    localStorage.setItem('fundpulse-theme', 'dark');
    stop = startThemeSync();
    expect(shown()).toBe('dark');
    stop();

    localStorage.setItem('fundpulse-theme', 'purple');
    stop = startThemeSync();
    expect(shown()).toBe('light');
  });

  it('follows a choice made in another tab', () => {
    stop = startThemeSync();
    localStorage.setItem('fundpulse-theme', 'dark');
    window.dispatchEvent(new StorageEvent('storage', { key: 'fundpulse-theme' }));
    expect(shown()).toBe('dark');
  });
});
