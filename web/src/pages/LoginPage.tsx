import { type FormEvent, useEffect, useState } from 'react';

import { type DemoAccount, fetchDemoAccount } from '../api';
import { useAuth } from '../auth';

export function LoginPage() {
  const { login } = useAuth();
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  const [demo, setDemo] = useState<DemoAccount | null>(null);

  useEffect(() => {
    // 안내를 못 받아도 로그인은 할 수 있으므로 오류를 보여 주지 않는다.
    fetchDemoAccount().then(setDemo, () => {});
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
      {demo && (
        <section className="panel demo" aria-labelledby="demo-title">
          <h2 id="demo-title">가입 없이 둘러보기</h2>
          <p>심사자 화면을 바로 써 볼 수 있습니다. 모두 가상 데이터이며, 매일 새벽 4시에 처음 상태로 돌아갑니다.</p>
          <dl className="facts">
            <dt>아이디</dt>
            <dd>{demo.username}</dd>
            <dt>비밀번호</dt>
            <dd>{demo.password}</dd>
          </dl>
          <button
            type="button"
            className="button button-outline"
            disabled={sending}
            onClick={() => signIn(demo.username, demo.password)}
          >
            체험 계정으로 로그인
          </button>
          <p className="help">실제 개인정보는 입력하지 마세요. 입력한 사유는 다른 방문자에게도 보입니다.</p>
        </section>
      )}
    </main>
  );
}
