import { useNavigate } from 'react-router';
import { TextField } from '@/components/Field';

interface FundSearchProps {
  /** Tells two search forms on one page apart for screen readers. */
  name?: string;
  className?: string;
  onSearch?: () => void;
}

/** Opens the explorer with `?q=`. Suggestions while typing come with the fund search API. */
export function FundSearch({ name = 'Funds', className, onSearch }: FundSearchProps) {
  const navigate = useNavigate();
  return (
    <form
      role="search"
      aria-label={name}
      className={className}
      onSubmit={(event) => {
        event.preventDefault();
        const text = new FormData(event.currentTarget).get('q');
        const query = typeof text === 'string' ? text.trim() : '';
        if (!query) return;
        void navigate({ pathname: '/funds', search: `?${new URLSearchParams({ q: query })}` });
        onSearch?.();
      }}
    >
      <TextField
        type="search"
        name="q"
        label="Search funds or AMCs"
        hideLabel
        placeholder="Search funds or AMCs"
        maxLength={100}
        autoComplete="off"
        enterKeyHint="search"
      />
    </form>
  );
}
