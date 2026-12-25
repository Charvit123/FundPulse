/* eslint-disable jsx-a11y/no-redundant-roles, jsx-a11y/no-interactive-element-to-noninteractive-role --
   Browsers drop table semantics when rows are laid out as cards, so the roles are written out. */
import clsx from 'clsx';
import { ArrowDown, ArrowUp, ArrowUpDown } from 'lucide-react';
import { useEffect, useRef, useState, type ReactNode, type RefObject } from 'react';
import type { SortDirection } from '@/lib/sort-rows';
import { SelectField } from './Field';

export interface Column<Row> {
  id: string;
  header: string;
  /** Returning null shows "Not available". A missing value is never blank or zero. */
  cell: (row: Row) => ReactNode;
  /** Numbers are aligned to the right. */
  numeric?: boolean;
  sortable?: boolean;
}

export interface TableSort {
  columnId: string;
  direction: SortDirection;
}

interface DataTableProps<Row> {
  /** Names the table for screen readers. */
  caption: string;
  /** The first column names the row. */
  columns: readonly Column<Row>[];
  rows: readonly Row[];
  rowKey: (row: Row) => string;
  /** The caller sorts the rows, here or on the server, and usually keeps this in the URL. */
  sort?: TableSort;
  onSortChange?: (sort: TableSort) => void;
}

const firstDirection = (numeric?: boolean): SortDirection => (numeric ? 'descending' : 'ascending');

const directionWords = (numeric: boolean | undefined, direction: SortDirection): string => {
  if (numeric) return direction === 'descending' ? 'high to low' : 'low to high';
  return direction === 'ascending' ? 'A to Z' : 'Z to A';
};

/** True when the content is wider than its box, so that only then the box becomes a tab stop. */
function useScrollsSideways(ref: RefObject<HTMLElement | null>): boolean {
  const [scrolls, setScrolls] = useState(false);
  useEffect(() => {
    const element = ref.current;
    if (!element) return;
    const observer = new ResizeObserver(() =>
      setScrolls(element.scrollWidth > element.clientWidth + 1),
    );
    observer.observe(element);
    return () => observer.disconnect();
  }, [ref]);
  return scrolls;
}

/** A table on wide screens, and one card per row on phones. */
export function DataTable<Row>({
  caption,
  columns,
  rows,
  rowKey,
  sort,
  onSortChange,
}: DataTableProps<Row>) {
  const region = useRef<HTMLDivElement>(null);
  const scrolls = useScrollsSideways(region);
  const sortable = onSortChange ? columns.filter((column) => column.sortable) : [];

  const toggle = (column: Column<Row>) => {
    const isActive = sort?.columnId === column.id;
    const opposite = sort?.direction === 'ascending' ? 'descending' : 'ascending';
    onSortChange?.({
      columnId: column.id,
      direction: isActive ? opposite : firstDirection(column.numeric),
    });
  };

  return (
    <div className="rounded-card border border-line bg-card shadow-card">
      {sortable.length > 0 && (
        <SelectField
          className="p-4.5 pb-0 tablet:hidden"
          label="Sort by"
          value={sort ? `${sort.columnId}:${sort.direction}` : ''}
          onChange={(event) => {
            const [columnId = '', direction] = event.target.value.split(':');
            onSortChange?.({ columnId, direction: direction as SortDirection });
          }}
          options={[
            ...(sort ? [] : [{ value: '', label: 'Original order' }]),
            ...sortable.flatMap((column) =>
              (['ascending', 'descending'] as const).map((direction) => ({
                value: `${column.id}:${direction}`,
                label: `${column.header}, ${directionWords(column.numeric, direction)}`,
              })),
            ),
          ]}
        />
      )}
      <div
        ref={region}
        className="overflow-x-auto rounded-card desktop:overflow-visible"
        {...(scrolls && { role: 'region', 'aria-label': caption, tabIndex: 0 })}
      >
        <table role="table" className="w-full border-collapse max-tablet:block">
          <caption className="sr-only">{caption}</caption>
          <thead role="rowgroup" className="max-tablet:sr-only">
            <tr role="row">
              {columns.map((column) => (
                <HeaderCell
                  key={column.id}
                  column={column}
                  sort={sort?.columnId === column.id ? sort.direction : undefined}
                  onToggle={column.sortable && onSortChange ? () => toggle(column) : undefined}
                />
              ))}
            </tr>
          </thead>
          <tbody role="rowgroup" className="max-tablet:block">
            {rows.map((row) => (
              <tr
                role="row"
                key={rowKey(row)}
                className="border-t border-line transition-colors hover:bg-chip/60 max-tablet:grid max-tablet:grid-cols-2 max-tablet:gap-x-3.5 max-tablet:gap-y-2.5 max-tablet:p-4.5 max-tablet:first:border-t-0"
              >
                {columns.map((column, index) => (
                  <BodyCell key={column.id} column={column} row={row} isRowHeader={index === 0} />
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function HeaderCell<Row>({
  column,
  sort,
  onToggle,
}: {
  column: Column<Row>;
  sort?: SortDirection;
  onToggle?: () => void;
}) {
  const Arrow = sort === 'ascending' ? ArrowUp : sort === 'descending' ? ArrowDown : ArrowUpDown;
  return (
    <th
      role="columnheader"
      scope="col"
      aria-sort={sort}
      className={clsx(
        'bg-card px-3.5 py-3 text-note font-semibold text-muted first:rounded-tl-card first:pl-6 last:rounded-tr-card last:pr-6 desktop:sticky desktop:top-(--shell-top) desktop:z-1',
        column.numeric ? 'text-right' : 'text-left',
      )}
    >
      {onToggle ? (
        <button
          type="button"
          onClick={onToggle}
          className={clsx(
            'rounded inline-flex min-h-6 items-center gap-1 hover:text-ink',
            sort && 'text-ink',
          )}
        >
          {column.header}
          <Arrow className={clsx('size-3.5 shrink-0', !sort && 'opacity-50')} aria-hidden />
        </button>
      ) : (
        column.header
      )}
    </th>
  );
}

function BodyCell<Row>({
  column,
  row,
  isRowHeader,
}: {
  column: Column<Row>;
  row: Row;
  isRowHeader: boolean;
}) {
  const value = column.cell(row);
  const content = value ?? <span className="text-muted">Not available</span>;
  if (isRowHeader) {
    return (
      <th
        role="rowheader"
        scope="row"
        className="py-3 pr-3.5 pl-6 text-left font-semibold max-tablet:col-span-2 max-tablet:p-0"
      >
        {content}
      </th>
    );
  }
  return (
    <td
      role="cell"
      className={clsx(
        'px-3.5 py-3 last:pr-6 max-tablet:p-0 max-tablet:text-left max-tablet:last:pr-0',
        column.numeric && 'text-right',
      )}
    >
      <span className="block text-note text-muted tablet:hidden" aria-hidden>
        {column.header}
      </span>
      {content}
    </td>
  );
}
