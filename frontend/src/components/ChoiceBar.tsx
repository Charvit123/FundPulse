import clsx from 'clsx';

interface ChoiceBarProps<T extends string> {
  /** Names the group for screen readers. */
  label: string;
  choices: readonly { value: T; label: string }[];
  value: T;
  onChange: (value: T) => void;
}

/** A row of buttons of which one is on, for example to choose a period. */
export function ChoiceBar<T extends string>({
  label,
  choices,
  value,
  onChange,
}: ChoiceBarProps<T>) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-1 rounded-tile bg-chip p-1">
      {choices.map((choice) => (
        <button
          key={choice.value}
          type="button"
          aria-pressed={choice.value === value}
          onClick={() => onChange(choice.value)}
          className={clsx(
            'min-h-11 min-w-11 rounded-item px-3 text-note font-semibold transition-colors tablet:min-h-9',
            choice.value === value ? 'bg-action text-on-action' : 'text-muted hover:text-ink',
          )}
        >
          {choice.label}
        </button>
      ))}
    </div>
  );
}
