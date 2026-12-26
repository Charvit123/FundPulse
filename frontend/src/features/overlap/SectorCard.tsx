import { Card, CardHeader } from '@/components/Card';
import { ColorMark } from '@/features/comparison/ColorMark';
import type { FundMark } from '@/features/comparison/describe-comparison';
import { WeightBar } from '@/features/comparison/PortfolioCards';
import { formatWeight } from '@/lib/format';
import type { OverlapPair } from './overlap-data';

const SHOWN = 6;

interface SectorCardProps {
  pair: OverlapPair;
  one: FundMark;
  other: FundMark;
  /** The funds are from different fund houses, which name industries in their own words. */
  namesDiffer: boolean;
}

/** The same sum as the stock overlap, over industry names instead of shares. */
export function SectorCard({ pair, one, other, namesDiffer }: SectorCardProps) {
  const { sectorPercent, sectors } = pair;
  const longest = Math.max(
    0,
    ...sectors.flatMap(({ firstPercent, secondPercent }) => [
      Number(firstPercent),
      Number(secondPercent),
    ]),
  );
  return (
    <Card>
      <CardHeader
        title="Sector overlap"
        description="For each sector name in both files, the smaller of its two weights, added up."
      />
      {sectorPercent === null ? (
        <p className="text-muted">
          At least one of these portfolios is missing or names no sectors.
        </p>
      ) : (
        <>
          <p className="font-serif text-metric font-semibold">{formatWeight(sectorPercent)}</p>
          {sectors.length === 0 && <p className="text-muted">No sector name is in both files.</p>}
          <ul className="mt-3 grid gap-x-9 gap-y-3 tablet:grid-cols-2">
            {sectors.slice(0, SHOWN).map(({ key, name, firstPercent, secondPercent }) => (
              <li key={key}>
                <p className="font-semibold break-words">{name}</p>
                {[
                  { fund: one, percent: firstPercent },
                  { fund: other, percent: secondPercent },
                ].map(({ fund, percent }) => (
                  <div
                    key={fund.schemeCode}
                    className="grid grid-cols-[1fr_4rem] items-center gap-2 text-note"
                  >
                    <WeightBar percent={percent} longest={longest} slot={fund.slot} />
                    <span className="text-right">
                      <span className="sr-only">{fund.shortName} </span>
                      {formatWeight(percent)}
                    </span>
                  </div>
                ))}
              </li>
            ))}
          </ul>
          {sectors.length > 0 && (
            <p className="mt-3 flex flex-wrap gap-x-4 gap-y-1 text-note text-muted" aria-hidden>
              {[one, other].map(({ schemeCode, slot, shortName }) => (
                <span key={schemeCode} className="flex items-center gap-2">
                  <ColorMark slot={slot} /> {shortName}
                </span>
              ))}
            </p>
          )}
          {sectors.length > SHOWN && (
            <p className="mt-2 text-note text-muted">
              And {sectors.length - SHOWN} more, in the table of sectors below.
            </p>
          )}
          {namesDiffer && (
            <p className="mt-2 text-note text-muted">
              These fund houses name sectors in their own words. The same business can have two
              names, so the true figure can be higher.
            </p>
          )}
        </>
      )}
    </Card>
  );
}
