import { useSyncExternalStore } from 'react';

export type Theme = 'light' | 'dark';

// Keep the key and values in step with public/theme-init.js.
const STORAGE_KEY = 'fundpulse-theme';
const CHANGE_EVENT = 'fundpulse:theme';
const DARK_QUERY = '(prefers-color-scheme: dark)';

const isTheme = (value: unknown): value is Theme => value === 'light' || value === 'dark';

function storedTheme(): Theme | null {
  try {
    const value = localStorage.getItem(STORAGE_KEY);
    return isTheme(value) ? value : null;
  } catch {
    return null;
  }
}

function deviceTheme(): Theme {
  return matchMedia(DARK_QUERY).matches ? 'dark' : 'light';
}

function currentTheme(): Theme {
  const value = document.documentElement.dataset.theme;
  return isTheme(value) ? value : 'light';
}

function applyTheme(theme: Theme): void {
  document.documentElement.dataset.theme = theme;
  window.dispatchEvent(new Event(CHANGE_EVENT));
}

export function chooseTheme(theme: Theme): void {
  try {
    localStorage.setItem(STORAGE_KEY, theme);
  } catch {
    // Storage can be blocked. The choice then lasts until the page is closed.
  }
  applyTheme(theme);
}

/** Follows the device setting until the reader chooses, and follows a choice made in another tab. */
export function startThemeSync(): () => void {
  const sync = () => applyTheme(storedTheme() ?? deviceTheme());
  const onDeviceChange = () => {
    if (!storedTheme()) sync();
  };
  const onStorage = (event: StorageEvent) => {
    if (event.key === STORAGE_KEY || event.key === null) sync();
  };
  const media = matchMedia(DARK_QUERY);
  sync();
  media.addEventListener('change', onDeviceChange);
  window.addEventListener('storage', onStorage);
  return () => {
    media.removeEventListener('change', onDeviceChange);
    window.removeEventListener('storage', onStorage);
  };
}

function subscribe(listener: () => void): () => void {
  window.addEventListener(CHANGE_EVENT, listener);
  return () => window.removeEventListener(CHANGE_EVENT, listener);
}

export function useTheme(): Theme {
  return useSyncExternalStore(subscribe, currentTheme);
}
