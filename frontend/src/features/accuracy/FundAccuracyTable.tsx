import { Link } from 'react-router';
import { Card } from '@/components/Card';
import { DataTable, type Column } from '@/components/DataTable';
import { Notice } from '@/components/Notice';
import { Pagination } from '@/components/Pagination';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { PLAN_LIST_SIZES, type ChangeParam } from '@/features/funds/use-plan-search';
import type { FundAccuracy } from './accuracy-data';
import { summaryColumns } from './summary-columns';
import { useFundAccuracies } from './use-accuracy';
import type { AccuracySearch } from './use-accuracy-search';

interface FundAccuracyTableProps {
  search: AccuracySearch;
  onChange: ChangeParam;
  linkTo: (schemeCode: string) => string;
}

/** Every fund with a result, by name. There is no order by error, which would reward luck. */
export function FundAccuracyTable({ search, onChange, linkTo }: FundAccuracyTableProps) {
  const { data, error, isPlaceholderData, refetch } = useFundAccuracies(search);
  const columns: Column<FundAccuracy>[] = [
    {
      id: 'fund',
      header: 'Fund',
      cell: ({ schemeCode, fundName, amcName }) => (
        <>
          <Link to={linkTo(schemeCode)} className="hover:underline">
            {fundName}
          </Link>
          <span className="block text-note font-medium text-muted">
            {amcName}, {schemeCode}
          </span>
        </>
      ),
    },
    ...summaryColumns,
  ];
  return (
    <section className="grid grid-cols-1 gap-3" aria-busy={isPlaceholderData}>
      <div>
        <h2 className="font-serif text-title font-semibold tracking-tight">By fund</h2>
        <p className="text-note text-muted">
          One Growth plan of each fund, sorted by name and not by error. Open a fund to see each
          day.
        </p>
      </div>
      {error && data && (
        <Notice tone="warning" live title="The list could not be refreshed">
          It may be out of date.
        </Notice>
      )}
      {data ? (
        <>
          <DataTable
            caption="Accuracy by fund"
            columns={columns}
            rows={data.funds}
            rowKey={({ schemeCode }) => schemeCode}
          />
          <Pagination
            page={search.page}
            size={search.size}
            total={data.total}
            sizes={PLAN_LIST_SIZES}
            onPageChange={(page) => onChange('page', String(page))}
            onSizeChange={(size) => onChange('size', String(size))}
          />
        </>
      ) : (
        <Card>
          {error ? (
            <ErrorState error={error} onRetry={() => void refetch()} />
          ) : (
            <LoadingState label="funds" rows={5} />
          )}
        </Card>
      )}
    </section>
  );
}
