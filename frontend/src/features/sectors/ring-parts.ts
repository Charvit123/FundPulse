import { addPercents } from '@/lib/add-percents';
import type { FundSector } from './sector-data';

export interface RingPart {
  label: string;
  weightPercent: string;
  /** Any CSS colour. */
  color: string;
}

/** With "others", six parts at most. More could not be told apart. */
const LARGEST = 5;

/** The largest sectors, and everything else as one last part. Shares without a sector are never a sector of their own. */
export function ringParts(sectors: readonly FundSector[]): RingPart[] {
  const weighted = sectors.flatMap(({ name, weightPercent }) =>
    weightPercent !== null && Number(weightPercent) > 0 ? [{ name, weightPercent }] : [],
  );
  const named = weighted.flatMap(({ name, weightPercent }) =>
    name === null ? [] : [{ label: name, weightPercent }],
  );
  const unnamed = weighted.filter(({ name }) => name === null);
  const others = [...named.slice(LARGEST), ...unnamed];
  const count = named.length - LARGEST;
  const label = [
    count > 0 && (count === 1 ? '1 more sector' : `${count} more sectors`),
    unnamed.length > 0 && 'Shares without a sector',
  ]
    .filter(Boolean)
    .join(', and ')
    .replace('and Shares', 'and shares');
  return [
    ...named.slice(0, LARGEST).map((part, index) => ({
      ...part,
      color: `var(--fp-series-${index + 1})`,
    })),
    ...(others.length > 0
      ? [
          {
            label,
            weightPercent: addPercents(others.map(({ weightPercent }) => weightPercent)),
            color: 'var(--fp-muted)',
          },
        ]
      : []),
  ];
}
