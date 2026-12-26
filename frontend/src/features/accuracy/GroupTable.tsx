import { DataTable, type Column } from '@/components/DataTable';
import type { AccuracyGroup } from './accuracy-data';
import { groupTexts } from './describe-accuracy';
import { summaryColumns } from './summary-columns';

const columns: Column<AccuracyGroup>[] = [
  { id: 'group', header: 'Condition', cell: ({ group }) => groupTexts[group] },
  // Every comparison in a group was made, so its coverage and age are known.
  ...summaryColumns,
];

/** Whether missing prices or an old portfolio went with larger errors. */
export function GroupTable({ groups }: { groups: readonly AccuracyGroup[] }) {
  const used = groups.filter(({ summary }) => summary.comparisons > 0);
  if (used.length === 0) return null;
  return (
    <section className="grid grid-cols-1 gap-3">
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">
          Error by coverage and age of the portfolio
        </h2>
        <p className="max-w-[92ch] text-note text-muted">
          Each comparison is counted once by coverage and once by age. A difference between rows can
          also come from different days or funds.
        </p>
      </div>
      <DataTable
        caption="Error by coverage and age of the portfolio"
        columns={columns}
        rows={used}
        rowKey={({ group }) => group}
      />
    </section>
  );
}
