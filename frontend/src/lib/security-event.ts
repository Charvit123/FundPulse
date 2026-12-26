import { formatDay } from './format';
import { day, list, object, oneOf, optionalText, text } from './parse';

const KINDS = ['ISIN_CHANGED', 'MERGED', 'DELISTED'] as const;

/** Something that a permitted source says about a security, such as a new ISIN after a split. */
export interface SecurityEvent {
  isin: string;
  kind: (typeof KINDS)[number];
  effectiveOn: string;
  /** Null for a delisting. */
  successorIsin: string | null;
}

export const parseEvents = (value: unknown): SecurityEvent[] =>
  list(value).map((item) => {
    const { isin, kind, effectiveOn, successorIsin } = object(item);
    const known = oneOf(KINDS, kind);
    if (!known) throw new Error('kind is missing');
    return {
      isin: text(isin),
      kind: known,
      effectiveOn: day(effectiveOn),
      successorIsin: optionalText(successorIsin),
    };
  });

export function describeEvent({ isin, kind, effectiveOn, successorIsin }: SecurityEvent): string {
  const date = formatDay(effectiveOn);
  switch (kind) {
    case 'ISIN_CHANGED':
      return `ISIN changed from ${isin} on ${date}`;
    case 'MERGED':
      return `${isin} was merged into ${successorIsin} on ${date}`;
    case 'DELISTED':
      return `Delisted on ${date}`;
  }
}
