import type { ReactNode } from 'react';
import { Card } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { formatCoverage, formatWeight } from '@/lib/format';
import type { AccuracySummary } from './accuracy-data';
import { noChangeWins, plural, withoutSign } from './describe-accuracy';

interface AccuracyTilesProps {
  summary: AccuracySummary;
  ofOneFund: boolean;
}

/** The main figures. With too few days it shows how many there are, and no error. */
export function AccuracyTiles({ summary, ofOneFund }: AccuracyTilesProps) {
  const { statistics, days, requiredDays, excluded, comparisons } = summary;
  if (!statistics) return <TooFewDays days={days} requiredDays={requiredDays} />;

  const all = ofOneFund ? 'days' : 'comparisons';
  const { error, noChange } = statistics;
  return (
    <>
      {noChangeWins(summary) && (
        <Notice tone="warning" title="The estimates were no better than saying “no change”">
          A forecast that the NAV stays the same was at least as close at the median. These
          estimates added nothing in this period.
        </Notice>
      )}
      <ul
        aria-label="Accuracy figures"
        className="grid gap-4.5 tablet:grid-cols-2 desktop:grid-cols-4"
      >
        <Tile label="Median error" value={formatWeight(error.median)}>
          Half of the {all} were closer than this. The average is {formatWeight(error.mean)}.
        </Tile>
        <Tile label="95th percentile" value={formatWeight(error.percentile95)}>
          19 {all} in 20 were at least this close. The largest error is{' '}
          {formatWeight(error.largest)}.
        </Tile>
        <Tile label="If we had said “no change”" value={formatWeight(noChange.median)}>
          Median error of the simplest guess. The estimate was closer in{' '}
          {formatWeight(statistics.closerThanNoChange)} of the {all}.
        </Tile>
        <Tile
          label={ofOneFund ? 'Days left out' : 'Comparisons left out'}
          value={excluded.toLocaleString('en-IN')}
        >
          {excluded === 0
            ? `None. All ${plural(comparisons, ofOneFund ? 'day' : 'comparison')} counted.`
            : `Beside ${comparisons.toLocaleString('en-IN')} that count. The reasons are below.`}
        </Tile>
      </ul>
      <p className="max-w-[92ch] text-muted">
        {Number(statistics.averageSigned) === 0
          ? 'On average the estimates were neither too high nor too low.'
          : `On average the estimates were too ${Number(statistics.averageSigned) > 0 ? 'high' : 'low'}, by ${formatWeight(withoutSign(statistics.averageSigned))} when highs and lows offset each other.`}{' '}
        Average coverage {formatCoverage(statistics.averageCoverage)}. The portfolio in use was{' '}
        {statistics.averagePortfolioAge} days old on average.
      </p>
    </>
  );
}

function Tile({ label, value, children }: { label: string; value: string; children: ReactNode }) {
  return (
    <li className="rounded-card border border-line bg-card p-4.5 shadow-card transition duration-350 ease-soft hover:shadow-lift motion-safe:hover:-translate-y-[3px] tablet:px-6 tablet:py-5.5">
      <h2 className="text-note text-muted">{label}</h2>
      <p className="my-1 font-serif text-metric font-semibold">{value}</p>
      <p className="text-note text-muted">{children}</p>
    </li>
  );
}

function TooFewDays({ days, requiredDays }: { days: number; requiredDays: number }) {
  return (
    <Card>
      <p className="font-semibold">
        {plural(days, 'trading day')} of the {requiredDays} needed
      </p>
      <div className="my-2.5 h-2.5 max-w-130 overflow-hidden rounded-full bg-track" aria-hidden>
        <div
          className="h-full rounded-full bg-action"
          style={{ width: `${Math.min(100, (days / requiredDays) * 100)}%` }}
        />
      </div>
      <p className="max-w-[92ch] text-muted">
        FundPulse states no typical error before that, because a few days can look good or bad by
        chance. More funds on the same day do not help, since they move together. A longer period
        may have enough days.
      </p>
    </Card>
  );
}
