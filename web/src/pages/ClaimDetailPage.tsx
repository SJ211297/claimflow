import { useState } from 'react';
import { Link, useLocation, useParams } from 'react-router';

import { ApiError } from '../api';
import { dateTime, DOCUMENT_LABEL, type ReviewDetail, SOURCE_LABEL, STATUS_LABEL, won } from '../claim';
import { DecisionPanel } from '../components/DecisionPanel';
import { StatusBadge } from '../components/StatusBadge';
import { useLoad } from '../useLoad';

export function ClaimDetailPage() {
  const { claimNo = '' } = useParams();
  const from: string = useLocation().state?.from ?? '/';
  const { data: claim, error, reload } = useLoad<ReviewDetail>(`/review/claims/${encodeURIComponent(claimNo)}`);
  const [notice, setNotice] = useState<{ text: string; failed: boolean } | null>(null);

  function handleError(e: unknown) {
    // 409는 화면을 보는 사이에 다른 심사자가 먼저 처리한 경우다. 바뀐 내용을 다시 보여 준다.
    if (e instanceof ApiError && e.status === 409) {
      setNotice({ text: '다른 심사자가 먼저 처리한 청구입니다. 바뀐 내용을 다시 불러왔습니다.', failed: true });
      reload();
      return;
    }
    setNotice({ text: (e as Error).message, failed: true });
  }

  return (
    <main>
      <Link className="back" to={from}>
        목록으로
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
            <h1 className="num">{claim.claimNo}</h1>
            <StatusBadge status={claim.status} />
          </header>
          {/* 내용이 바뀔 때 화면 낭독기가 읽도록 영역은 항상 둔다. */}
          <div role="status">
            {notice && <p className={notice.failed ? 'notice notice-warn' : 'notice'}>{notice.text}</p>}
          </div>

          <div className="detail">
            <div>
              <section>
                <h2>금액</h2>
                <dl className="amounts num">
                  <div>
                    <dt>청구 금액</dt>
                    <dd>{won(claim.claimAmount)}</dd>
                  </div>
                  <div>
                    <dt>{claim.approvedAmount === null ? '승인 가능한 최대 금액' : '승인 금액'}</dt>
                    <dd>{won(claim.approvedAmount ?? claim.approvalLimit)}</dd>
                  </div>
                </dl>
              </section>

              <section>
                <h2>고객</h2>
                <dl className="facts num">
                  <dt>이름</dt>
                  <dd>{claim.customer.name}</dd>
                  <dt>주민등록번호</dt>
                  <dd>{claim.customer.rrn ?? '등록되지 않음'}</dd>
                  <dt>전화번호</dt>
                  <dd>{claim.customer.phone}</dd>
                </dl>
              </section>

              <section>
                <h2>제출된 서류</h2>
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
              </section>

              <section>
                <h2>처리 이력</h2>
                <ol className="rows">
                  {claim.history.map((entry, i) => (
                    <li key={i}>
                      <strong>{STATUS_LABEL[entry.toStatus]}</strong>
                      <span>
                        {entry.actor === 'SYSTEM' ? '시스템' : entry.actor}
                        {entry.reason && <span className="reason">{entry.reason}</span>}
                      </span>
                      <time className="num">{dateTime(entry.changedAt)}</time>
                    </li>
                  ))}
                </ol>
              </section>
            </div>

            {/* 상태가 바뀌면 입력하던 금액과 사유를 비우고 새로 시작한다. */}
            <DecisionPanel
              key={claim.status}
              claim={claim}
              onDone={(text) => {
                setNotice({ text, failed: false });
                reload();
              }}
              onError={handleError}
            />
          </div>
        </>
      )}
    </main>
  );
}
