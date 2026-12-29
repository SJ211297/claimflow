import { Link, useSearchParams } from 'react-router';

import { type ClaimPage, type ClaimStatus, dateTime, STATUS_LABEL, STATUSES, waiting, won } from '../claim';
import { ClaimSearch } from '../components/ClaimSearch';
import { StatusBadge } from '../components/StatusBadge';
import { useLoad } from '../useLoad';

/** 상태와 페이지를 주소에 둔다. 상세를 보고 뒤로 오거나 새로고침해도 보던 목록이 유지된다. */
export function ClaimListPage() {
  const [params] = useSearchParams();
  const status = STATUSES.find((s) => s === params.get('status')) ?? 'UNDER_REVIEW';
  const page = Math.max(0, Math.trunc(Number(params.get('page'))) || 0);
  const { data, error } = useLoad<ClaimPage>(`/review/claims?status=${status}&page=${page}`);

  return (
    <main>
      <div className="list-head">
        <h1>청구 목록</h1>
        <ClaimSearch from={listUrl(status, page)} />
      </div>
      <nav className="filters" aria-label="청구 상태">
        {STATUSES.map((s) => (
          <Link key={s} to={listUrl(s, 0)} aria-current={s === status ? 'page' : undefined}>
            {STATUS_LABEL[s]}
          </Link>
        ))}
      </nav>

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {!data && !error && <p className="help">불러오는 중입니다.</p>}
      {data?.items.length === 0 && (
        <p className="empty">
          {page === 0 ? `'${STATUS_LABEL[status]}' 상태인 청구가 없습니다.` : '이 페이지에는 청구가 없습니다.'}
        </p>
      )}
      {data && data.items.length > 0 && (
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th scope="col">청구번호</th>
                <th scope="col">상태</th>
                <th scope="col" className="amount">
                  청구 금액
                </th>
                <th scope="col">접수 일시</th>
                <th scope="col">지난 날짜</th>
              </tr>
            </thead>
            <tbody className="num">
              {data.items.map((claim) => {
                const wait = waiting(claim);
                return (
                  <tr key={claim.claimNo}>
                    <td>
                      <Link to={`/claims/${claim.claimNo}`} state={{ from: listUrl(status, page) }}>
                        {claim.claimNo}
                      </Link>
                    </td>
                    <td>
                      <StatusBadge status={claim.status} />
                    </td>
                    <td className="amount">{won(claim.claimAmount)}</td>
                    <td>{dateTime(claim.createdAt)}</td>
                    <td>{wait ? <span className={wait.long ? 'badge badge-wait' : undefined}>{wait.label}</span> : '-'}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      {(page > 0 || data?.hasNext) && (
        <nav className="pager" aria-label="페이지">
          {page > 0 && <Link to={listUrl(status, page - 1)}>이전</Link>}
          <span className="num">{page + 1}페이지</span>
          {data?.hasNext && <Link to={listUrl(status, page + 1)}>다음</Link>}
        </nav>
      )}
    </main>
  );
}

function listUrl(status: ClaimStatus, page: number): string {
  return `/?status=${status}${page > 0 ? `&page=${page}` : ''}`;
}
