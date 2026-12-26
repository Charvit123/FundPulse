import clsx from 'clsx';
import { formatPercent, formatPoints } from '@/lib/format';

/** A percentage with its sign, so that the colour is never the only sign of a gain or a loss. */
export function ReturnValue({ percent, className }: { percent: string; className?: string }) {
  return <SignedValue text={formatPercent(percent)} className={className} />;
}

/** The same for percentage points, with three decimals and no unit. */
export function PointsValue({ points, className }: { points: string; className?: string }) {
  return <SignedValue text={formatPoints(points)} className={className} />;
}

function SignedValue({ text, className }: { text: string; className?: string }) {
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
