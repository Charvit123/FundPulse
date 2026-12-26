import { LogIn } from 'lucide-react';
import { useState, type SyntheticEvent } from 'react';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { TextField } from '@/components/Field';
import { PageContainer } from '@/components/Page';
import { ApiError } from '@/lib/api-client';
import { failureText } from './describe-operations';
import { useSignIn } from './use-admin';

/** There is no sign-up and no reset. Accounts are made on the server, as docs/OPERATIONS.md describes. */
export function SignInForm() {
  const signIn = useSignIn();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [code, setCode] = useState('');

  const submit = (event: SyntheticEvent) => {
    event.preventDefault();
    signIn.mutate(
      { username, password, code: code.replaceAll(' ', '') },
      {
        // A code works only once, so a second attempt needs a new one.
        onError: () => setCode(''),
      },
    );
  };

  return (
    <PageContainer
      title="Sign in"
      purpose="For FundPulse operators only. All public pages work without an account."
    >
      <Card className="max-w-md">
        <form onSubmit={submit} className="grid gap-4">
          <TextField
            label="Username"
            name="username"
            autoComplete="username"
            autoCapitalize="none"
            spellCheck={false}
            required
            value={username}
            onChange={(event) => setUsername(event.target.value)}
          />
          <TextField
            label="Password"
            name="password"
            type="password"
            autoComplete="current-password"
            required
            value={password}
            onChange={(event) => setPassword(event.target.value)}
          />
          <TextField
            label="One-time code"
            name="code"
            hint="The 6 digits of your authenticator app. Leave it empty if your account has none."
            autoComplete="one-time-code"
            inputMode="numeric"
            pattern="[0-9 ]*"
            maxLength={7}
            value={code}
            onChange={(event) => setCode(event.target.value)}
          />
          {signIn.isError && (
            <p role="alert" className="font-semibold text-loss">
              {signIn.error instanceof ApiError && signIn.error.status === 401
                ? 'The sign-in was refused. Check all three values and use a new code. After five wrong attempts an account is locked for 15 minutes.'
                : failureText(signIn.error)}
            </p>
          )}
          <Button type="submit" icon={LogIn} disabled={signIn.isPending}>
            {signIn.isPending ? 'Signing in' : 'Sign in'}
          </Button>
        </form>
      </Card>
    </PageContainer>
  );
}
