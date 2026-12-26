import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { SelectField } from '@/components/Field';
import { Notice } from '@/components/Notice';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { ApiError } from '@/lib/api-client';
import { formatDay, formatWeight } from '@/lib/format';
import type { ChangesUnavailable, UnmatchedLine } from './changes-data';
import { ChangesTable } from './ChangesTable';
import type { Days } from './describe-changes';
import { describeAssetClass, unavailableTexts } from './describe-holdings';
import { GroupChangesCard } from './GroupChangesCard';
import { useDisclosureHistory, usePortfolioChanges } from './use-holdings';

const reasons: Record<ChangesUnavailable, { title: string; description: string }> = {
  ...unavailableTexts,
  NO_EARLIER_PORTFOLIO: {
    title: 'There is no earlier portfolio to compare with',
    description: 'FundPulse has only one portfolio of this fund so far.',
  },
};

interface PortfolioChangesViewProps {
  schemeCode: string;
  from: string | undefined;
  to: string | undefined;
  /** Without days, the two latest portfolios are compared. */
  onDaysChange: (from?: string, to?: string) => void;
}

/** What differs between two portfolios that a fund house published. Never described as trades. */
export function PortfolioChangesView({
  schemeCode,
  from,
  to,
  onDaysChange,
}: PortfolioChangesViewProps) {
  const { data, error, refetch, isPlaceholderData } = usePortfolioChanges(schemeCode, from, to);
  const history = useDisclosureHistory(schemeCode);

  if (error && !isPlaceholderData && !data) {
    const canReset =
      (from ?? to) && error instanceof ApiError && [400, 404].includes(error.status ?? 0);
    return (
      <Card>
        {canReset ? (
          <UnavailableState
            title="These two dates cannot be compared"
            description={
              <>
                <p>
                  Each date needs a portfolio, and the first date must be before the second one.
                </p>
                <Button className="mt-3" variant="secondary" onClick={() => onDaysChange()}>
                  Compare the two latest portfolios
                </Button>
              </>
            }
          />
        ) : (
          <ErrorState error={error} onRetry={() => void refetch()} />
        )}
      </Card>
    );
  }
  if (!data) {
    return (
      <Card>
        <LoadingState label="portfolio changes" rows={6} />
      </Card>
    );
  }

  const { earlier, later, unavailable, daysBetween } = data;
  if (!earlier || !later) {
    return <Card>{unavailable && <UnavailableState {...reasons[unavailable]} />}</Card>;
  }

  const days = { earlier: formatDay(earlier.asOfDate), later: formatDay(later.asOfDate) };
  const known = history.data?.disclosures.map(({ asOfDate }) => asOfDate) ?? [];
  const optionsFor = (chosen: string, allowed: (day: string) => boolean) =>
    (known.includes(chosen) ? known : [chosen, ...known])
      .filter((day) => day === chosen || allowed(day))
      .map((day) => ({ value: day, label: formatDay(day) }));

  return (
    <div className="grid grid-cols-1 gap-4.5" aria-busy={isPlaceholderData}>
      {error && (
        <Notice tone="warning" live title="The changes could not be refreshed">
          They may be out of date.
        </Notice>
      )}
      <Card>
        <CardHeader
          title={`Portfolio of ${days.later} compared with ${days.earlier}`}
          description={`${daysBetween === 1 ? '1 day' : `${daysBetween} days`} apart. Both were published by the fund house.`}
        />
        <div className="flex flex-wrap gap-4">
          <SelectField
            className="w-full tablet:w-60"
            label="Earlier portfolio"
            value={earlier.asOfDate}
            options={optionsFor(earlier.asOfDate, (day) => day < later.asOfDate)}
            onChange={({ target }) => onDaysChange(target.value, later.asOfDate)}
          />
          <SelectField
            className="w-full tablet:w-60"
            label="Later portfolio"
            value={later.asOfDate}
            options={optionsFor(later.asOfDate, (day) => day > earlier.asOfDate)}
            onChange={({ target }) => onDaysChange(earlier.asOfDate, target.value)}
          />
        </div>
        {history.error && (
          <p className="mt-3 text-note text-muted">
            The other portfolio dates could not be loaded.
          </p>
        )}
        <p className="mt-4 max-w-[92ch]">
          <b>
            These are differences between two disclosures. They do not show when, or at what price,
            anything was traded.
          </b>{' '}
          A weight also changes when prices move or when money enters or leaves the fund, even if
          the fund buys and sells nothing.
        </p>
        <p className="mt-3 text-note text-muted">{data.sources.join('. ')}</p>
      </Card>
      <ChangesTable
        key={`${earlier.asOfDate} ${later.asOfDate}`}
        holdings={data.holdings}
        counts={data.counts}
        days={days}
      />
      <UnmatchedLines days={days} earlier={data.earlierUnmatched} later={data.laterUnmatched} />
      <div className="grid items-start gap-4.5 desktop:grid-cols-2">
        {data.industries.length > 0 && (
          <GroupChangesCard
            title="Sectors"
            description="Shares only, in the fund house's own words. A renamed sector looks like one that left and one that is new."
            days={days}
            rows={data.industries.map((row) => ({ ...row, label: row.name ?? 'Not stated' }))}
          />
        )}
        <GroupChangesCard
          title="Asset types"
          description="All lines of the portfolio, with cash and derivatives."
          days={days}
          rows={data.assetClasses.map((row) => ({ ...row, label: describeAssetClass(row.name) }))}
        />
      </div>
    </div>
  );
}

interface UnmatchedLinesProps {
  days: Days;
  earlier: readonly UnmatchedLine[];
  later: readonly UnmatchedLine[];
}

function UnmatchedLines({ days, earlier, later }: UnmatchedLinesProps) {
  if (earlier.length + later.length === 0) return null;
  return (
    <Card>
      <CardHeader
        title="Lines that cannot be followed"
        description="They have no valid ISIN in the file. FundPulse does not join them by name, so they are not in the changes above."
      />
      <div className="grid gap-x-9 gap-y-5 tablet:grid-cols-2">
        {[
          { day: days.earlier, lines: earlier },
          { day: days.later, lines: later },
        ].map(({ day, lines }) => (
          <section key={day}>
            <h3 className="font-semibold">{day}</h3>
            {lines.length === 0 && <p className="text-muted">None</p>}
            <ul className="mt-1.5 grid gap-1.5">
              {lines.map(({ name, weightPercent }, index) => (
                <li key={index} className="flex items-baseline justify-between gap-3">
                  <span className="min-w-0 break-words">{name ?? 'Name not disclosed'}</span>
                  <span className="shrink-0">
                    {weightPercent ? formatWeight(weightPercent) : 'Weight not given'}
                  </span>
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>
    </Card>
  );
}
