import { type FormEvent, useState } from 'react';
import { useNavigate } from 'react-router';

import { parseClaimNo } from '../claim';

/** 청구번호를 알고 있을 때 상세로 바로 간다. 없는 번호면 상세 화면이 알려 준다. */
export function ClaimSearch({ from }: { from: string }) {
  const navigate = useNavigate();
  const [invalid, setInvalid] = useState(false);

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const claimNo = parseClaimNo(String(new FormData(event.currentTarget).get('claimNo')));
    setInvalid(claimNo === null);
    if (claimNo) {
      navigate(`/claims/${claimNo}`, { state: { from } });
    }
  }

  return (
    <form className="search field" role="search" onSubmit={submit} noValidate>
      <label htmlFor="claim-no">청구번호로 찾기</label>
      <div>
        <input id="claim-no" name="claimNo" className="num" autoComplete="off" placeholder="CL-20261229-000001" aria-invalid={invalid} />
        <button type="submit" className="button button-primary">
          찾기
        </button>
      </div>
      {invalid && (
        <p className="error" role="alert">
          CL-20261229-000001 같은 형식으로 입력해 주세요.
        </p>
      )}
    </form>
  );
}
