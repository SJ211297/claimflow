import { Link, useSearchParams } from 'react-router';

import { type ClaimPage, dateTime, won } from '../../claim';
import { StatusBadge } from '../../components/StatusBadge';
import { useLoad } from '../../useLoad';

export function MyClaimsPage() {
  const [params] = useSearchParams();
  const page = Math.max(0, Math.trunc(Number(params.get('page'))) || 0);
  const { data, error } = useLoad<ClaimPage>(`/claims?page=${page}`);

  return (
    <main className="narrow">
      <div className="list-head">
        <h1>내 청구</h1>
        <Link className="button button-primary" to="/new">
          보험금 청구하기
        </Link>
      </div>
      <p className="agent-link">
        <Link to="/agent">AI 비서에게 진행 상황 물어보기</Link>
      </p>

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!data && !error && <p className="help">불러오는 중입니다.</p>}
      {data?.items.length === 0 && (
        <p className="empty">{page === 0 ? '아직 접수한 청구가 없습니다.' : '이 페이지에는 청구가 없습니다.'}</p>
      )}
      {data && data.items.length > 0 && (
        <ul className="cards num">
          {data.items.map((claim) => (
            <li key={claim.claimNo}>
              <Link to={`/claims/${claim.claimNo}`} state={{ from: listUrl(page) }}>
                <strong>{won(claim.claimAmount)}</strong>
                <StatusBadge status={claim.status} />
                <span className="help">{claim.claimNo}</span>
                <time className="help">{dateTime(claim.createdAt)}</time>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {(page > 0 || data?.hasNext) && (
        <nav className="pager" aria-label="페이지">
          {page > 0 && <Link to={listUrl(page - 1)}>이전</Link>}
          <span className="num">{page + 1}페이지</span>
          {data?.hasNext && <Link to={listUrl(page + 1)}>다음</Link>}
        </nav>
      )}
    </main>
  );
}

function listUrl(page: number): string {
  return page > 0 ? `/?page=${page}` : '/';
}
