import { CloudOff, Inbox, Lock, RotateCw, type LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { describeError } from '@/lib/describe-error';
import { Button } from './Button';

interface MessageProps {
  icon: LucideIcon;
  title: string;
  description?: ReactNode;
  action?: ReactNode;
}

function Message({ icon: Icon, title, description, action }: MessageProps) {
  return (
    <div className="flex flex-col items-start gap-3 py-2">
      <span className="grid size-11 place-items-center rounded-tile bg-chip text-muted">
        <Icon className="size-5" aria-hidden />
      </span>
      <div>
        <p className="font-serif text-title font-semibold tracking-tight">{title}</p>
        {description && <div className="mt-1 max-w-[65ch] text-muted">{description}</div>}
      </div>
      {action}
    </div>
  );
}

interface EmptyStateProps {
  title: string;
  /** Why it is empty, or what to do next. */
  description?: ReactNode;
  action?: ReactNode;
  icon?: LucideIcon;
}

export function EmptyState({ icon = Inbox, ...rest }: EmptyStateProps) {
  return <Message icon={icon} {...rest} />;
}

/** For data that is not received or not permitted. Trying again would not help, so there is no button. */
export function UnavailableState({
  title,
  description,
}: Pick<EmptyStateProps, 'title' | 'description'>) {
  return <Message icon={Lock} title={title} description={description} />;
}

interface ErrorStateProps {
  error: unknown;
  onRetry?: () => void;
}

export function ErrorState({ error, onRetry }: ErrorStateProps) {
  const { title, description } = describeError(error);
  return (
    <div role="alert">
      <Message
        icon={CloudOff}
        title={title}
        description={description}
        action={
          onRetry && (
            <Button variant="secondary" icon={RotateCw} onClick={onRetry}>
              Try again
            </Button>
          )
        }
      />
    </div>
  );
}
