import { type FormEvent, useState } from 'react';

import { post } from '../api';
import { approvalError, type ClaimStatus, type ReviewDetail, won } from '../claim';

interface Action {
  to: ClaimStatus;
  label: string;
  path: string;
  tone: string;
  done: string;
}

/** 심사자가 할 수 있는 처리. PAID는 정산 배치만 바꾸므로 여기에 없다. */
const ACTIONS: Action[] = [
  { to: 'UNDER_REVIEW', label: '심사 시작', path: 'start-review', tone: 'primary', done: '심사를 시작했습니다.' },
  { to: 'APPROVED', label: '승인', path: 'approve', tone: 'approve', done: '승인했습니다.' },
  { to: 'REJECTED', label: '부지급', path: 'reject', tone: 'reject', done: '부지급으로 처리했습니다.' },
  { to: 'DOC_REQUESTED', label: '서류 보완 요청', path: 'request-documents', tone: 'primary', done: '서류 보완을 요청했습니다.' },
];

interface Props {
  claim: ReviewDetail;
  onDone: (message: string) => void;
  onError: (error: unknown) => void;
}

export function DecisionPanel({ claim, onDone, onError }: Props) {
  // 어떤 처리가 가능한지는 서버가 알려 준 다음 상태로만 정한다.
  const actions = ACTIONS.filter((action) => claim.nextStatuses.includes(action.to));
  const [selected, setSelected] = useState<Action | undefined>(actions.length === 1 ? actions[0] : undefined);
  const [amount, setAmount] = useState(0);
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);

  if (actions.length === 0) {
    return (
      <aside className="panel">
        <h2>심사 처리</h2>
        <p className="help">
          {claim.status === 'APPROVED' ? '승인이 끝났습니다. 다음 정산 때 지급됩니다.' : '처리가 끝난 청구입니다.'}
        </p>
      </aside>
    );
  }

  const needsAmount = selected?.to === 'APPROVED';
  const needsReason = selected?.to === 'REJECTED' || selected?.to === 'DOC_REQUESTED';

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!selected) {
      return;
    }
    const invalid = needsAmount
      ? approvalError(amount, claim.approvalLimit)
      : needsReason && !reason.trim()
        ? '사유를 입력해 주세요.'
        : null;
    setError(invalid);
    if (invalid) {
      return;
    }
    setSending(true);
    try {
      await post(
        `/review/claims/${claim.claimNo}/${selected.path}`,
        needsAmount ? { approvedAmount: amount } : needsReason ? { reason: reason.trim() } : undefined,
      );
      onDone(selected.done);
    } catch (e) {
      onError(e);
    } finally {
      setSending(false);
    }
  }

  return (
    <aside className="panel">
      <h2>심사 처리</h2>
      <form onSubmit={submit} noValidate>
        {actions.length > 1 && (
          <fieldset className="choices">
            <legend className="help">처리할 내용을 고르세요.</legend>
            {actions.map((action) => (
              <label key={action.to} className="choice">
                <input
                  type="radio"
                  name="action"
                  checked={selected === action}
                  onChange={() => {
                    setSelected(action);
                    setError(null);
                  }}
                />
                {action.label}
              </label>
            ))}
          </fieldset>
        )}

        {needsAmount && (
          <div className="field">
            <label htmlFor="amount">승인 금액(원)</label>
            <input
              id="amount"
              className="num"
              inputMode="numeric"
              autoComplete="off"
              value={amount === 0 ? '' : amount.toLocaleString('ko-KR')}
              onChange={(e) => setAmount(Number(e.target.value.replace(/\D/g, '').slice(0, 13)))}
              aria-invalid={error !== null}
              aria-describedby="amount-help"
            />
            <p id="amount-help" className="help num">
              최대 {won(claim.approvalLimit)}{' '}
              <button type="button" className="link" onClick={() => setAmount(claim.approvalLimit)}>
                최대 금액 입력
              </button>
            </p>
          </div>
        )}

        {needsReason && (
          <div className="field">
            <label htmlFor="reason">{selected?.to === 'REJECTED' ? '부지급 사유' : '필요한 서류와 이유'}</label>
            <textarea
              id="reason"
              rows={4}
              maxLength={500}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              aria-invalid={error !== null}
            />
          </div>
        )}

        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        {selected && (
          <button type="submit" className={`button button-${selected.tone}`} disabled={sending}>
            {needsAmount && amount > 0 ? `${won(amount)} 승인` : selected.label}
          </button>
        )}
      </form>
    </aside>
  );
}
