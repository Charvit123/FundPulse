import { ChevronLeft, ChevronRight } from 'lucide-react';
import { Button } from './Button';
import { SelectField } from './Field';

interface PaginationProps {
  /** Counted from 1. */
  page: number;
  size: number;
  total: number;
  sizes: readonly number[];
  onPageChange: (page: number) => void;
  onSizeChange: (size: number) => void;
}

export function Pagination({
  page,
  size,
  total,
  sizes,
  onPageChange,
  onSizeChange,
}: PaginationProps) {
  const pages = Math.max(1, Math.ceil(total / size));
  return (
    <nav aria-label="Pages of the list" className="flex flex-wrap items-end justify-between gap-3">
      <SelectField
        label="Rows per page"
        value={size}
        onChange={(event) => onSizeChange(Number(event.target.value))}
        options={sizes.map((option) => ({ value: String(option), label: String(option) }))}
      />
      <div className="flex flex-wrap items-center gap-3">
        <span className="text-muted">
          Page {page} of {pages}
        </span>
        <Button
          variant="secondary"
          icon={ChevronLeft}
          disabled={page <= 1}
          onClick={() => onPageChange(page - 1)}
        >
          Previous
        </Button>
        <Button
          variant="secondary"
          icon={ChevronRight}
          disabled={page >= pages}
          onClick={() => onPageChange(page + 1)}
        >
          Next
        </Button>
      </div>
    </nav>
  );
}
