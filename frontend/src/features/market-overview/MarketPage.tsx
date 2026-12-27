import { useEffect, useId, useState, type ReactNode } from 'react';
import { useLocation } from 'react-router';
import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { PageContainer } from '@/components/Page';
import { ErrorState, UnavailableState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { PAST_PERFORMANCE } from '@/features/performance/describe-performance';
import { formatDay } from '@/lib/format';
import { CategoryTable } from './CategoryTable';
import { DataAges } from './DataAges';
import { estimatedAt, NO_INDICES, noCategoriesTexts, noEstimatesTexts } from './describe-overview';
import { DirectionGauge } from './DirectionGauge';
import { EstimateHero } from './EstimateHero';
import { IndexTable } from './IndexTable';
import { MarketMovers } from './MarketMovers';
import type { MarketEstimates, MarketOverview } from './overview-data';
import { OverviewNotices } from './OverviewNotices';
import { SectorTable } from './SectorTable';
import { SessionPanel } from './SessionPanel';
import { useMarketOverview } from './use-market-overview';

/** The complete lists behind the dashboard. Estimates and official returns are in separate sections. */
export function MarketPage({ title, purpose }: { title: string; purpose: string }) {
  const [paused, setPaused] = useState(false);
  const { data, error, refetch } = useMarketOverview({ refreshes: !paused });
  return (
    <PageContainer title={title} purpose={purpose}>
      {data ? (
        <>
          {error && (
            <Notice tone="warning" live title="The market overview could not be refreshed">
              The figures may be out of date.
            </Notice>
          )}
          <SessionPanel session={data.session} readAt={data.createdAt} />
          <OverviewNotices notices={data.notices} />
          <Estimates overview={data} paused={paused} onPause={setPaused} />
          <Categories categories={data.categories} />
          <Indices indices={data.indices} />
          <Section title="How old the data is" id="data">
            <DataAges overview={data} />
            {data.sources.length > 0 && (
              <p className="max-w-[92ch] text-note text-muted">{data.sources.join('. ')}</p>
            )}
          </Section>
          <ScrollToSection />
        </>
      ) : (
        <Card>
          {error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="the market overview" rows={8} />
          )}
        </Card>
      )}
    </PageContainer>
  );
}

interface SectionProps {
  title: string;
  /** For links to this part of the page. */
  id: string;
  description?: ReactNode;
  aside?: ReactNode;
  children: ReactNode;
}

function Section({ title, id, description, aside, children }: SectionProps) {
  const heading = useId();
  return (
    <section id={id} aria-labelledby={heading} className="mt-4 grid grid-cols-1 gap-3.5">
      <div className="flex flex-wrap items-end justify-between gap-x-4 gap-y-2">
        <div className="min-w-0">
          <h2 id={heading} className="font-serif text-metric font-semibold tracking-tight">
            {title}
          </h2>
          {description && <p className="max-w-[92ch] text-muted">{description}</p>}
        </div>
        {aside}
      </div>
      {children}
    </section>
  );
}

/** A link such as /market#sectors points to a part that exists only after the data has arrived. */
function ScrollToSection() {
  const { hash } = useLocation();
  useEffect(() => {
    if (hash) document.getElementById(hash.slice(1))?.scrollIntoView();
  }, [hash]);
  return null;
}

interface EstimatesProps {
  overview: MarketOverview;
  paused: boolean;
  onPause: (paused: boolean) => void;
}

function Estimates({ overview, paused, onPause }: EstimatesProps) {
  const { estimates, categories, session } = overview;
  if (typeof estimates === 'string') {
    return (
      <Section title="Estimated movement" id="estimates">
        <Card>
          <UnavailableState
            title="No estimates are available"
            description={noEstimatesTexts[estimates]}
          />
        </Card>
      </Section>
    );
  }
  const { sectors } = estimates;
  return (
    <>
      <div className="grid grid-cols-1 gap-4.5 desktop:grid-cols-[2fr_1fr]">
        <EstimateHero
          unverified={overview.unverified}
          estimates={estimates}
          today={session.date}
          paused={paused}
          onPause={onPause}
        />
        <DirectionGauge estimates={estimates} />
      </div>
      {estimates.medianPercent !== null && (
        <>
          <Section
            title="Estimated movers"
            id="movers"
            description="Up to ten funds in each direction, by estimated movement since the previous close. A large movement in one day says nothing about how good a fund is."
          >
            <MarketMovers
              estimates={estimates}
              categories={categoryChoices(estimates, categories)}
            />
          </Section>
          <Section
            title="Estimated movement by sector"
            id="sectors"
            description={`At ${estimatedAt(estimates.basis)}, from the disclosed shares of ${sectors.funds} ${sectors.funds === 1 ? 'fund' : 'funds'}, each counted the same. Sector names are those of the fund houses.${
              sectors.fundsWithoutSectors > 0
                ? ` ${sectors.fundsWithoutSectors} more left out, because too few of their shares have a sector.`
                : ''
            }`}
          >
            {sectors.list.length > 0 ? (
              <SectorTable sectors={sectors.list} />
            ) : (
              <Card>
                <p>No fund with an estimate names a sector for enough of its shares.</p>
              </Card>
            )}
          </Section>
        </>
      )}
    </>
  );
}

/** Categories that have funds. Without official returns, those of the movers are all that is known. */
function categoryChoices(
  { rises, falls }: MarketEstimates,
  categories: MarketOverview['categories'],
) {
  const known =
    typeof categories === 'string'
      ? [...rises, ...falls].map(({ categoryCode, categoryName }) => ({
          code: categoryCode,
          name: categoryName,
        }))
      : categories.list;
  return [...new Map(known.map(({ code, name }) => [code, { code, name }])).values()].sort((a, b) =>
    a.name.localeCompare(b.name),
  );
}

function Categories({ categories }: Pick<MarketOverview, 'categories'>) {
  if (typeof categories === 'string') {
    return (
      <Section title="Past returns by category" id="categories">
        <Card>
          <UnavailableState
            title="No returns are available"
            description={noCategoriesTexts[categories]}
          />
        </Card>
      </Section>
    );
  }
  return (
    <Section
      title="Past returns by category"
      id="categories"
      description={`Calculated from official NAVs to ${formatDay(categories.endDate)}, not from estimates. Each figure is the median Direct Growth plan of the category. Periods over one year are per year.`}
      aside={
        <Badge tone={categories.demo ? 'gold' : 'outline'}>
          {categories.demo ? 'Demo data, not real returns' : 'From official NAV'}
        </Badge>
      }
    >
      <CategoryTable categories={categories.list} />
      <p className="max-w-[92ch] text-note text-muted">
        A second number, such as 3 of 8, says how many funds have a return over that period. “To
        check” counts funds with a NAV more than 20% away from the one before it. Categories hold
        different things and carry different risks. {PAST_PERFORMANCE}
      </p>
    </Section>
  );
}

function Indices({ indices }: Pick<MarketOverview, 'indices'>) {
  return (
    <Section
      title="Market indices"
      id="indices"
      description={
        indices.list.length > 0
          ? 'Official closing levels, with dividends included, of the benchmarks that funds name. They are not levels from during the day.'
          : undefined
      }
      aside={indices.demo && <Badge tone="gold">Demo data, not real levels</Badge>}
    >
      {indices.list.length > 0 ? (
        <IndexTable indices={indices.list} />
      ) : (
        <Card>
          <UnavailableState title="Index levels are not licensed" description={NO_INDICES} />
        </Card>
      )}
    </Section>
  );
}
