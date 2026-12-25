import { FundSearch } from '@/app/layout/FundSearch';
import { ButtonLink } from '@/components/Button';
import { Card } from '@/components/Card';
import { PageContainer } from '@/components/Page';

export function NotFoundPage() {
  return (
    <PageContainer
      title="Page not found"
      purpose="The address may be mistyped, or the page may have moved."
    >
      <Card className="flex flex-wrap items-center gap-3">
        <FundSearch name="Find a fund instead" className="w-full max-w-md" />
        <ButtonLink to="/" variant="secondary">
          Go to the dashboard
        </ButtonLink>
      </Card>
    </PageContainer>
  );
}
