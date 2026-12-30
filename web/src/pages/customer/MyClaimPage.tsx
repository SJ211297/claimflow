import { type FormEvent, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router';

import { post } from '../../api';
import {
  type ClaimStatus,
  dateTime,
  DOCUMENT_LABEL,
  type MyClaimDetail,
  SOURCE_LABEL,
  STATUS_LABEL,
  won,
} from '../../claim';
import { StatusBadge } from '../../components/StatusBadge';
import { useLoad } from '../../useLoad';

/** 지금 무엇을 기다리는지, 고객이 할 일이 있는지 알려 준다. */
const GUIDE: Record<ClaimStatus, string> = {
  RECEIVED: '담당자가 심사를 시작하기를 기다리고 있습니다.',
  DOC_REQUESTED: '심사를 이어 가려면 서류가 더 필요합니다. 아래에서 제출해 주세요.',
  UNDER_REVIEW: '담당자가 심사하고 있습니다.',
  APPROVED: '승인되었습니다. 다음 정산 때 지급됩니다.',
  REJECTED: '지급하지 않는 것으로 결정되었습니다. 사유는 진행 과정에서 볼 수 있습니다.',
  PAID: '보험금을 지급했습니다.',
};

export function MyClaimPage() {
  const { claimNo = '' } = useParams();
  const { pathname, state } = useLocation();
  const navigate = useNavigate();
  const { data: claim, error, reload } = useLoad<MyClaimDetail>(`/claims/${encodeURIComponent(claimNo)}`);
  const [notice, setNotice] = useState<string | null>(state?.notice ?? null);

  useEffect(() => {
    // 이동할 때 넘긴 값은 새로고침해도 남는다. 접수 안내가 다시 나오지 않게 한 번 읽고 지운다.
    if (state?.notice) {
      navigate(pathname, { replace: true, state: null });
    }
  }, [navigate, pathname, state]);

  return (
    <main className="narrow">
      <Link className="back" to={state?.from ?? '/'}>
        내 청구로
      </Link>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!claim && !error && <p className="help">불러오는 중입니다.</p>}
      {claim && (
        <>
          <header className="claim-title">
            <h1 className="num">{won(claim.approvedAmount ?? claim.claimAmount)}</h1>
            <StatusBadge status={claim.status} />
            <p className="help num">{claim.claimNo}</p>
          </header>
          <div role="status">{notice && <p className="notice">{notice}</p>}</div>

          <div className="stack">
            <section>
              <h2>진행 과정</h2>
              <p className={claim.status === 'DOC_REQUESTED' ? 'notice notice-warn' : 'guide'}>{GUIDE[claim.status]}</p>
              <ol className="timeline">
                {claim.history.map((entry, i) => (
                  <li key={i} aria-current={i === claim.history.length - 1 ? 'step' : undefined}>
                    <strong>{STATUS_LABEL[entry.status]}</strong>
                    <time className="help num">{dateTime(entry.changedAt)}</time>
                    {entry.reason && <p>{entry.reason}</p>}
                  </li>
                ))}
              </ol>
            </section>

            <section>
              <h2>제출한 서류</h2>
              {claim.documents.length === 0 ? (
                <p className="help">아직 받은 서류가 없습니다.</p>
              ) : (
                <ul className="rows">
                  {claim.documents.map((document, i) => (
                    <li key={i}>
                      <strong>{DOCUMENT_LABEL[document.docType] ?? document.docType}</strong>
                      <span>{SOURCE_LABEL[document.source] ?? document.source}</span>
                      <time className="num">{dateTime(document.receivedAt)}</time>
                    </li>
                  ))}
                </ul>
              )}
              {/* 언제 서류를 낼 수 있는지는 서버만 안다. 화면에 상태 규칙을 다시 쓰지 않는다. */}
              {claim.canSubmitDocument && (
                <DocumentForm
                  claimNo={claim.claimNo}
                  onDone={(label) => {
                    setNotice(`${label} 제출을 마쳤습니다.`);
                    reload();
                  }}
                />
              )}
            </section>

            <section>
              <h2>청구 내용</h2>
              <dl className="facts num">
                <dt>청구 금액</dt>
                <dd>{won(claim.claimAmount)}</dd>
                {claim.approvedAmount !== null && (
                  <>
                    <dt>승인 금액</dt>
                    <dd>{won(claim.approvedAmount)}</dd>
                  </>
                )}
                <dt>이름</dt>
                <dd>{claim.customer.name}</dd>
                <dt>전화번호</dt>
                <dd>{claim.customer.phone}</dd>
              </dl>
            </section>
          </div>
        </>
      )}
    </main>
  );
}

function DocumentForm({ claimNo, onDone }: { claimNo: string; onDone: (label: string) => void }) {
  const [docType, setDocType] = useState('DIAGNOSIS');
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError(null);
    setSending(true);
    try {
      await post(`/claims/${claimNo}/documents`, { docType });
      onDone(DOCUMENT_LABEL[docType]);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setSending(false);
    }
  }

  return (
    <form className="document-form" onSubmit={submit}>
      <div className="field">
        <label htmlFor="doc-type">제출할 서류</label>
        <select
          id="doc-type"
          value={docType}
          onChange={(e) => setDocType(e.target.value)}
          aria-describedby="doc-type-help"
        >
          {Object.entries(DOCUMENT_LABEL).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
        <p id="doc-type-help" className="help">
          체험용이라 파일은 받지 않고, 어떤 서류를 냈는지만 기록합니다.
        </p>
      </div>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <button type="submit" className="button button-outline" disabled={sending}>
        서류 제출
      </button>
    </form>
  );
}
