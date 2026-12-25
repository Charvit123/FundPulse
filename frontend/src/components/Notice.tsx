import clsx from 'clsx';
import { Info, TriangleAlert } from 'lucide-react';
import type { ReactNode } from 'react';

interface NoticeProps {
  title: string;
  children?: ReactNode;
  tone?: 'information' | 'warning';
  /** Set when the notice appears after the page has loaded, so that it is announced. */
  live?: boolean;
}

export function Notice({ title, children, tone = 'information', live = false }: NoticeProps) {
  const Icon = tone === 'warning' ? TriangleAlert : Info;
  return (
    <div
      role={live ? 'status' : undefined}
      className={clsx(
        'flex gap-3 rounded-card px-4.5 py-3.5 tablet:px-6',
        tone === 'warning' ? 'bg-warning-surface text-warning' : 'border border-line bg-card',
      )}
    >
      <Icon className="mt-px size-5 shrink-0" aria-hidden />
      <div>
        <p className="font-bold">{title}</p>
        {children && <div className="max-w-[92ch]">{children}</div>}
      </div>
    </div>
  );
}
