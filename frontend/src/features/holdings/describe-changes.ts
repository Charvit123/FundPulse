import type { Change, QuantityChange } from './changes-data';

/** The two compared days, as shown to people. */
export interface Days {
  earlier: string;
  later: string;
}

export const changeNames: Record<Change, string> = {
  NEW: 'New',
  REMOVED: 'No longer listed',
  INCREASED: 'Higher weight',
  DECREASED: 'Lower weight',
  UNCHANGED: 'Same weight',
  UNKNOWN: 'Weight not given',
};

export const quantityNames: Record<QuantityChange, string> = {
  MORE: 'More',
  FEWER: 'Fewer',
  SAME: 'Same',
};

/** The largest difference, up or down. */
export const longestChange = (rows: readonly { points: string | null }[]): number =>
  Math.max(0, ...rows.map(({ points }) => Math.abs(Number(points ?? 0))));
