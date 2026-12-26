import { ArrowLeftRight, Layers } from 'lucide-react';
import { useNavigate, useSearchParams } from 'react-router';
import { ButtonLink } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { Notice } from '@/components/Notice';
import {
  codesOf,
  comparePath,
  overlapPath,
  readComparison,
  type Slots,
} from '@/features/comparison/comparison-search';
import { placeFunds, warningTexts, type Placed } from '@/features/comparison/describe-comparison';
import { FundSetPage } from '@/features/comparison/FundSetPage';
import { PairButton } from '@/features/comparison/PairButton';
import { IndustryCard } from '@/features/comparison/PortfolioCards';
import { formatDay, formatWeight } from '@/lib/format';
import { ConcentrationCard } from './ConcentrationCard';
import type { Overlap, OverlapFund, OverlapPair } from './overlap-data';
import { PairDetail } from './PairDetail';
import { SectorCard } from './SectorCard';
import { SharedStocksCard } from './SharedStocksCard';
import { useOverlap } from './use-overlap';

/** What two to five disclosed portfolios have in common. The funds and the chosen pair are in the address. */
export function OverlapPage({ title, purpose }: { title: string; purpose: string }) {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const { slots, tooMany } = readComparison(params);
  const overlap = useOverlap(codesOf(slots));

  return (
    <FundSetPage
      title={title}
      purpose={purpose}
      icon={Layers}
      slots={slots}
      tooMany={tooMany}
      onSlotsChange={(next) =>
        // At once, so that a second quick click adds to this list and not to the one before it.
        void navigate(overlapPath(next), { preventScrollReset: true, flushSync: true })
      }
      answer={overlap}
      footer="Overlap compares public funds with each other. FundPulse does not know what anybody has invested, and does not say how much overlap is too much."
    >
      {(data, isUpdating) => (
        <Results
          data={data}
          slots={slots}
          chosen={params.get('pair')}
          isUpdating={isUpdating}
          onChoose={(pair) =>
            void navigate(overlapPath(slots, pair), { replace: true, preventScrollReset: true })
          }
        />
      )}
    </FundSetPage>
  );
}

interface PlacedPair extends OverlapPair {
  key: string;
  one: Placed<OverlapFund>;
  other: Placed<OverlapFund>;
}

interface ResultsProps {
  data: Overlap;
  slots: Slots;
  chosen: string | null;
  isUpdating: boolean;
  onChoose: (pair: string) => void;
}

function Results({ data, slots, chosen, isUpdating, onChoose }: ResultsProps) {
  const funds = placeFunds(slots, data.funds);
  const pairs = placePairs(data.pairs, funds);
  const selected = pairs.find(({ key }) => key === chosen) ?? pairs[0];
  const warnings = data.warnings.filter((warning) => warning !== 'DIFFERENT_INDUSTRY_NAMES');
  if (!selected) return null;

  return (
    <>
      <PortfolioDates funds={funds} />
      {warnings.length > 0 && !isUpdating && (
        <Notice tone="warning" title="Keep this in mind">
          <ul className="grid list-disc gap-0.5 pl-4.5">
            {warnings.map((warning) => (
              <li key={warning}>{warningTexts[warning]}</li>
            ))}
          </ul>
        </Notice>
      )}
      <div className="grid grid-cols-1 items-start gap-4.5 desktop:grid-cols-[minmax(0,1fr)_minmax(0,2fr)]">
        <Card>
          <CardHeader
            title={pairs.length === 1 ? 'Overlap' : 'Pairs, highest first'}
            description="For each Indian share that both funds hold, the smaller of its two weights, added up. Cash, debt and foreign shares do not count."
          />
          <ul className="grid gap-2" aria-label="Pairs of funds">
            {pairs.map((pair) => (
              <li key={pair.key}>
                <PairButton
                  one={pair.one}
                  other={pair.other}
                  percent={pair.percent}
                  isSelected={pair === selected}
                  onSelect={() => onChoose(pair.key)}
                />
              </li>
            ))}
          </ul>
          <UnmatchedShares funds={funds} />
        </Card>
        <div className="grid grid-cols-1 gap-4.5">
          <PairDetail
            key={selected.key}
            pair={selected}
            one={selected.one}
            other={selected.other}
          />
          <SectorCard
            pair={selected}
            one={selected.one}
            other={selected.other}
            namesDiffer={selected.one.amcName !== selected.other.amcName}
          />
        </div>
      </div>
      <SharedStocksCard funds={funds} stocks={data.sharedStocks} />
      <ConcentrationCard funds={funds} />
      <IndustryCard
        funds={funds}
        namesDiffer={data.warnings.includes('DIFFERENT_INDUSTRY_NAMES')}
      />
      <ButtonLink
        to={comparePath(slots)}
        variant="secondary"
        icon={ArrowLeftRight}
        className="justify-self-start"
      >
        Compare returns of these funds
      </ButtonLink>
    </>
  );
}

/** The pair with the largest overlap first. Pairs without a percentage are last. */
function placePairs(
  pairs: readonly OverlapPair[],
  funds: readonly Placed<OverlapFund>[],
): PlacedPair[] {
  const byCode = new Map(funds.map((fund) => [fund.schemeCode, fund]));
  return pairs
    .flatMap((pair): PlacedPair[] => {
      const one = byCode.get(pair.first);
      const other = byCode.get(pair.second);
      return one && other ? [{ ...pair, key: `${pair.first},${pair.second}`, one, other }] : [];
    })
    .sort((a, b) => Number(b.percent ?? -1) - Number(a.percent ?? -1));
}

/** One sentence when all portfolios are from one day. Otherwise the dates are in the table of the funds. */
function PortfolioDates({ funds }: { funds: readonly OverlapFund[] }) {
  const dates = new Set(
    funds.flatMap(({ portfolio }) => (typeof portfolio === 'string' ? [] : [portfolio.asOfDate])),
  );
  if (dates.size === 0) return null;
  const days = [...dates].sort().map(formatDay);
  return (
    <p className="font-semibold">
      {days.length === 1
        ? `From portfolios disclosed as of ${days[0]}.`
        : `From portfolios disclosed as of ${days.slice(0, -1).join(', ')} and ${days.at(-1)}.`}{' '}
      <span className="font-medium text-muted">
        These are not live positions, and the funds may have traded since.
      </span>
    </p>
  );
}

function UnmatchedShares({ funds }: { funds: readonly Placed<OverlapFund>[] }) {
  const unmatched = funds.flatMap(({ shortName, portfolio }) =>
    typeof portfolio !== 'string' && Number(portfolio.equityWithoutIsinPercent) > 0
      ? [`${shortName} ${formatWeight(portfolio.equityWithoutIsinPercent)}`]
      : [],
  );
  if (unmatched.length === 0) return null;
  return (
    <p className="mt-4 text-note text-muted">
      Some shares have no valid ISIN in the file and cannot be matched, so the true overlap can be
      higher: {unmatched.join(', ')}.
    </p>
  );
}
