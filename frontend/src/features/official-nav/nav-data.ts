/** Types and checks for the official NAV endpoints in docs/API_DOCUMENTATION.md. */
import {
  list,
  object,
  optionalText,
  parseOrigin,
  parseTotal,
  text,
  type DataOrigin,
} from '@/lib/parse';

export const HISTORY_SIZES = [25, 50, 100] as const;

/** Has its own shape, so that an estimate cannot be passed where an official NAV is expected. */
export interface OfficialNav {
  /** Rupees per unit, exactly as published. Never turned into a number. */
  value: string;
  /** The day the NAV applies to, such as "2026-12-24". */
  navDate: string;
  /** Whether the source changed the value after first publishing it. */
  corrected: boolean;
  receivedAt: Date;
}

export interface LatestNav extends DataOrigin {
  /** Null when none is available. */
  nav: OfficialNav | null;
  /** The latest trading day whose NAV should have arrived. */
  expectedNavDate: string | null;
  late: boolean;
}

export interface NavHistory extends DataOrigin {
  /** Newest first. Days without a published NAV are missing. */
  navs: readonly OfficialNav[];
  total: number;
}

export function parseLatestNav(body: unknown): LatestNav {
  const { data, meta } = object(body);
  const { officialNav, expectedNavDate, late, currency } = object(data);
  if (currency !== 'INR') throw new Error('Expected a value in INR');
  return {
    nav: officialNav === null ? null : parseNav(officialNav),
    expectedNavDate: optionalText(expectedNavDate),
    late: late === true,
    ...parseOrigin(meta),
  };
}

export function parseNavHistory(body: unknown): NavHistory {
  const { data, page, meta } = object(body);
  return { navs: list(data).map(parseNav), total: parseTotal(page), ...parseOrigin(meta) };
}

function parseNav(item: unknown): OfficialNav {
  const { value, navDate, corrected, receivedAt } = object(item);
  if (!/^\d+(\.\d+)?$/.test(text(value))) throw new Error('Expected a decimal number');
  if (!/^\d{4}-\d{2}-\d{2}$/.test(text(navDate))) throw new Error('Expected a day');
  const received = new Date(text(receivedAt));
  if (Number.isNaN(received.getTime())) throw new Error('Expected a time');
  return {
    value: text(value),
    navDate: text(navDate),
    corrected: corrected === true,
    receivedAt: received,
  };
}
