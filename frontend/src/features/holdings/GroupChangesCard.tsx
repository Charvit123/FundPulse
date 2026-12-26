import { useState } from 'react';
import { Button } from '@/components/Button';
import { DataTable, type Column } from '@/components/DataTable';
import type { WeightChange } from './changes-data';
import { longestChange, type Days } from './describe-changes';
import { weightColumns } from './weight-columns';

const SHOWN = 10;

type Row = WeightChange & { label: string };

interface GroupChangesCardProps {
  title: string;
  description: string;
  days: Days;
  /** Largest first. */
  rows: readonly Row[];
}

/** Weights of sectors or asset types on both days. */
export function GroupChangesCard({ title, description, days, rows }: GroupChangesCardProps) {
  const [showsAll, setShowsAll] = useState(false);
  const columns: Column<Row>[] = [
    { id: 'name', header: title, cell: ({ label }) => label },
    ...weightColumns(days, longestChange(rows)),
  ];
  return (
    <section className="grid grid-cols-1 gap-3">
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">{title}</h2>
        <p className="text-note text-muted">{description}</p>
      </div>
      <DataTable
        caption={`Changes by ${title.toLowerCase()}`}
        columns={columns}
        rows={showsAll ? rows : rows.slice(0, SHOWN)}
        rowKey={({ label }) => label}
      />
      {rows.length > SHOWN && (
        <Button
          variant="quiet"
          className="justify-self-start"
          onClick={() => setShowsAll(!showsAll)}
        >
          {showsAll ? `Show the ${SHOWN} largest` : `Show all ${rows.length}`}
        </Button>
      )}
    </section>
  );
}
