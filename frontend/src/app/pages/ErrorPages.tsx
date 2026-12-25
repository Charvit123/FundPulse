import { RotateCw } from 'lucide-react';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { PageContainer } from '@/components/Page';

const reload = () => window.location.reload();

/** A page failed while the header and menu still work. */
export function RouteErrorPage() {
  return (
    <PageContainer
      title="This page could not be shown"
      purpose="Something went wrong on this page. The rest of FundPulse still works."
    >
      <Card>
        <p className="mb-4 max-w-[65ch] text-muted">
          Reloading often helps, for example after a new version was published.
        </p>
        <Button icon={RotateCw} onClick={reload}>
          Reload the page
        </Button>
      </Card>
    </PageContainer>
  );
}

/** Last resort when the shell itself fails, so it uses no router, data or shared layout. */
export function CrashPage() {
  return (
    <main className="mx-auto grid min-h-dvh max-w-xl content-center justify-items-start gap-4 p-6">
      <h1 className="font-serif text-headline font-semibold tracking-tight">
        FundPulse could not be shown
      </h1>
      <p className="text-muted">Something went wrong. Reloading the page often helps.</p>
      <Button icon={RotateCw} onClick={reload}>
        Reload the page
      </Button>
    </main>
  );
}
