import { DataTable, type Column } from '@/components/DataTable';
import { HeatValue } from '@/components/Heat';
import { ReturnValue } from '@/components/ReturnValue';
import { Est } from '@/features/indicative-nav/IndicativeNavValue';
import type { SectorMovement } from './overview-data';

/** Every sector that the funds with an estimate hold, the largest first. */
export function SectorTable({ sectors }: { sectors: readonly SectorMovement[] }) {
  const strongest = Math.max(
    0,
    ...sectors.map(({ averageWeightPercent }) => Number(averageWeightPercent)),
  );
  const columns: Column<SectorMovement>[] = [
    { id: 'name', header: 'Sector', cell: ({ name }) => name },
    {
      id: 'movement',
      header: 'Estimated movement',
      numeric: true,
      cell: ({ changePercent }) =>
        changePercent ? (
          <>
            <ReturnValue percent={changePercent} /> <Est />
          </>
        ) : (
          <span className="text-muted">Too few usable prices</span>
        ),
    },
    {
      id: 'weight',
      header: 'Average weight in a fund',
      numeric: true,
      cell: ({ averageWeightPercent }) => (
        <HeatValue percent={averageWeightPercent} strongest={strongest} />
      ),
    },
    { id: 'funds', header: 'Funds holding it', numeric: true, cell: ({ funds }) => funds },
  ];
  return (
    <DataTable
      caption="Estimated movement by sector"
      columns={columns}
      rows={sectors}
      rowKey={({ name }) => name}
    />
  );
}
