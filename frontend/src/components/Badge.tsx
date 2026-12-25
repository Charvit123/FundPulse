import clsx from 'clsx';
import {
  Ban,
  CircleCheck,
  CircleDashed,
  CircleSlash,
  Clock,
  TriangleAlert,
  type LucideIcon,
} from 'lucide-react';
import type { ReactNode } from 'react';

export type BadgeTone = 'quiet' | 'outline' | 'warning' | 'gold';

interface BadgeProps {
  children: ReactNode;
  tone?: BadgeTone;
  icon?: LucideIcon;
}

const tones: Record<BadgeTone, string> = {
  quiet: 'bg-chip text-muted',
  outline: 'border-[1.5px] border-current',
  warning: 'bg-warning-surface text-warning',
  gold: 'bg-gold text-on-gold',
};

export function Badge({ children, tone = 'quiet', icon: Icon }: BadgeProps) {
  return (
    <span
      className={clsx(
        'inline-flex shrink-0 items-center gap-1.5 rounded-full px-2.5 py-1 text-note font-semibold whitespace-nowrap',
        tones[tone],
      )}
    >
      {Icon && <Icon className="size-3.5 shrink-0" aria-hidden />}
      {children}
    </span>
  );
}

export type DataStatus = 'CURRENT' | 'DELAYED' | 'PARTIAL' | 'STALE' | 'WITHHELD' | 'UNAVAILABLE';

const statuses: Record<DataStatus, { label: string; tone: BadgeTone; icon: LucideIcon }> = {
  CURRENT: { label: 'Up to date', tone: 'quiet', icon: CircleCheck },
  DELAYED: { label: 'Delayed', tone: 'quiet', icon: Clock },
  PARTIAL: { label: 'Partial coverage', tone: 'warning', icon: CircleDashed },
  STALE: { label: 'Stale', tone: 'warning', icon: TriangleAlert },
  WITHHELD: { label: 'Withheld', tone: 'outline', icon: CircleSlash },
  UNAVAILABLE: { label: 'Not available', tone: 'quiet', icon: Ban },
};

/** The server decides the status. This only shows it, always with an icon and a word. */
export function StatusBadge({ status }: { status: DataStatus }) {
  const { label, tone, icon } = statuses[status];
  return (
    <Badge tone={tone} icon={icon}>
      {label}
    </Badge>
  );
}
