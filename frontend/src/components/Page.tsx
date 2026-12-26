import { useEffect, type ReactNode } from 'react';

interface PageContainerProps {
  title: string;
  /** Shown as the page heading when it differs from the browser title. */
  heading?: string;
  /** One sentence on what the page answers. */
  purpose?: ReactNode;
  actions?: ReactNode;
  children: ReactNode;
}

/** Heading, browser title and spacing of every page. Its children appear one after another. */
export function PageContainer({ title, heading, purpose, actions, children }: PageContainerProps) {
  useEffect(() => {
    document.title = `${title} | FundPulse`;
  }, [title]);

  return (
    <>
      <div className="mt-2.5 mb-5 flex flex-wrap items-end justify-between gap-x-6 gap-y-3">
        <div className="min-w-0">
          <h1
            tabIndex={-1}
            className="max-w-[24ch] font-serif text-headline font-semibold tracking-tight text-balance"
          >
            {heading ?? title}
          </h1>
          {purpose && <p className="mt-2 max-w-[92ch] text-muted">{purpose}</p>}
        </div>
        {actions}
      </div>
      <div className="stagger grid grid-cols-1 gap-4.5">{children}</div>
    </>
  );
}
