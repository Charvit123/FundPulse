import { Hammer } from 'lucide-react';
import { useSearchParams } from 'react-router';
import { ButtonLink } from '@/components/Button';
import { Card } from '@/components/Card';
import { PageContainer } from '@/components/Page';
import { EmptyState } from '@/components/PanelState';

interface PlannedPageProps {
  title: string;
  purpose: string;
}

/** Stands in for a page whose module has not been built. It never shows example figures. */
export function PlannedPage({ title, purpose }: PlannedPageProps) {
  const query = useSearchParams()[0].get('q');
  return (
    <PageContainer title={title} purpose={purpose}>
      <Card>
        <EmptyState
          icon={Hammer}
          title="This page is not built yet"
          description={
            query
              ? `Search does not work yet, so there are no results for “${query}”.`
              : 'It will appear here once its data is connected.'
          }
          action={
            <ButtonLink to="/" variant="secondary">
              Go to the dashboard
            </ButtonLink>
          }
        />
      </Card>
    </PageContainer>
  );
}
