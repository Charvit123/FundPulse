import { Card } from '@/components/Card';
import type { FundMark } from '@/features/comparison/describe-comparison';
import { formatWeight } from '@/lib/format';
import type { OverlapPair } from './overlap-data';
import { SharedWeightChart } from './SharedWeightChart';

interface PairProps {
  pair: OverlapPair;
  one: FundMark;
  other: FundMark;
}

/** The overlap of the chosen pair, and the shares that it comes from. */
export function PairDetail({ pair, one, other }: PairProps) {
  const { percent, unavailable, sameFund, stocks, withoutWeight } = pair;
  if (unavailable || percent === null) {
    return (
      <Card>
        <h2 className="font-serif text-title font-semibold tracking-tight">Not available</h2>
        <p className="mt-1 text-muted">
          {unavailable === 'NO_PORTFOLIO'
            ? 'At least one of these funds has no portfolio that FundPulse can use.'
            : 'At least one of these portfolios has no Indian shares that can be matched.'}
        </p>
      </Card>
    );
  }
  return (
    <Card>
      <h2>
        <span className="block font-serif text-figure font-semibold tracking-tight">
          {formatWeight(percent)}
        </span>
        <span className="text-muted">
          of {one.shortName} and {other.shortName} is{' '}
          {stocks.length === 0
            ? 'in the same shares. They have none in common.'
            : stocks.length === 1
              ? 'in the same share'
              : `in the same ${stocks.length} shares`}
        </span>
      </h2>
      {stocks.length > 0 && pair.firstInCommonPercent && pair.secondInCommonPercent && (
        <p className="mt-2 max-w-[80ch]">
          Together, {stocks.length === 1 ? 'this share is' : 'these shares are'}{' '}
          <b>{formatWeight(pair.firstInCommonPercent)}</b> of {one.shortName} and{' '}
          <b>{formatWeight(pair.secondInCommonPercent)}</b> of {other.shortName}.
        </p>
      )}
      {sameFund && (
        <p className="mt-2 text-note text-muted">
          These are plans of one fund, so they have the same portfolio. Cash and other assets are
          not counted, so this is below 100%.
        </p>
      )}
      {withoutWeight > 0 && (
        <p className="mt-2 text-note text-muted">
          {withoutWeight} more in common without a disclosed weight, not in the percentage.
        </p>
      )}
      {stocks.length > 0 && <SharedWeightChart stocks={stocks} one={one} other={other} />}
    </Card>
  );
}
