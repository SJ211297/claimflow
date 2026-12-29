import { type FormEvent, useState } from 'react';

import { useAuth } from '../auth';

export function LoginPage() {
  const { login } = useAuth();
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setError(null);
    setSending(true);
    try {
      await login(String(form.get('username')), String(form.get('password')));
    } catch (e) {
      setError((e as Error).message);
      setSending(false);
    }
  }

  return (
    <main className="login">
      <h1>ClaimFlow 심사</h1>
      <form className="panel" onSubmit={submit}>
        <div className="field">
          <label htmlFor="username">아이디</label>
          <input id="username" name="username" autoComplete="username" required autoFocus />
        </div>
        <div className="field">
          <label htmlFor="password">비밀번호</label>
          <input id="password" name="password" type="password" autoComplete="current-password" required />
        </div>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button type="submit" className="button button-primary" disabled={sending}>
          로그인
        </button>
      </form>
    </main>
  );
}
