import type { DataOrigin } from '@/lib/parse';
import { Badge } from './Badge';

/** Says beside an estimate what kind it is. Invented data matters more than an open accuracy check. */
export function EstimateBadge({ demo, unverified }: Pick<DataOrigin, 'demo' | 'unverified'>) {
  return (
    <Badge tone="gold">
      {demo
        ? 'Demo data, not a real estimate'
        : unverified
          ? 'Estimate, accuracy not checked'
          : 'Estimate'}
    </Badge>
  );
}
