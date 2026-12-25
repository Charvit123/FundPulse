import clsx from 'clsx';

/** Grey placeholder shapes in the final layout. They never contain example numbers. */
export function Skeleton({ className = 'h-4' }: { className?: string }) {
  return <div className={clsx('skeleton rounded-item bg-track', className)} />;
}

interface LoadingStateProps {
  /** What is loading, such as "fund list". Read by screen readers. */
  label: string;
  rows?: number;
}

const widths = ['w-2/3', 'w-full', 'w-11/12', 'w-1/2'];

export function LoadingState({ label, rows = 4 }: LoadingStateProps) {
  return (
    <div role="status">
      <span className="sr-only">Loading {label}</span>
      <div className="loading-delay grid gap-3" aria-hidden>
        {Array.from({ length: rows }, (_, row) => (
          <Skeleton key={row} className={clsx('h-4', widths[row % widths.length])} />
        ))}
      </div>
    </div>
  );
}
