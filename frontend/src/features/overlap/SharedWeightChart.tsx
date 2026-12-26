import clsx from 'clsx';
import type { CSSProperties } from 'react';
import { ColorMark } from '@/features/comparison/ColorMark';
import type { FundMark } from '@/features/comparison/describe-comparison';
import { formatWeight } from '@/lib/format';
import { bandsOf, type Band } from './bands';
import type { SharedWeight } from './overlap-data';

interface SharedWeightChartProps {
  stocks: readonly SharedWeight[];
  one: FundMark;
  other: FundMark;
}

/** A band for each shared stock, as thick on each side as its weight in that fund. */
export function SharedWeightChart({ stocks, one, other }: SharedWeightChartProps) {
  return (
    <figure
      className="mt-5"
      aria-label="Weight of each shared stock in both funds, the largest shared weight first"
    >
      <div
        className="mb-2 flex items-end justify-between gap-6 text-note font-semibold tablet:grid tablet:grid-cols-[minmax(0,4fr)_0.75rem_minmax(0,5fr)_0.75rem_minmax(0,3fr)] tablet:gap-0"
        aria-hidden
      >
        <FundName fund={one} className="tablet:items-end tablet:text-right" />
        <span className="col-span-3 max-tablet:hidden" />
        <FundName fund={other} className="max-tablet:items-end max-tablet:text-right" />
      </div>
      <ul className="grid gap-1.5">
        {bandsOf(stocks).map((band, row) => (
          <BandRow key={band.key} band={band} row={row} one={one} other={other} />
        ))}
      </ul>
    </figure>
  );
}

const columns =
  'grid grid-cols-[minmax(0,5fr)_0.75rem_minmax(2rem,5fr)_0.75rem_minmax(4rem,3fr)] gap-x-0 tablet:grid-cols-[minmax(0,4fr)_0.75rem_minmax(0,5fr)_0.75rem_minmax(0,3fr)]';

function FundName({ fund, className }: { fund: FundMark; className: string }) {
  return (
    <span className={clsx('flex min-w-0 flex-col gap-1 px-2.5', className)}>
      <ColorMark slot={fund.slot} />
      <span className="max-w-full break-words">{fund.shortName}</span>
    </span>
  );
}

interface BandRowProps {
  band: Band;
  row: number;
  one: FundMark;
  other: FundMark;
}

function BandRow({ band, row, one, other }: BandRowProps) {
  const { name, color, firstPercent, secondPercent, left, right } = band;
  const height = Math.max(left, right);
  const top = (side: number) => (height - side) / 2;
  return (
    <li className={clsx(columns, 'group items-center')} style={{ '--row': row } as CSSProperties}>
      <span className="min-w-0 px-2.5 text-right break-words">
        {name} <b className="whitespace-nowrap">{formatWeight(firstPercent)}</b>
        <span className="sr-only"> of {one.shortName}, </span>
      </span>
      <Bar height={left} color={color} />
      <svg
        className="band block w-full opacity-30 transition-opacity group-hover:opacity-55"
        height={height}
        viewBox={`0 0 100 ${height}`}
        preserveAspectRatio="none"
        aria-hidden
      >
        <path
          fill={color}
          d={`M0 ${top(left)} C50 ${top(left)} 50 ${top(right)} 100 ${top(right)}
            V${top(right) + right} C50 ${top(right) + right} 50 ${top(left) + left} 0 ${top(left) + left} Z`}
        />
      </svg>
      <Bar height={right} color={color} />
      <span className="px-2.5">
        <b>{formatWeight(secondPercent)}</b>
        <span className="sr-only"> of {other.shortName}</span>
      </span>
    </li>
  );
}

const Bar = ({ height, color }: { height: number; color: string }) => (
  <span className="rounded-[4px]" style={{ height, background: color }} aria-hidden />
);
