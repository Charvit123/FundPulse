import type { SharedWeight } from './overlap-data';

export interface Band {
  key: string;
  name: string;
  firstPercent: string;
  secondPercent: string;
  /** Any CSS colour. */
  color: string;
  /** Thickness on each side, in pixels. */
  left: number;
  right: number;
}

const COLORS = 5;
const SHOWN = 12;
const THICKEST = 56;
const TOTAL = 420;
const THINNEST = 2;

/** All bands share one scale. Beyond twelve stocks, the smallest are one grey band. */
export function bandsOf(stocks: readonly SharedWeight[]): Band[] {
  const alone = stocks.length > SHOWN ? stocks.slice(0, SHOWN - 1) : stocks;
  const others = stocks.slice(alone.length);
  const rows = [
    ...alone.map((stock, index) => ({
      ...stock,
      color: `var(--fp-band-${(index % COLORS) + 1})`,
    })),
    ...(others.length > 0
      ? [
          {
            key: 'others',
            name: `${others.length} more shared stocks`,
            firstPercent: total(others.map(({ firstPercent }) => firstPercent)),
            secondPercent: total(others.map(({ secondPercent }) => secondPercent)),
            color: 'var(--fp-muted)',
          },
        ]
      : []),
  ];
  const thickness = rows.map((row) =>
    Math.max(Number(row.firstPercent), Number(row.secondPercent)),
  );
  const scale = Math.min(
    THICKEST / Math.max(...thickness),
    TOTAL / thickness.reduce((sum, value) => sum + value, 0),
  );
  const pixels = (percent: string) => Math.max(THINNEST, Number(percent) * scale);
  return rows.map(({ key, name, color, firstPercent, secondPercent }) => ({
    key,
    name,
    color,
    firstPercent,
    secondPercent,
    left: pixels(firstPercent),
    right: pixels(secondPercent),
  }));
}

/** Adds texts with four decimals as whole numbers, so that no binary fraction gets in. */
export function total(percents: readonly string[]): string {
  const units = percents.reduce((sum, percent) => sum + Math.round(Number(percent) * 10_000), 0);
  return (units / 10_000).toFixed(4);
}
