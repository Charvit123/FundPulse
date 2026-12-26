import type { Column } from '@/components/DataTable';
import { formatWeight } from '@/lib/format';
import type { WeightChange } from './changes-data';
import { changeNames, type Days } from './describe-changes';
import { PointChange } from './PointChange';

/**
 * The weight on both days and the difference.
 * @param longest the largest difference of the table, up or down, which fills half of a bar
 */
export function weightColumns(
  days: Days,
  longest: number,
  sortable = false,
): Column<WeightChange>[] {
  return [
    {
      id: 'earlier',
      header: days.earlier,
      numeric: true,
      sortable,
      cell: ({ earlierPercent, change }) => weight(earlierPercent, change === 'NEW'),
    },
    {
      id: 'later',
      header: days.later,
      numeric: true,
      sortable,
      cell: ({ laterPercent, change }) => weight(laterPercent, change === 'REMOVED'),
    },
    {
      id: 'points',
      header: 'Difference',
      numeric: true,
      sortable,
      cell: ({ points, change }) => {
        if (points !== null) return <PointChange points={points} longest={longest} />;
        if (change === 'NEW' || change === 'REMOVED') return quiet(changeNames[change]);
        return null;
      },
    },
  ];
}

const quiet = (text: string) => <span className="text-note text-muted">{text}</span>;

const weight = (percent: string | null, isAbsent: boolean) =>
  percent ? formatWeight(percent) : quiet(isAbsent ? 'Not listed' : 'Weight not given');
