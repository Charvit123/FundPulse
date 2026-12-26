import { useState } from 'react';
import { Button } from '@/components/Button';
import { SelectField, TextField, type SelectOption } from '@/components/Field';
import {
  hasFilters,
  noFilters,
  optionChoices,
  planChoices,
  statusChoices,
  type ExplorerFilters as Filters,
} from './explorer-search';
import type { FilterChoice } from './fund-data';
import { useAmcs, useCategories } from './use-funds';

interface ExplorerFiltersProps {
  filters: Filters;
  onChange: (change: Partial<Filters>) => void;
}

/** Lists apply at once. Text applies with Enter or the button. */
export function ExplorerFilters({ filters, onChange }: ExplorerFiltersProps) {
  const amcs = useAmcs();
  const categories = useCategories();

  // The header search and the Back button also change the text, and then the field must follow.
  const [text, setText] = useState(filters.q);
  const [applied, setApplied] = useState(filters.q);
  if (applied !== filters.q) {
    setApplied(filters.q);
    setText(filters.q);
  }

  const select = (
    name: Exclude<keyof Filters, 'q'>,
    label: string,
    all: string,
    options: readonly SelectOption[],
    hint?: string,
  ) => (
    <SelectField
      label={label}
      hint={hint}
      value={filters[name]}
      onChange={(event) => onChange({ [name]: event.target.value })}
      options={[{ value: '', label: all }, ...options]}
    />
  );

  return (
    <div className="grid gap-3.5">
      <form
        role="search"
        aria-label="Fund list"
        className="flex flex-wrap items-end gap-3"
        onSubmit={(event) => {
          event.preventDefault();
          onChange({ q: text.trim() });
        }}
      >
        <TextField
          className="min-w-0 flex-1 basis-60"
          type="search"
          label="Fund name, AMC, scheme code or ISIN"
          value={text}
          onChange={(event) => setText(event.target.value)}
          maxLength={100}
          autoComplete="off"
          enterKeyHint="search"
        />
        <Button type="submit">Search</Button>
      </form>
      <div className="grid grid-cols-2 gap-3 tablet:grid-cols-3 desktop:grid-cols-5">
        {select(
          'category',
          'Category',
          'All categories',
          toOptions(filters.category, categories.data),
          categories.isError ? 'The list could not be loaded' : undefined,
        )}
        {select(
          'amc',
          'AMC',
          'All AMCs',
          toOptions(filters.amc, amcs.data),
          amcs.isError ? 'The list could not be loaded' : undefined,
        )}
        {select('plan', 'Plan', 'All plans', planChoices)}
        {select('option', 'Option', 'All options', optionChoices)}
        {select('status', 'Status', 'Any status', statusChoices)}
      </div>
      {hasFilters(filters) && (
        <Button
          variant="quiet"
          className="justify-self-start"
          onClick={() => {
            setText('');
            onChange(noFilters);
          }}
        >
          Clear all filters
        </Button>
      )}
    </div>
  );
}

/** A code from the address stays selected even when the list does not have it. */
function toOptions(selected: string, choices: readonly FilterChoice[] = []): SelectOption[] {
  const options = choices.map(({ code, name, group }) => ({
    value: code,
    label: group ? `${group}: ${name}` : name,
  }));
  const isListed = !selected || choices.some(({ code }) => code === selected);
  return isListed ? options : [{ value: selected, label: selected }, ...options];
}
