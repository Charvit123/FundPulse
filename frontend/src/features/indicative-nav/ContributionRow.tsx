import clsx from 'clsx';
import type { ReactNode } from 'react';
import { PointsValue } from '@/components/ReturnValue';

interface ContributionRowProps {
  name: string;
  detail: ReactNode;
  points: string;
  /** The largest contribution in the list, which fills half of the width. */
  longest: number;
  /** Draws a hatched bar, because nothing was measured. */
  assumed?: boolean;
}

/** A name with its contribution as a figure and as a bar left or right of zero. */
export function ContributionRow({
  name,
  detail,
  points,
  longest,
  assumed = false,
}: ContributionRowProps) {
  const value = Number(points);
  const half = longest > 0 ? (Math.abs(value) / longest) * 50 : 0;
  return (
    <li>
      <div className="flex items-baseline justify-between gap-3">
        <span className="min-w-0 break-words">
          <span className="font-semibold">{name}</span>{' '}
          <span className="block text-note text-muted">{detail}</span>
        </span>
        <PointsValue points={points} />
      </div>
      <div className="relative mt-1.5 h-2 rounded-full bg-chip" aria-hidden>
        <div
          className={clsx(
            'contribution-bar absolute inset-y-0',
            value < 0
              ? 'right-1/2 origin-right rounded-l-full text-loss'
              : 'left-1/2 origin-left rounded-r-full text-gain',
            assumed ? 'hatched' : 'bg-current',
          )}
          style={{ width: `${half}%` }}
        />
        <div className="absolute -inset-y-0.5 left-1/2 w-px bg-muted" />
      </div>
    </li>
  );
}
