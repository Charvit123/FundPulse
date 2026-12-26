import clsx from 'clsx';
import { barColor } from './describe-comparison';

/** The colour of a fund, always beside its name. */
export function ColorMark({ slot }: { slot: number }) {
  return (
    <span
      className={clsx('inline-block h-1 w-5 shrink-0 rounded-full', barColor(slot))}
      aria-hidden
    />
  );
}
