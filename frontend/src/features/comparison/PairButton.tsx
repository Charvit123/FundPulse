import clsx from 'clsx';
import { formatWeight } from '@/lib/format';
import { ColorMark } from './ColorMark';
import type { FundMark } from './describe-comparison';

interface PairButtonProps {
  one: FundMark;
  other: FundMark;
  /** Null when there is no percentage. */
  percent: string | null;
  isSelected: boolean;
  onSelect: () => void;
}

/** A pair of funds with its overlap as a bar. */
export function PairButton({ one, other, percent, isSelected, onSelect }: PairButtonProps) {
  return (
    <button
      type="button"
      aria-pressed={isSelected}
      onClick={onSelect}
      className={clsx(
        'w-full rounded-tile border-[1.5px] p-3.5 text-left transition-colors',
        isSelected ? 'border-action bg-chip/60' : 'border-line hover:bg-chip/60',
      )}
    >
      <span className="flex items-start justify-between gap-3">
        <span className="grid min-w-0 gap-1">
          {[one, other].map(({ schemeCode, slot, shortName }, index) => (
            <span key={schemeCode} className="flex items-center gap-2.5">
              <ColorMark slot={slot} />
              <span className="min-w-0 break-words">
                {index === 1 && <span className="sr-only">and </span>}
                {shortName}
              </span>
            </span>
          ))}
        </span>
        <span className={percent ? 'text-title font-semibold' : 'text-note text-muted'}>
          {percent ? formatWeight(percent) : 'Not available'}
        </span>
      </span>
      {/* From 0 to 100%, so that the bars show the share itself. */}
      <span className="mt-2.5 block h-2 rounded-full bg-track" aria-hidden>
        <span
          className="weight-bar block h-full rounded-full bg-action"
          style={{ width: `${Math.min(100, Number(percent ?? 0))}%` }}
        />
      </span>
    </button>
  );
}
