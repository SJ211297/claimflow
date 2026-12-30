import { type FormEvent, useState } from 'react';
import { Link, useNavigate } from 'react-router';

import { post } from '../../api';
import { type Claim, type Policy, PRODUCT_LABEL, won } from '../../claim';
import { AmountInput } from '../../components/AmountInput';
import { useLoad } from '../../useLoad';

export function NewClaimPage() {
  const { data: policies, error: loadError } = useLoad<Policy[]>('/policies');

  return (
    <main className="narrow">
      <Link className="back" to="/">
        내 청구로
      </Link>
      <h1>보험금 청구하기</h1>
      {loadError && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {!policies && !loadError && <p className="help">불러오는 중입니다.</p>}
      {policies &&
        (policies.some((policy) => policy.active) ? (
          <ClaimForm policies={policies} />
        ) : (
          <p className="empty">청구할 수 있는 계약이 없습니다.</p>
        ))}
    </main>
  );
}

function ClaimForm({ policies }: { policies: Policy[] }) {
  const navigate = useNavigate();
  const active = policies.filter((policy) => policy.active);
  const [policyId, setPolicyId] = useState(active.length === 1 ? active[0].id : undefined);
  const [amount, setAmount] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  // 응답을 못 받고 다시 눌러도 같은 키를 보내므로 서버가 한 건만 만든다. 내용을 고치면 다른 청구이므로 새 키를 쓴다.
  const [idempotencyKey, setIdempotencyKey] = useState(() => crypto.randomUUID());

  function edit(change: () => void) {
    change();
    setIdempotencyKey(crypto.randomUUID());
    setError(null);
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const invalid = policyId === undefined ? '계약을 골라 주세요.' : amount <= 0 ? '청구 금액을 입력해 주세요.' : null;
    setError(invalid);
    if (invalid) {
      return;
    }
    setSending(true);
    try {
      const claim = await post<Claim>(
        '/claims',
        { policyId, claimAmount: amount },
        { 'Idempotency-Key': idempotencyKey },
      );
      // 뒤로 가기를 눌렀을 때 이미 보낸 입력 화면이 다시 나오지 않게 한다.
      navigate(`/claims/${claim.claimNo}`, { replace: true, state: { notice: '청구를 접수했습니다.' } });
    } catch (e) {
      setError((e as Error).message);
      setSending(false);
    }
  }

  return (
    <form className="panel" onSubmit={submit} noValidate>
      <fieldset className="choices">
        <legend>어떤 계약으로 청구하나요?</legend>
        {policies.map((policy) => (
          <label key={policy.id} className="choice">
            <input
              type="radio"
              name="policy"
              checked={policy.id === policyId}
              disabled={!policy.active}
              onChange={() => edit(() => setPolicyId(policy.id))}
            />
            <span>
              {PRODUCT_LABEL[policy.productCode] ?? policy.productCode}
              <span className="reason num">
                {policy.active ? `최대 ${won(policy.coverageAmount)} 보장` : '효력이 없는 계약입니다'}
              </span>
            </span>
          </label>
        ))}
      </fieldset>
      <div className="field">
        <label htmlFor="claim-amount">청구 금액(원)</label>
        <AmountInput
          id="claim-amount"
          value={amount}
          onChange={(value) => edit(() => setAmount(value))}
          invalid={error !== null && amount <= 0}
        />
        <p id="claim-amount-help" className="help">
          병원에 낸 금액을 입력하세요. 보장 금액을 넘으면 보장 금액까지만 받을 수 있습니다.
        </p>
      </div>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <button type="submit" className="button button-primary" disabled={sending}>
        {amount > 0 ? `${won(amount)} 청구하기` : '청구하기'}
      </button>
    </form>
  );
}
