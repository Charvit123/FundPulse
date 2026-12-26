import clsx from 'clsx';
import { formatPercent } from '@/lib/format';

/** A percentage with its sign, so that the colour is never the only sign of a gain or a loss. */
export function ReturnValue({ percent, className }: { percent: string; className?: string }) {
  const text = formatPercent(percent);
  return (
    <span
      className={clsx(
        'font-semibold whitespace-nowrap',
        text.startsWith('+') && 'text-gain',
        text.startsWith('-') && 'text-loss',
        className,
      )}
    >
      {text}
    </span>
  );
}
