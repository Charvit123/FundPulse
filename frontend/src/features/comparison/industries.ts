import type { Weight } from './comparison-data';

export interface IndustryRow {
  key: string;
  name: string | null;
  /** One for each fund, in their order. Null when the fund's file does not have this name. */
  weights: readonly (string | null)[];
}

/** Joins equal names, apart from letter case and spaces. The largest weight in any fund comes first. */
export function alignIndustries(funds: readonly (readonly Weight[])[]): IndustryRow[] {
  const rows = new Map<string, { name: string | null; weights: (string | null)[] }>();
  funds.forEach((industries, fund) => {
    for (const { name, weightPercent } of industries) {
      const key = (name ?? '').toLowerCase().replace(/\s+/g, ' ').trim();
      const row = rows.get(key) ?? { name, weights: funds.map(() => null) };
      row.weights[fund] = weightPercent;
      rows.set(key, row);
    }
  });
  const largest = ({ weights }: Pick<IndustryRow, 'weights'>) =>
    Math.max(...weights.map((weight) => (weight === null ? -Infinity : Number(weight))));
  return [...rows]
    .map(([key, row]) => ({ key, ...row }))
    .sort((a, b) => largest(b) - largest(a) || a.key.localeCompare(b.key));
}
