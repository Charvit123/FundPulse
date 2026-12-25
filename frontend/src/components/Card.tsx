import clsx from 'clsx';
import type { ReactNode } from 'react';
import { EstimateDisclaimer } from './EstimateDisclaimer';

const frame = 'rounded-card border p-4.5 tablet:px-6 tablet:py-5.5';

interface CardProps {
  children: ReactNode;
  className?: string;
  /** Raises the card slightly under the pointer. Leave off for cards that hold a table. */
  lift?: boolean;
}

export function Card({ children, className, lift = false }: CardProps) {
  return (
    <section
      className={clsx(
        frame,
        'border-line bg-card shadow-card',
        lift &&
          'transition duration-350 ease-soft hover:shadow-lift motion-safe:hover:-translate-y-[3px]',
        className,
      )}
    >
      {children}
    </section>
  );
}

interface CardHeaderProps {
  title: string;
  /** Date, source or period of the data in the card. */
  description?: ReactNode;
  aside?: ReactNode;
}

export function CardHeader({ title, description, aside }: CardHeaderProps) {
  return (
    <div className="mb-3 flex flex-wrap items-start justify-between gap-x-3 gap-y-2">
      <div className="min-w-0">
        <h2 className="font-serif text-title font-semibold tracking-tight">{title}</h2>
        {description && <p className="text-note text-muted">{description}</p>}
      </div>
      {aside}
    </div>
  );
}

export type EstimateTone = 'current' | 'stale' | 'withheld';

interface EstimateCardProps {
  children: ReactNode;
  className?: string;
  tone?: EstimateTone;
}

/**
 * The green surface that marks an estimate. Nothing else may use it.
 * The disclaimer is built in, so an estimate can never appear without it.
 */
export function EstimateCard({ children, className, tone = 'current' }: EstimateCardProps) {
  return (
    <section
      data-surface={tone === 'current' ? 'estimate' : tone === 'stale' ? 'stale' : undefined}
      className={clsx(
        frame,
        'text-ink',
        tone === 'current' && 'estimate-surface border-estimate-line shadow-card',
        tone === 'stale' && 'stale-surface border-stale-line',
        tone === 'withheld' && 'border-2 border-dashed border-muted',
        className,
      )}
    >
      {children}
      <EstimateDisclaimer className="mt-3 text-muted" />
    </section>
  );
}
