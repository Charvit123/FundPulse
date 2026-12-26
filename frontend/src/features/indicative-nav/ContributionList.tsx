import clsx from 'clsx';
import type { ReactNode } from 'react';
import { PointsValue, ReturnValue } from '@/components/ReturnValue';
import { formatWeight } from '@/lib/format';
import type { ContributionParts, ShareContribution } from './contribution-data';
import { ContributionRow } from './ContributionRow';

/**
 * The parts of the estimated movement as bars left and right of zero. Together they add up to the total, so what is
 * assumed is as visible as what is calculated. The figure is beside every bar, so the bar is decoration.
 */
export function ContributionList({ parts }: { parts: ContributionParts }) {
  const { topPositive, topNegative, others, assumedPercent, missingWeightPercent } = parts;
  const longest = Math.max(
    ...[...topPositive, ...topNegative, others].map((part) =>
      Math.abs(Number(part.contributionPercent)),
    ),
    Math.abs(Number(assumedPercent)),
  );
  const share = (item: ShareContribution) => (
    <ContributionRow
      key={item.id}
      name={item.name ?? 'Name not disclosed'}
      detail={
        <>
          {formatWeight(item.weightPercent)} of the fund, price{' '}
          <ReturnValue percent={item.changePercent} />
        </>
      }
      points={item.contributionPercent}
      longest={longest}
    />
  );

  return (
    <div className="grid gap-4.5">
      <div className="grid gap-x-9 gap-y-4.5 desktop:grid-cols-2">
        <Group title="Largest rises" empty="No share raised the estimate.">
          {topPositive.map(share)}
        </Group>
        <Group title="Largest falls" empty="No share lowered the estimate.">
          {topNegative.map(share)}
        </Group>
      </div>
      <Group title="Everything else" wide>
        {others.holdings > 0 && (
          <ContributionRow
            name="Other shares with a price"
            detail={others.holdings === 1 ? '1 share' : `${others.holdings} shares`}
            points={others.contributionPercent}
            longest={longest}
          />
        )}
        {Number(missingWeightPercent) !== 0 && (
          <ContributionRow
            name="Assumed for shares without a usable price"
            detail={`${formatWeight(missingWeightPercent)} of the fund`}
            points={assumedPercent}
            longest={longest}
            assumed
          />
        )}
        <ContributionRow
          name="Cash and other assets"
          detail="Assumed not to change"
          points="0"
          longest={longest}
        />
      </Group>
      <p className="flex items-baseline justify-between gap-3 border-t border-line pt-3">
        <span className="font-semibold">Total, equal to the estimated movement</span>
        <PointsValue points={parts.totalPercent} className="text-title" />
      </p>
    </div>
  );
}

interface GroupProps {
  title: string;
  empty?: string;
  /** Spans both columns, with rows as wide as in one, so that all bars have the same scale. */
  wide?: boolean;
  children: ReactNode;
}

function Group({ title, empty, wide = false, children }: GroupProps) {
  const isEmpty = Array.isArray(children) && children.length === 0;
  return (
    <div>
      <h3 className="mb-2 text-note font-semibold text-muted">{title}</h3>
      {isEmpty ? (
        <p>{empty}</p>
      ) : (
        <ul className={clsx('grid gap-x-9 gap-y-3', wide && 'desktop:grid-cols-2')}>{children}</ul>
      )}
    </div>
  );
}
