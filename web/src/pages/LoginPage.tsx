import { type FormEvent, useEffect, useState } from 'react';

import { type DemoAccount, fetchDemoAccounts } from '../api';
import { useAuth } from '../auth';

export function LoginPage() {
  const { login } = useAuth();
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const [demos, setDemos] = useState<DemoAccount[]>([]);

  useEffect(() => {
    // 안내를 못 받아도 로그인은 할 수 있으므로 오류를 보여 주지 않는다.
    fetchDemoAccounts().then(setDemos, () => {});
  }, []);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    void signIn(String(form.get('username')), String(form.get('password')));
  }

  async function signIn(username: string, password: string) {
    setError(null);
    setSending(true);
    try {
      await login(username, password);
    } catch (e) {
      setError((e as Error).message);
      setSending(false);
    }
  }

  return (
    <main className="login">
      <h1>ClaimFlow</h1>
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
      {demos.length > 0 && (
        <section className="panel demo" aria-labelledby="demo-title">
          <h2 id="demo-title">가입 없이 둘러보기</h2>
          <p>고객으로 보험금을 청구한 뒤, 로그아웃하고 심사자로 들어가 직접 처리해 볼 수 있습니다.</p>
          {demos.map((demo) => (
            <button
              key={demo.username}
              type="button"
              className="button button-outline"
              disabled={sending}
              onClick={() => signIn(demo.username, demo.password)}
            >
              {demo.role === 'CUSTOMER' ? '고객으로 체험' : '심사자로 체험'}
            </button>
          ))}
          <p className="help">
            모두 가상 데이터이며 매일 새벽 4시에 처음 상태로 돌아갑니다. 방문자들이 같은 계정을 함께 쓰므로 실제
            개인정보는 입력하지 마세요.
          </p>
        </section>
      )}
    </main>
  );
}
