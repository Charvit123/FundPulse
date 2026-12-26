import type { ReactNode } from 'react';
import { Card, CardHeader } from '@/components/Card';

interface TextSectionProps {
  title: string;
  children: ReactNode;
}

/** One topic of a page that explains something. */
export function TextSection({ title, children }: TextSectionProps) {
  return (
    <Card>
      <CardHeader title={title} />
      <div className="grid max-w-[72ch] gap-3 [&_a]:underline [&_dd]:text-muted [&_dt]:font-semibold [&_li]:ml-5 [&_li]:list-disc [&_ul]:grid [&_ul]:gap-1.5">
        {children}
      </div>
    </Card>
  );
}
