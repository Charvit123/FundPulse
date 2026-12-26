import { Notice } from '@/components/Notice';
import type { RunAnswer } from './admin-data';
import { failureText, answerText, resultWorked } from './describe-operations';

interface RunResultProps {
  /** What was started, for example the name of the job. */
  name: string;
  answer?: RunAnswer;
  error: unknown;
}

/** What came of the last click on a button that starts work. */
export function RunResult({ name, answer, error }: RunResultProps) {
  if (error) {
    return (
      <Notice title={name} tone="warning" live>
        {failureText(error)}
      </Notice>
    );
  }
  if (!answer) return null;
  return (
    <Notice title={name} tone={resultWorked(answer.result) ? 'information' : 'warning'} live>
      {answerText(answer)}
    </Notice>
  );
}
