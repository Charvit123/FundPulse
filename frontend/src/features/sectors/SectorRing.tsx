import type { CSSProperties } from 'react';
import { formatWeight } from '@/lib/format';
import type { RingPart } from './ring-parts';

const RADIUS = 42;
const LENGTH = 2 * Math.PI * RADIUS;
/** Between two parts, so that they are told apart without colour. */
const GAP = 1.6;

interface SectorRingProps {
  parts: readonly RingPart[];
  /** Weight of all shares, shown in the middle. */
  sharesPercent: string;
}

/** The parts of one fund. The full circle is 100% of net assets, so the open part is not in shares. */
export function SectorRing({ parts, sharesPercent }: SectorRingProps) {
  const total = Math.max(
    100,
    parts.reduce((sum, { weightPercent }) => sum + Number(weightPercent), 0),
  );
  const lengths = parts.map(({ weightPercent }) => (Number(weightPercent) / total) * LENGTH);
  const starts = lengths.map((_, index) =>
    lengths.slice(0, index).reduce((sum, length) => sum + length, 0),
  );
  return (
    <div className="grid items-center gap-x-9 gap-y-4.5 tablet:grid-cols-[13rem_minmax(0,1fr)]">
      <div className="relative mx-auto w-full max-w-52" aria-hidden>
        <svg viewBox="0 0 100 100" className="block w-full -rotate-90">
          <circle
            cx="50"
            cy="50"
            r={RADIUS}
            fill="none"
            stroke="var(--fp-track)"
            strokeWidth="11"
          />
          {parts.map(({ label, color }, index) => (
            <circle
              key={label}
              className="ring-part"
              cx="50"
              cy="50"
              r={RADIUS}
              fill="none"
              stroke={color}
              strokeWidth="11"
              strokeDasharray={`${Math.max(0.5, lengths[index]! - GAP)} ${LENGTH}`}
              strokeDashoffset={-starts[index]!}
              style={{ '--row': index } as CSSProperties}
            />
          ))}
        </svg>
        <p className="absolute inset-0 grid place-content-center text-center">
          <span className="font-serif text-metric font-semibold">
            {formatWeight(sharesPercent)}
          </span>
          <span className="text-note text-muted">in shares</span>
        </p>
      </div>
      <ul className="grid gap-2.5" aria-label="Largest sectors">
        {parts.map(({ label, weightPercent, color }) => (
          <li key={label} className="flex items-baseline justify-between gap-3">
            <span className="flex min-w-0 items-baseline gap-2.5">
              <span
                className="size-3 shrink-0 self-center rounded-full"
                style={{ background: color }}
                aria-hidden
              />
              <span className="min-w-0 break-words">{label}</span>
            </span>
            <span className="font-semibold">{formatWeight(weightPercent)}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
