import { expect, it } from 'vitest';

import { type Claim, waiting } from './claim';

const claim = (createdAt: string, status: Claim['status'] = 'UNDER_REVIEW'): Claim => ({
  claimNo: 'CL-20261229-000001',
  status,
  claimAmount: 1000,
  approvedAmount: null,
  createdAt,
});
const now = new Date(2027, 0, 1, 9, 0); // 2027년 1월 1일 오전 9시

it.each([
  ['2027-01-01T08:00:00', '오늘 접수', false],
  ['2026-12-31T23:59:00', '1일 지남', false],
  ['2026-12-30T00:00:00', '2일 지남', false],
  ['2026-12-29T23:59:00', '3일 지남', true],
])('%s에 접수한 청구는 %s', (createdAt, label, long) => {
  expect(waiting(claim(createdAt), now)).toEqual({ label, long });
});

it('결정이 끝난 청구는 기다린 날짜를 세지 않는다', () => {
  expect(waiting(claim('2026-12-01T00:00:00', 'APPROVED'), now)).toBeNull();
});
