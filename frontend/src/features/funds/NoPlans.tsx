import { Button } from '@/components/Button';
import { EmptyState, UnavailableState } from '@/components/PanelState';
import type { ExplorerSearch } from './explorer-search';
import type { ChangeParam } from './use-plan-search';

interface NoPlansProps {
  search: ExplorerSearch;
  total: number;
  onChange: ChangeParam;
  /** What would be here if FundPulse had a list of funds. */
  whenNoData: string;
}

/** Says why a page of the plan list is empty. */
export function NoPlans({ search, total, onChange, whenNoData }: NoPlansProps) {
  if (total > 0) {
    return (
      <EmptyState
        title="This page of the list does not exist"
        action={
          <Button variant="secondary" onClick={() => onChange('page', '')}>
            Go to the first page
          </Button>
        }
      />
    );
  }
  if (search.category || search.amc) {
    return (
      <EmptyState
        title="No Growth plans match these filters"
        description="Choose another category, AMC or plan."
      />
    );
  }
  return <UnavailableState title="No fund data is available yet" description={whenNoData} />;
}
