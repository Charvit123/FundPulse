import { Clock } from 'lucide-react';
import { Badge, StatusBadge } from '@/components/Badge';
import { statusOf } from './describe-estimate';
import type { FundEstimate } from './estimate-data';

export function EstimateStatus({ estimate }: { estimate: FundEstimate }) {
  const status = statusOf(estimate);
  return status ? <StatusBadge status={status} /> : <Badge icon={Clock}>Last of the session</Badge>;
}
