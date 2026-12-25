import clsx from 'clsx';
import { ChevronDown, CircleAlert, Search } from 'lucide-react';
import { useId, type ComponentProps, type ReactNode } from 'react';

interface FieldLook {
  label: string;
  /** Hides the label from view. It is still read by screen readers. */
  hideLabel?: boolean;
  hint?: string;
  error?: string;
}

const control =
  'min-h-11 w-full rounded-full border bg-card px-4 py-2 text-ink transition-colors disabled:opacity-55';

function FieldFrame({
  id,
  label,
  hideLabel,
  hint,
  error,
  className,
  children,
}: FieldLook & { id: string; className?: string; children: ReactNode }) {
  return (
    <div className={clsx('grid gap-1', className)}>
      <label htmlFor={id} className={hideLabel ? 'sr-only' : 'text-note font-semibold text-muted'}>
        {label}
      </label>
      {children}
      {hint && (
        <p id={`${id}-hint`} className="text-note text-muted">
          {hint}
        </p>
      )}
      {error && (
        <p
          id={`${id}-error`}
          className="flex items-center gap-1.5 text-note font-semibold text-loss"
        >
          <CircleAlert className="size-4 shrink-0" aria-hidden />
          {error}
        </p>
      )}
    </div>
  );
}

function describedBy(id: string, hint?: string, error?: string): string | undefined {
  return clsx(hint && `${id}-hint`, error && `${id}-error`) || undefined;
}

export function TextField({
  label,
  hideLabel,
  hint,
  error,
  className,
  type = 'text',
  ...rest
}: FieldLook & Omit<ComponentProps<'input'>, 'id'>) {
  const id = useId();
  const isSearch = type === 'search';
  return (
    <FieldFrame {...{ id, label, hideLabel, hint, error, className }}>
      <div className="relative">
        {isSearch && (
          <Search
            className="pointer-events-none absolute top-1/2 left-4 size-4 -translate-y-1/2 text-muted"
            aria-hidden
          />
        )}
        <input
          id={id}
          type={type}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy(id, hint, error)}
          className={clsx(control, error ? 'border-loss' : 'border-control', isSearch && 'pl-10')}
          {...rest}
        />
      </div>
    </FieldFrame>
  );
}

export interface SelectOption {
  value: string;
  label: string;
}

export function SelectField({
  label,
  hideLabel,
  hint,
  error,
  className,
  options,
  ...rest
}: FieldLook & { options: readonly SelectOption[] } & Omit<
    ComponentProps<'select'>,
    'id' | 'children'
  >) {
  const id = useId();
  return (
    <FieldFrame {...{ id, label, hideLabel, hint, error, className }}>
      <div className="relative">
        <select
          id={id}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy(id, hint, error)}
          className={clsx(
            control,
            'appearance-none pr-10',
            error ? 'border-loss' : 'border-control',
          )}
          {...rest}
        >
          {options.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </select>
        <ChevronDown
          className="pointer-events-none absolute top-1/2 right-4 size-4 -translate-y-1/2 text-muted"
          aria-hidden
        />
      </div>
    </FieldFrame>
  );
}
