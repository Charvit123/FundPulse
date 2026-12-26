import clsx from 'clsx';
import { TrendingDown, TrendingUp } from 'lucide-react';
import type { CSSProperties } from 'react';
import { Link } from 'react-router';
import { Badge } from '@/components/Badge';
import { Card, CardHeader } from '@/components/Card';
import { ReturnValue } from '@/components/ReturnValue';
import { estimatePath } from '@/features/funds/describe-fund';
import { Est } from '@/features/indicative-nav/IndicativeNavValue';
import { formatCoverage, formatDay } from '@/lib/format';
import { estimatedAt } from './describe-overview';
import type { Mover } from './overview-data';
import { Sparkline } from './Sparkline';

interface MoverListProps {
  kind: 'rises' | 'falls';
  movers: readonly Mover[];
  /** Prices behind the estimates go up to this time. */
  valuationAt: Date;
  /** Adds the fund house, category and portfolio date. */
  detailed?: boolean;
}

/** The funds with the largest estimated movement in one direction. Never a recommendation. */
export function MoverList({ kind, movers, valuationAt, detailed = false }: MoverListProps) {
  const isRise = kind === 'rises';
  const title = isRise ? 'Largest estimated rises' : 'Largest estimated falls';
  const Icon = isRise ? TrendingUp : TrendingDown;
  return (
    <Card>
      <CardHeader
        title={title}
        description={`At ${estimatedAt({ valuationAt })}`}
        aside={
          <span
            className={clsx(
              'grid size-8 place-items-center rounded-item bg-chip',
              isRise ? 'text-gain' : 'text-loss',
            )}
          >
            <Icon className="size-4.5" aria-hidden />
          </span>
        }
      />
      {movers.length === 0 ? (
        <p className="text-muted">
          {isRise ? 'No fund is estimated to be up.' : 'No fund is estimated to be down.'}
        </p>
      ) : (
        <ol aria-label={title}>
          {movers.map((mover) => (
            <MoverRow key={mover.schemeCode} mover={mover} detailed={detailed} />
          ))}
        </ol>
      )}
    </Card>
  );
}

function MoverRow({ mover, detailed }: { mover: Mover; detailed: boolean }) {
  return (
    <li className="flex items-center gap-3 border-t border-line py-3 first:border-t-0">
      <span
        className="letter-tile grid size-10 shrink-0 place-items-center rounded-item font-serif text-title font-semibold max-tablet:hidden"
        style={{ '--tile': `var(--fp-band-${tileOf(mover.amcName)})` } as CSSProperties}
        aria-hidden
      >
        {mover.name[0]}
      </span>
      <div className="min-w-0 flex-1">
        <Link
          to={estimatePath(mover.schemeCode)}
          className="font-semibold break-words hover:underline"
        >
          {mover.name}
        </Link>
        {detailed && (
          <p className="text-note text-muted">
            {mover.amcName}, {mover.categoryName}
          </p>
        )}
        <p className="text-note text-muted">
          Coverage {formatCoverage(mover.coveragePercent)}
          {detailed && `, portfolio of ${formatDay(mover.portfolioDate)}`}
        </p>
        {detailed && !mover.complete && <Badge tone="warning">Partial coverage</Badge>}
      </div>
      <span
        className={clsx(
          'max-tablet:hidden',
          mover.changePercent.startsWith('-') ? 'text-loss' : 'text-gain',
        )}
      >
        <Sparkline course={mover.course} />
      </span>
      <p className="shrink-0 text-right whitespace-nowrap">
        <ReturnValue percent={mover.changePercent} className="text-movement" /> <Est />
      </p>
    </li>
  );
}

/** The same colour for all funds of a fund house. */
const tileOf = (name: string) =>
  ([...name].reduce((sum, letter) => sum + letter.codePointAt(0)!, 0) % 5) + 1;
