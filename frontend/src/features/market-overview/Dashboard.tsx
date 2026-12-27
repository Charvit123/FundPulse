import { useState, type ReactNode } from 'react';
import { Card } from '@/components/Card';
import { Notice } from '@/components/Notice';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { CategoryReturnsCard } from './CategoryReturnsCard';
import { DataAges } from './DataAges';
import { isSerious as isSeriousNotice } from './describe-overview';
import { DirectionGauge } from './DirectionGauge';
import { EstimateHero } from './EstimateHero';
import { MissingPanels } from './MissingPanels';
import { MoverList } from './MoverList';
import { OverviewNotices } from './OverviewNotices';
import { SectorTiles } from './SectorTiles';
import { useMarketOverview } from './use-market-overview';

const MOVERS = 3;

interface DashboardProps {
  /** Shown as long as there is no fund data at all. */
  whenEmpty: ReactNode;
}

/** The short view of the market. The Market Overview page has the complete lists of the same answer. */
export function Dashboard({ whenEmpty }: DashboardProps) {
  const [paused, setPaused] = useState(false);
  const { data, error, refetch } = useMarketOverview({ refreshes: !paused });
  if (!data) {
    return (
      <Card>
        {error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="the market overview" rows={8} />
        )}
      </Card>
    );
  }
  const { estimates, categories } = data;
  const hasEstimates = typeof estimates !== 'string';
  const hasCategories = typeof categories !== 'string';
  // A warning comes before the figures that it is about.
  const isSerious = data.notices.some(isSeriousNotice);
  const notices = <OverviewNotices notices={data.notices} />;
  return (
    <>
      {error && (
        <Notice tone="warning" live title="The dashboard could not be refreshed">
          The figures may be out of date.
        </Notice>
      )}
      {isSerious && notices}
      {hasEstimates && (
        <>
          <div className="grid grid-cols-1 gap-4.5 desktop:grid-cols-[2fr_1fr]">
            <EstimateHero
              unverified={data.unverified}
              estimates={estimates}
              today={data.session.date}
              paused={paused}
              onPause={setPaused}
            />
            <DirectionGauge estimates={estimates} />
          </div>
          {estimates.medianPercent !== null && (
            <div className="grid grid-cols-1 gap-4.5 desktop:grid-cols-2">
              <MoverList
                kind="rises"
                movers={estimates.rises.slice(0, MOVERS)}
                valuationAt={estimates.basis.valuationAt}
              />
              <MoverList
                kind="falls"
                movers={estimates.falls.slice(0, MOVERS)}
                valuationAt={estimates.basis.valuationAt}
              />
            </div>
          )}
        </>
      )}
      {(hasCategories || hasEstimates) && (
        <div className="grid grid-cols-1 gap-4.5 desktop:grid-cols-2">
          {hasCategories && (
            <CategoryReturnsCard
              demo={categories.demo}
              endDate={categories.endDate}
              categories={categories.list}
            />
          )}
          {hasEstimates && (
            <SectorTiles
              sectors={estimates.sectors.list}
              valuationAt={estimates.basis.valuationAt}
            />
          )}
        </div>
      )}
      <DataAges overview={data} />
      {!isSerious && notices}
      <MissingPanels overview={data} />
      {!hasEstimates && !hasCategories && whenEmpty}
      {data.sources.length > 0 && (
        <p className="max-w-[92ch] text-note text-muted">{data.sources.join('. ')}</p>
      )}
    </>
  );
}
