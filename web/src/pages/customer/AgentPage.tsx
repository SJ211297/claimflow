import { type FormEvent, useState } from 'react';
import { Link } from 'react-router';

import { del, post } from '../../api';
import { dateTime } from '../../claim';
import { useLoad } from '../../useLoad';

interface AgentToken {
  id: number;
  name: string;
  expiresAt: string;
  lastUsedAt: string | null;
}

export function AgentPage() {
  const { data: tokens, error: loadError, reload } = useLoad<AgentToken[]>('/agent-tokens');
  const [issued, setIssued] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);

  async function run(work: () => Promise<void>) {
    setError(null);
    setSending(true);
    try {
      await work();
      reload();
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setSending(false);
    }
  }

  function issue(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const name = String(new FormData(form).get('name')).trim();
    if (!name) {
      setError('이름을 입력해 주세요.');
      return;
    }
    void run(async () => {
      const { token } = await post<{ token: string }>('/agent-tokens', { name });
      setIssued(token);
      form.reset();
    });
  }

  function revoke(token: AgentToken) {
    if (window.confirm(`'${token.name}' 연결을 끊을까요? 이 토큰을 쓰는 AI는 바로 조회할 수 없게 됩니다.`)) {
      void run(() => del(`/agent-tokens/${token.id}`));
    }
  }

  return (
    <main className="narrow">
      <Link className="back" to="/">
        내 청구로
      </Link>
      <h1>AI 비서 연결</h1>
      <p className="lead">
        쓰고 있는 AI 비서에게 “내 보험금 청구 어떻게 됐어?”라고 물어볼 수 있습니다. AI는 조회만 할 수 있고, 접수나 서류
        제출은 할 수 없습니다. 이름과 연락처도 AI에게 보내지 않습니다.
      </p>
      {(error ?? loadError) && (
        <p className="error" role="alert">
          {error ?? loadError}
        </p>
      )}
      <div role="status">{issued && <Issued token={issued} />}</div>

      <div className="stack">
        <section>
          <h2>새로 연결하기</h2>
          <form onSubmit={issue} noValidate>
            <div className="field">
              <label htmlFor="token-name">이름</label>
              <input id="token-name" name="name" maxLength={50} autoComplete="off" aria-describedby="token-name-help" />
              <p id="token-name-help" className="help">
                어디에 연결했는지 알아볼 수 있게 적어 주세요. 예: 내 노트북
              </p>
            </div>
            <button type="submit" className="button button-primary" disabled={sending}>
              토큰 만들기
            </button>
          </form>
        </section>

        <section>
          <h2>연결한 AI 비서</h2>
          {!tokens && !loadError && <p className="help">불러오는 중입니다.</p>}
          {tokens?.length === 0 && <p className="help">연결한 AI 비서가 없습니다.</p>}
          {tokens && tokens.length > 0 && (
            <ul className="tokens">
              {tokens.map((token) => (
                <li key={token.id}>
                  <div>
                    <strong>{token.name}</strong>
                    <p className="help num">
                      {token.lastUsedAt ? `마지막 사용 ${dateTime(token.lastUsedAt)}` : '아직 사용하지 않음'}
                      <br />
                      {dateTime(token.expiresAt)}에 만료
                    </p>
                  </div>
                  <button
                    type="button"
                    className="button button-outline"
                    disabled={sending}
                    onClick={() => revoke(token)}
                    aria-label={`${token.name} 연결 끊기`}
                  >
                    연결 끊기
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </main>
  );
}

function Issued({ token }: { token: string }) {
  const [copied, setCopied] = useState(false);
  const command = `claude mcp add --transport http claimflow ${window.location.origin}/mcp --header "Authorization: Bearer ${token}"`;

  return (
    <section className="panel issued" aria-labelledby="issued-title">
      <h2 id="issued-title">토큰을 만들었습니다</h2>
      <p>지금만 볼 수 있습니다. 이 화면을 벗어나면 다시 볼 수 없으니 바로 연결해 주세요.</p>
      <p className="help">Claude Code를 쓴다면 터미널에서 아래 명령어를 실행하세요.</p>
      <code>{command}</code>
      <button
        type="button"
        className="button button-outline"
        onClick={() =>
          // 복사가 막힌 브라우저에서는 직접 선택해 복사할 수 있으므로 오류를 보여 주지 않는다.
          navigator.clipboard?.writeText(command).then(
            () => setCopied(true),
            () => {},
          )
        }
      >
        {copied ? '복사했습니다' : '명령어 복사'}
      </button>
      <p className="help">
        다른 AI 프로그램이라면 MCP 서버 주소에 {window.location.origin}/mcp, Authorization 헤더에 Bearer와 위의 cfa_로
        시작하는 토큰을 넣으세요.
      </p>
    </section>
  );
}
