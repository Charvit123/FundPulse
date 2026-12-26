import type { ReactNode } from 'react';
import { Card } from '@/components/Card';
import { SelectField } from '@/components/Field';
import { planChoices, type ExplorerSearch } from './explorer-search';
import { toOptions } from './filter-options';
import { useAmcs, useCategories } from './use-funds';
import { ALL_CATEGORIES, type ChangeParam } from './use-plan-search';

interface PlanFiltersProps {
  search: ExplorerSearch;
  onChange: ChangeParam;
  /** Why the page shows only these plans. */
  children: ReactNode;
}

/** Category, AMC and plan, for pages that show one Growth plan of each fund. */
export function PlanFilters({ search, onChange, children }: PlanFiltersProps) {
  const categories = useCategories();
  const amcs = useAmcs();
  return (
    <Card>
      <div className="grid gap-3 tablet:grid-cols-3">
        <SelectField
          label="Category"
          hint={categories.isError ? 'The list could not be loaded' : undefined}
          value={search.category || ALL_CATEGORIES}
          onChange={(event) => onChange('category', event.target.value)}
          options={[
            ...toOptions(search.category, categories.data),
            { value: ALL_CATEGORIES, label: 'All categories' },
          ]}
        />
        <SelectField
          label="AMC"
          hint={amcs.isError ? 'The list could not be loaded' : undefined}
          value={search.amc}
          onChange={(event) => onChange('amc', event.target.value)}
          options={[{ value: '', label: 'All AMCs' }, ...toOptions(search.amc, amcs.data)]}
        />
        <SelectField
          label="Plan"
          value={search.plan}
          onChange={(event) => onChange('plan', event.target.value)}
          options={planChoices}
        />
      </div>
      <p className="mt-3 text-note text-muted">{children}</p>
    </Card>
  );
}
