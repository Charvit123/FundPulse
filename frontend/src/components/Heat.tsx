import type { CSSProperties } from 'react';
import { formatWeight } from '@/lib/format';

/** A weight on a shade. A stronger shade is a larger weight, and the number is always there. */
export function HeatValue({ percent, strongest }: { percent: string; strongest: number }) {
  const heat = strongest > 0 ? Math.max(0, Number(percent)) / strongest : 0;
  return (
    <span
      className="heat inline-block w-full max-w-40 rounded-item px-3 py-1.5 text-right font-semibold"
      style={{ '--heat': heat.toFixed(3) } as CSSProperties}
    >
      {formatWeight(percent)}
    </span>
  );
}

/** What the shades of a table mean. */
export function HeatScale({ strongest }: { strongest: number }) {
  return (
    <p className="flex items-center gap-2 text-note text-muted">
      0%
      <span className="heat-scale h-3 w-28 rounded-full border border-line" aria-hidden />
      {formatWeight(strongest.toFixed(4))}
    </p>
  );
}
