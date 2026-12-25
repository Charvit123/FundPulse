import { useId } from 'react';

export function Brand() {
  const gradient = useId();
  return (
    <span className="flex items-center gap-2.5 text-title font-extrabold tracking-tight">
      <svg viewBox="0 0 32 32" className="size-8" aria-hidden>
        <defs>
          <linearGradient id={gradient} x2="1" y2="1">
            <stop stopColor="var(--fp-brand-from)" />
            <stop offset="1" stopColor="var(--fp-brand-to)" />
          </linearGradient>
        </defs>
        <rect width="32" height="32" rx="10" fill={`url(#${gradient})`} />
        <path
          d="M6 17h4l3-8 5 15 3-7h5"
          fill="none"
          stroke="#fff"
          strokeWidth="2.6"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
      FundPulse
    </span>
  );
}
