import type { ReactNode } from 'react';
import { Badge } from '@/components/Badge';
import { Card, CardHeader } from '@/components/Card';
import { DataTable } from '@/components/DataTable';
import { GroupChangesCard } from '@/features/holdings/GroupChangesCard';
import { formatDay, formatWeight } from '@/lib/format';
import { noConcentrationTexts } from './describe-sectors';
import { ringParts } from './ring-parts';
import type { FundSectors, SectorPortfolio } from './sector-data';
import { SectorRing } from './SectorRing';

const nameOf = (name: string | null) => name ?? 'Shares without a sector';

/** The sectors of one portfolio and how much the largest of them hold. */
export function SectorWeightsCard({
  data,
  portfolio,
}: {
  data: FundSectors;
  portfolio: SectorPortfolio;
}) {
  const { asOfDate, ageDays, overdue, sharesWithoutWeight } = portfolio;
  const parts = ringParts(data.sectors);
  return (
    <Card>
      <CardHeader
        title="Sectors of the shares"
        description={`Percent of net assets in the portfolio disclosed as of ${formatDay(asOfDate)}, ${ageDays === 1 ? '1 day' : `${ageDays} days`} ago. The fund may have traded since.`}
        aside={
          <div className="flex flex-wrap gap-2">
            {overdue && <Badge tone="warning">Newer one is due</Badge>}
            {data.demo && <Badge tone="gold">Demo data, not a real portfolio</Badge>}
          </div>
        }
      />
      {parts.length > 0 ? (
        <div className="grid items-start gap-x-12 gap-y-6 desktop:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
          <SectorRing parts={parts} sharesPercent={portfolio.sharesPercent} />
          <ConcentrationList portfolio={portfolio} />
        </div>
      ) : (
        <p>{noConcentrationTexts.NO_SHARES}</p>
      )}
      <p className="mt-4 max-w-[92ch] text-note text-muted">
        The open part of the ring is cash, debt and everything else that is not a share. Sector
        names are the fund house&apos;s own.{' '}
        {sharesWithoutWeight > 0 &&
          `${sharesWithoutWeight === 1 ? '1 share has' : `${sharesWithoutWeight} shares have`} no disclosed weight and are not included. `}
        {data.sources.join('. ')}
      </p>
    </Card>
  );
}

function ConcentrationList({ portfolio: { concentration } }: { portfolio: SectorPortfolio }) {
  return (
    <section>
      <h3 className="mb-2 font-semibold">Concentration</h3>
      {typeof concentration === 'string' ? (
        <p className="text-muted">{noConcentrationTexts[concentration]}</p>
      ) : (
        <>
          <dl className="grid gap-3">
            <Figure label={`Largest, ${concentration.largestName}`}>
              {formatWeight(concentration.largestPercent)}
            </Figure>
            <Figure
              label={concentration.sectors < 3 ? 'All sectors together' : '3 largest together'}
            >
              {formatWeight(concentration.topThreePercent)}
            </Figure>
            <Figure label="Sectors named in the portfolio">{concentration.sectors}</Figure>
          </dl>
          <p className="mt-3 text-note text-muted">
            A house that uses narrow sector names looks less concentrated than one with broad names.
          </p>
        </>
      )}
    </section>
  );
}

const Figure = ({ label, children }: { label: string; children: ReactNode }) => (
  <div className="flex items-baseline justify-between gap-3 border-b border-line pb-3">
    <dt className="min-w-0 break-words text-muted">{label}</dt>
    <dd className="font-semibold">{children}</dd>
  </div>
);

/** Every sector, with its weight in the portfolio before when there is one. */
export function SectorTable({
  data: { sectors, earlierDate },
  asOfDate,
}: {
  data: FundSectors;
  asOfDate: string;
}) {
  if (sectors.length === 0) return null;
  const changed = sectors.flatMap(({ name, change }) =>
    change ? [{ ...change, label: nameOf(name) }] : [],
  );
  if (earlierDate && changed.length > 0) {
    return (
      <GroupChangesCard
        title="Sectors"
        description="Differences between two disclosed portfolios, in points of net assets. They include price changes and do not show trades. A sector that only one of them names has no difference."
        days={{ earlier: formatDay(earlierDate), later: formatDay(asOfDate) }}
        rows={changed}
      />
    );
  }
  return (
    <section className="grid grid-cols-1 gap-3">
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">All sectors</h2>
        <p className="text-note text-muted">
          There is no earlier portfolio here yet, so changes cannot be shown.
        </p>
      </div>
      <DataTable
        caption="Weight of each sector"
        columns={[
          { id: 'name', header: 'Sector', cell: ({ name }) => nameOf(name) },
          {
            id: 'weight',
            header: formatDay(asOfDate),
            numeric: true,
            cell: ({ weightPercent }) => weightPercent && formatWeight(weightPercent),
          },
        ]}
        rows={sectors}
        rowKey={({ name }) => nameOf(name)}
      />
    </section>
  );
}
