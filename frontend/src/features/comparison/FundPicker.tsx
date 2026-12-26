import { Plus, X } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { TextField } from '@/components/Field';
import { ErrorState } from '@/components/PanelState';
import { LoadingState } from '@/components/Skeleton';
import { describePlan } from '@/features/funds/describe-fund';
import { noFilters, type ExplorerSearch } from '@/features/funds/explorer-search';
import { useFunds } from '@/features/funds/use-funds';
import { ColorMark } from './ColorMark';
import {
  addFund,
  codesOf,
  MAX_FUNDS,
  MIN_FUNDS,
  removeFund,
  type Slots,
} from './comparison-search';

const RESULTS = 25;

interface FundPickerProps {
  slots: Slots;
  /** Names by scheme code. A code without one is shown as it is. */
  names: ReadonlyMap<string, string>;
  onChange: (slots: Slots) => void;
}

/** The chosen funds, and a search to add more. The choice is only in the address and is not saved anywhere. */
export function FundPicker({ slots, names, onChange }: FundPickerProps) {
  const codes = codesOf(slots);
  const [opened, setOpened] = useState(false);
  const isFull = codes.length >= MAX_FUNDS;
  const isOpen = !isFull && (opened || codes.length < MIN_FUNDS);

  return (
    <div className="grid grid-cols-1 gap-3">
      <div className="flex flex-wrap items-center gap-2.5">
        {codes.length > 0 && (
          <ul aria-label="Funds to compare" className="contents">
            {slots.map(
              (code, slot) =>
                code && (
                  <li
                    key={code}
                    className="flex min-h-11 max-w-full items-center gap-2.5 rounded-full border border-control bg-card pl-4"
                  >
                    <ColorMark slot={slot} />
                    <span className="min-w-0 py-1.5 font-semibold break-words">
                      {names.get(code) ?? code}
                    </span>
                    <button
                      type="button"
                      aria-label={`Remove ${names.get(code) ?? code}`}
                      onClick={() => onChange(removeFund(slots, code))}
                      className="grid size-11 shrink-0 place-items-center rounded-full text-muted transition-colors hover:text-ink"
                    >
                      <X className="size-4.5" aria-hidden />
                    </button>
                  </li>
                ),
            )}
          </ul>
        )}
        {isFull ? (
          <p className="text-note text-muted">
            You can compare up to {MAX_FUNDS} funds. Remove one to add another.
          </p>
        ) : (
          codes.length >= MIN_FUNDS && (
            <Button
              variant="secondary"
              icon={isOpen ? undefined : Plus}
              aria-expanded={isOpen}
              onClick={() => setOpened(!isOpen)}
            >
              {isOpen ? 'Close the search' : 'Add a fund'}
            </Button>
          )
        )}
      </div>
      {isOpen && <FundFinder slots={slots} onChange={onChange} focuses={opened} />}
    </div>
  );
}

interface FundFinderProps {
  slots: Slots;
  onChange: (slots: Slots) => void;
  /** Moves focus to the search, for when the reader has asked for it. */
  focuses: boolean;
}

function FundFinder({ slots, onChange, focuses }: FundFinderProps) {
  const form = useRef<HTMLFormElement>(null);
  const [query, setQuery] = useState('');
  useEffect(() => {
    if (focuses) form.current?.querySelector('input')?.focus();
  }, [focuses]);

  return (
    <Card>
      <form
        ref={form}
        role="search"
        aria-label="Add a fund"
        className="flex flex-wrap items-end gap-3"
        onSubmit={(event) => {
          event.preventDefault();
          const text = new FormData(event.currentTarget).get('q');
          setQuery(typeof text === 'string' ? text.trim() : '');
        }}
      >
        <TextField
          className="min-w-0 flex-1 basis-60"
          type="search"
          name="q"
          label="Find a fund by name, AMC, scheme code or ISIN"
          maxLength={100}
          autoComplete="off"
          enterKeyHint="search"
        />
        <Button type="submit">Search</Button>
      </form>
      {query && <Results query={query} slots={slots} onChange={onChange} />}
    </Card>
  );
}

function Results({ query, slots, onChange }: Omit<FundFinderProps, 'focuses'> & { query: string }) {
  const search: ExplorerSearch = {
    ...noFilters,
    q: query,
    sort: 'name',
    direction: 'ascending',
    page: 1,
    size: RESULTS,
  };
  const { data, error, isPlaceholderData, refetch } = useFunds(search);
  if (!data || isPlaceholderData) {
    return (
      <div className="mt-4">
        {error ? (
          <ErrorState error={error} onRetry={() => void refetch()} />
        ) : (
          <LoadingState label="funds" rows={3} />
        )}
      </div>
    );
  }
  return (
    <div className="mt-4 grid gap-3">
      <p role="status" className="text-note text-muted">
        {data.total === 0
          ? 'No funds match. Check the spelling. A scheme code or ISIN must be complete.'
          : data.total > data.funds.length
            ? `The first ${data.funds.length} of ${data.total} funds. Add a word to find others.`
            : `${data.total === 1 ? '1 fund' : `${data.total} funds`} found. Choose a plan to add it.`}
      </p>
      {data.funds.length > 0 && (
        <ul className="max-h-96 overflow-y-auto" aria-label="Funds found">
          {data.funds.map((fund) => (
            <li
              key={fund.plans.map(({ schemeCode }) => schemeCode).join()}
              className="border-t border-line py-3 first:border-t-0"
            >
              <p className="font-semibold">{fund.name}</p>
              <p className="text-note text-muted">
                {[fund.amcName, fund.categoryName].filter(Boolean).join(' · ')}
              </p>
              <ul className="mt-2 flex flex-wrap gap-2">
                {fund.plans.map((plan) => {
                  const isChosen = slots.includes(plan.schemeCode);
                  return (
                    <li key={plan.schemeCode}>
                      <button
                        type="button"
                        disabled={isChosen}
                        onClick={() => onChange(addFund(slots, plan.schemeCode))}
                        className="inline-flex min-h-11 flex-wrap items-center gap-x-2 rounded-tile bg-chip px-4 py-1.5 text-left transition-colors enabled:hover:text-muted"
                      >
                        <span className="sr-only">
                          {isChosen ? 'Already added:' : 'Add'} {fund.name},
                        </span>
                        <span className="font-semibold">{describePlan(plan)}</span>
                        <span className="text-note">{isChosen ? 'Added' : plan.schemeCode}</span>
                      </button>
                    </li>
                  );
                })}
              </ul>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
