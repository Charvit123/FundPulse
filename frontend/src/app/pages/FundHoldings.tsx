import { useSearchParams } from 'react-router';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { ChoiceBar } from '@/components/ChoiceBar';
import { Notice } from '@/components/Notice';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import {
  describeAssetClass,
  isUnmatched,
  unavailableTexts,
} from '@/features/holdings/describe-holdings';
import { DisclosureCard } from '@/features/holdings/DisclosureCard';
import { HoldingsTable } from '@/features/holdings/HoldingsTable';
import { PortfolioChangesView } from '@/features/holdings/PortfolioChangesView';
import { useDisclosureHistory, usePortfolio } from '@/features/holdings/use-holdings';
import { WeightsCard } from '@/features/holdings/WeightsCard';
import { ApiError } from '@/lib/api-client';
import { formatDay } from '@/lib/format';
import { useFundContext } from './fund-context';

const DAY = /^\d{4}-\d{2}-\d{2}$/;

const VIEWS = [
  { value: 'holdings', label: 'Holdings' },
  { value: 'changes', label: 'Changes between dates' },
] as const;

/** The disclosed portfolios of a fund. The view and its days are in the address. */
export function FundHoldings() {
  const { schemeCode } = useFundContext();
  const [params, setParams] = useSearchParams();
  const isChanges = params.get('view') === 'changes';
  const dayIn = (name: string) => {
    const day = params.get(name);
    return day && DAY.test(day) ? day : undefined;
  };
  const show = (next: Record<string, string>) => setParams(next, { preventScrollReset: true });

  return (
    <>
      <div className="flex">
        <ChoiceBar
          label="View of the disclosed portfolios"
          choices={VIEWS}
          value={isChanges ? 'changes' : 'holdings'}
          onChange={(view) => show(view === 'changes' ? { view } : {})}
        />
      </div>
      {isChanges ? (
        <PortfolioChangesView
          schemeCode={schemeCode}
          from={dayIn('from')}
          to={dayIn('to')}
          onDaysChange={(from, to) =>
            show({ view: 'changes', ...(from && { from }), ...(to && { to }) })
          }
        />
      ) : (
        <PortfolioOfDay
          schemeCode={schemeCode}
          asOf={dayIn('asOf')}
          showDate={(day) => show(day ? { asOf: day } : {})}
        />
      )}
    </>
  );
}

interface PortfolioOfDayProps {
  schemeCode: string;
  /** Undefined for the latest. */
  asOf: string | undefined;
  showDate: (day: string | undefined) => void;
}

/** What a fund held on one past day, as its fund house disclosed it. */
function PortfolioOfDay({ schemeCode, asOf, showDate }: PortfolioOfDayProps) {
  const { data, error, refetch } = usePortfolio(schemeCode, asOf);
  const history = useDisclosureHistory(schemeCode);

  if (!data) {
    const isUnknownDay = asOf && error instanceof ApiError && error.status === 404;
    return (
      <Card>
        {isUnknownDay ? (
          <UnavailableState
            title={`There is no portfolio for ${asOf}`}
            description={
              <Button className="mt-2" variant="secondary" onClick={() => showDate(undefined)}>
                Show the latest portfolio
              </Button>
            }
          />
        ) : error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="disclosed holdings" rows={6} />
        )}
      </Card>
    );
  }

  const { disclosure, unavailable, summary, holdings } = data;
  if (!disclosure) {
    return <Card>{unavailable && <UnavailableState {...unavailableTexts[unavailable]} />}</Card>;
  }

  const day = formatDay(disclosure.asOfDate);
  const unmatched = holdings.filter(isUnmatched).length;
  return (
    <>
      {error && (
        <Notice tone="warning" live title="The holdings could not be refreshed">
          They may be out of date.
        </Notice>
      )}
      <DisclosureCard
        portfolio={data}
        disclosure={disclosure}
        dates={history.data?.disclosures.map((item) => item.asOfDate) ?? []}
        onDateChange={showDate}
      />
      {history.error && (
        <Notice tone="warning" live title="The earlier portfolio dates could not be loaded">
          <Button variant="secondary" onClick={() => void history.refetch()}>
            Try again
          </Button>
        </Notice>
      )}
      {summary && (
        <div className="grid items-start gap-4.5 desktop:grid-cols-2">
          <WeightsCard
            title="Asset types"
            ofWhole
            description={`Share of the portfolio on ${day}, as disclosed. Not adjusted to 100%.`}
            rows={summary.assetClasses.map(({ name, ...share }) => ({
              ...share,
              label: describeAssetClass(name),
            }))}
          />
          {summary.industries.length > 0 && (
            <WeightsCard
              key={disclosure.asOfDate}
              title="Industries of the shares"
              description={`Share of the portfolio on ${day}, in the fund house's own words.`}
              rows={summary.industries.map(({ name, ...share }) => ({
                ...share,
                label: name ?? 'Not stated',
              }))}
            />
          )}
        </div>
      )}
      <Card>
        <CardHeader
          title="Disclosed holdings"
          description={`Every line of the portfolio of ${day}. Values and weights are those of that day, not of today.`}
        />
        {unmatched > 0 && (
          <p className="mb-3 text-note text-muted">
            {unmatched === 1 ? '1 share is' : `${unmatched} shares are`} not matched with a listed
            stock. They stay in the list and in the totals.
          </p>
        )}
        <HoldingsTable key={disclosure.asOfDate} holdings={holdings} />
      </Card>
    </>
  );
}
