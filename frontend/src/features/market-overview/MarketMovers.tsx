import { useSearchParams } from 'react-router';
import { Card } from '@/components/Card';
import { SelectField } from '@/components/Field';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { MoverList } from './MoverList';
import type { MarketEstimates } from './overview-data';
import { useCategoryMovers } from './use-market-overview';

interface MarketMoversProps {
  estimates: MarketEstimates;
  categories: readonly { code: string; name: string }[];
}

/** Up to ten rises and falls. A category in the address narrows them down. */
export function MarketMovers({ estimates, categories }: MarketMoversProps) {
  const [params, setParams] = useSearchParams();
  const chosen = params.get('category') ?? '';
  const category = categories.some(({ code }) => code === chosen) ? chosen : '';
  const narrowed = useCategoryMovers(category, estimates.basis.valuationAt);
  const movers = category ? narrowed.data : estimates;
  const valuationAt = (category && narrowed.data?.valuationAt) || estimates.basis.valuationAt;
  return (
    <div className="grid grid-cols-1 gap-4.5">
      <SelectField
        className="max-w-sm"
        label="Category"
        value={category}
        onChange={({ target }) => {
          const next = new URLSearchParams(params);
          if (target.value) next.set('category', target.value);
          else next.delete('category');
          setParams(next, { preventScrollReset: true });
        }}
        options={[
          { value: '', label: 'All categories with estimates' },
          ...categories.map(({ code, name }) => ({ value: code, label: name })),
        ]}
      />
      {movers ? (
        category && narrowed.data?.funds === 0 ? (
          <Card>
            <p role="status">No fund of this category has an estimate.</p>
          </Card>
        ) : (
          <div className="grid grid-cols-1 items-start gap-4.5 desktop:grid-cols-2">
            <MoverList kind="rises" movers={movers.rises} valuationAt={valuationAt} detailed />
            <MoverList kind="falls" movers={movers.falls} valuationAt={valuationAt} detailed />
          </div>
        )
      ) : (
        <Card>
          {narrowed.error ? (
            <ErrorState error={narrowed.error} onRetry={() => void narrowed.refetch()} />
          ) : (
            <LoadingState label="movers of the category" rows={6} />
          )}
        </Card>
      )}
    </div>
  );
}
