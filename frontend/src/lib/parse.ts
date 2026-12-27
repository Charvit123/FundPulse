/** Checks for response bodies. Each one throws when the value is not what the API promises. */

/** Where the data comes from. `demo` is true when any of it is invented. */
export interface DataOrigin {
  demo: boolean;
  /** Real estimates that nobody has compared with official NAVs yet. Only on one’s own computer. */
  unverified: boolean;
  /** Credits to display. */
  sources: readonly string[];
}

export function parseOrigin(meta: unknown): DataOrigin {
  const { demo, sources, disclaimerCode } = object(meta);
  if (typeof demo !== 'boolean') throw new Error('demo is missing');
  return {
    demo,
    unverified: disclaimerCode === 'INAV_UNVERIFIED',
    sources: list(sources).map((source) => {
      const { name, attribution } = object(source);
      return optionalText(attribution) ?? `Source: ${text(name)}`;
    }),
  };
}

export function parseTotal(page: unknown): number {
  const total = object(page).totalElements;
  if (typeof total !== 'number') throw new Error('totalElements is missing');
  return total;
}

export function object(value: unknown): Record<string, unknown> {
  if (typeof value !== 'object' || value === null) throw new Error('Expected an object');
  return value as Record<string, unknown>;
}

export function list(value: unknown): unknown[] {
  if (!Array.isArray(value)) throw new Error('Expected a list');
  return value as unknown[];
}

export function text(value: unknown): string {
  if (typeof value !== 'string') throw new Error('Expected text');
  return value;
}

export function optionalText(value: unknown): string | null {
  return value === null || value === undefined ? null : text(value);
}

export function oneOf<T extends string>(allowed: readonly T[], value: unknown): T | null {
  if (value === null) return null;
  const known = allowed.find((item) => item === value);
  if (!known) throw new Error(`Expected one of ${allowed.join()}`);
  return known;
}

/** A percentage as decimal text, exactly as sent. */
export function percent(value: unknown): string {
  if (!/^-?\d+\.\d+$/.test(text(value))) throw new Error('Expected a percentage');
  return text(value);
}

export const optionalPercent = (value: unknown): string | null =>
  optionalText(value) === null ? null : percent(value);

/** A day such as "2026-12-24". */
export function day(value: unknown): string {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(text(value))) throw new Error('Expected a day');
  return text(value);
}

export const optionalDay = (value: unknown): string | null =>
  optionalText(value) === null ? null : day(value);

export function count(value: unknown): number {
  if (typeof value !== 'number' || !Number.isInteger(value)) throw new Error('Expected a count');
  return value;
}
