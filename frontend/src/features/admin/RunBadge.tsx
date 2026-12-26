import { CircleCheck, CircleDashed, LoaderCircle, TriangleAlert } from 'lucide-react';
import { Badge } from '@/components/Badge';
import type { RunStatus } from './admin-data';
import { statusName } from './describe-operations';

const looks = {
  RUNNING: { tone: 'outline', icon: LoaderCircle },
  SUCCEEDED: { tone: 'quiet', icon: CircleCheck },
  PARTIAL: { tone: 'warning', icon: CircleDashed },
  FAILED: { tone: 'warning', icon: TriangleAlert },
} as const;

export function RunBadge({ status }: { status: RunStatus }) {
  return <Badge {...looks[status]}>{statusName[status]}</Badge>;
}
