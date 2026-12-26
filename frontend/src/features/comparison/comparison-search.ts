export const MAX_FUNDS = 5;
export const MIN_FUNDS = 2;

export const growthPeriods = [
  { value: '1Y', label: '1Y' },
  { value: '3Y', label: '3Y' },
  { value: '5Y', label: '5Y' },
  { value: 'MAX', label: 'Longest shared' },
] as const;
export type GrowthPeriod = (typeof growthPeriods)[number]['value'];

/** The chosen scheme codes by position. A null is the empty place of a removed fund, so that others keep theirs. */
export type Slots = readonly (string | null)[];

export interface ComparisonSearch {
  slots: Slots;
  /** Codes in the address after the fifth. */
  tooMany: number;
  period: GrowthPeriod;
}

/** Reads the address. Repeated and invalid codes are ignored, so an edited link still opens. */
export function readComparison(params: URLSearchParams): ComparisonSearch {
  const slots: (string | null)[] = [];
  let tooMany = 0;
  for (const entry of (params.get('schemes') ?? '').split(',')) {
    const code = entry.trim().toUpperCase();
    if (code !== '' && (!/^[A-Z0-9-]{1,20}$/.test(code) || slots.includes(code))) continue;
    if (slots.length < MAX_FUNDS) slots.push(code || null);
    else if (code) tooMany++;
  }
  return {
    slots: withoutEmptyEnd(slots),
    tooMany,
    period: growthPeriods.find(({ value }) => value === params.get('period'))?.value ?? 'MAX',
  };
}

export const codesOf = (slots: Slots): string[] => slots.filter((code) => code !== null);

/** Takes the first empty place. A full list or a fund that is already there changes nothing. */
export function addFund(slots: Slots, code: string): Slots {
  if (slots.includes(code)) return slots;
  const empty = slots.indexOf(null);
  if (empty >= 0) return slots.with(empty, code);
  return slots.length < MAX_FUNDS ? [...slots, code] : slots;
}

export const removeFund = (slots: Slots, code: string): Slots =>
  withoutEmptyEnd(slots.map((item) => (item === code ? null : item)));

/** Commas stay readable in the address. */
export function fundSetPath(
  page: string,
  slots: Slots,
  ...more: readonly (string | false)[]
): string {
  const params = [
    slots.length > 0 && `schemes=${slots.map((code) => code ?? '').join()}`,
    ...more,
  ].filter(Boolean);
  return params.length > 0 ? `${page}?${params.join('&')}` : page;
}

export const comparePath = (slots: Slots, period: GrowthPeriod = 'MAX'): string =>
  fundSetPath('/compare', slots, period !== 'MAX' && `period=${period}`);

/** @param pair the two codes of the chosen pair, or undefined for the one with the largest overlap */
export const overlapPath = (slots: Slots, pair?: string): string =>
  fundSetPath('/overlap', slots, pair !== undefined && `pair=${pair}`);

export const sectorsOfPath = (slots: Slots): string => fundSetPath('/sectors', slots);

function withoutEmptyEnd(slots: Slots): Slots {
  return slots.slice(0, slots.findLastIndex((code) => code !== null) + 1);
}
