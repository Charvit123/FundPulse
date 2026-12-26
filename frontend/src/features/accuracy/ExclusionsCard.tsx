import { Card, CardHeader } from '@/components/Card';
import type { ExclusionCount } from './accuracy-data';
import { exclusionTexts, plural } from './describe-accuracy';

interface ExclusionsCardProps {
  exclusions: readonly ExclusionCount[];
  ofOneFund: boolean;
}

/** Nothing is left out without being counted here. */
export function ExclusionsCard({ exclusions, ofOneFund }: ExclusionsCardProps) {
  return (
    <Card>
      <CardHeader
        title={ofOneFund ? 'Days left out' : 'Comparisons left out'}
        description="Never because an error was large. Only for these reasons, which are fixed in advance."
      />
      {exclusions.length === 0 ? (
        <p>None in this period.</p>
      ) : (
        <dl className="grid gap-3">
          {exclusions.map(({ reason, count }) => (
            <div key={reason}>
              <dt className="font-semibold">
                {exclusionTexts[reason].short}: {plural(count, ofOneFund ? 'day' : 'comparison')}
              </dt>
              <dd className="text-muted">{exclusionTexts[reason].long}</dd>
            </div>
          ))}
        </dl>
      )}
    </Card>
  );
}
