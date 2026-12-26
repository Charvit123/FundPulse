import { Play } from 'lucide-react';
import { useState, type SyntheticEvent } from 'react';
import { Button } from '@/components/Button';
import { Card, CardHeader } from '@/components/Card';
import { SelectField, TextField } from '@/components/Field';
import type { DayInput, Job } from './admin-data';
import { dayInputName, jobName } from './describe-operations';

type Days = Partial<Record<DayInput, string>>;

const hints: Partial<Record<string, string>> = {
  STOCK_PRICES: 'Reads the last prices of one trading day again.',
  DAILY_STOCK_PRICES:
    'Reads the end-of-day prices of a range of days. Corrected prices replace the stored ones.',
  RECONCILIATION: 'Compares every day from the first day until now again.',
};

interface RunForDaysCardProps {
  jobs: readonly Job[];
  busy: boolean;
  onRun: (job: string, days: Days) => void;
}

/** To repair a gap. "Run now" already takes the current day, or the days that are missing. */
export function RunForDaysCard({ jobs, busy, onRun }: RunForDaysCardProps) {
  const [chosen, setChosen] = useState(jobs[0]?.job ?? '');
  const [days, setDays] = useState<Days>({});
  const job = jobs.find((candidate) => candidate.job === chosen);
  if (!job) return null;

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    onRun(job.job, days);
  };

  return (
    <Card>
      <CardHeader title="Run for chosen days" description={hints[job.job]} />
      <form onSubmit={submit} className="flex flex-wrap items-end gap-4">
        <SelectField
          label="Job to run"
          value={job.job}
          options={jobs.map((option) => ({ value: option.job, label: jobName(option.job) }))}
          onChange={(event) => {
            setChosen(event.target.value);
            setDays({});
          }}
        />
        {job.inputs.map((name) => (
          <TextField
            key={`${job.job} ${name}`}
            label={dayInputName[name]}
            type="date"
            required
            value={days[name] ?? ''}
            onChange={(event) => setDays({ ...days, [name]: event.target.value })}
          />
        ))}
        <Button type="submit" icon={Play} disabled={busy}>
          Run
        </Button>
      </form>
    </Card>
  );
}
