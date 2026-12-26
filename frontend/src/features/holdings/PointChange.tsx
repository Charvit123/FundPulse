import clsx from 'clsx';
import { formatPointChange } from '@/lib/format';

/** A bar to the right for more and to the left for less. Not in the colours of gains and losses. */
export function PointChange({ points, longest }: { points: string; longest: number }) {
  const value = Number(points);
  const width = longest > 0 ? (Math.abs(value) / longest) * 50 : 0;
  return (
    <>
      <span className="font-semibold whitespace-nowrap">{formatPointChange(points)}</span>
      <span className="relative mt-1 block h-1.5 rounded-full bg-track" aria-hidden>
        <span
          className={clsx(
            'absolute inset-y-0 rounded-full',
            value < 0 ? 'right-1/2 bg-series-2' : 'left-1/2 bg-series-1',
          )}
          style={{ width: `${width}%` }}
        />
        <span className="absolute -inset-y-0.5 left-1/2 w-px bg-muted" />
      </span>
    </>
  );
}
