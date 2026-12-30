import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { App } from './App';
import { AuthProvider } from './auth';
import type { MyClaimDetail, ReviewDetail } from './claim';

const CLAIM_NO = 'CL-20261229-000001';
const LIST = '/api/v1/review/claims?status=UNDER_REVIEW&page=0';
const DETAIL = `/api/v1/review/claims/${CLAIM_NO}`;
const REVIEWER = { username: 'reviewer1', role: 'REVIEWER', csrfToken: 'token-1' };

const underReview: ReviewDetail = {
  claimNo: CLAIM_NO,
  status: 'UNDER_REVIEW',
  claimAmount: 500000,
  approvedAmount: null,
  createdAt: '2026-12-29T16:41:23.19',
  customer: { name: '김*상', rrn: '900230-1******', phone: '010-****-0001' },
  approvalLimit: 500000,
  nextStatuses: ['DOC_REQUESTED', 'APPROVED', 'REJECTED'],
  documents: [{ docType: 'DIAGNOSIS', source: 'HOSPITAL', receivedAt: '2026-12-29T16:42:00' }],
  history: [{ toStatus: 'UNDER_REVIEW', actor: 'reviewer1', reason: null, changedAt: '2026-12-29T16:43:00' }],
};
const approved: ReviewDetail = { ...underReview, status: 'APPROVED', approvedAmount: 450000, nextStatuses: ['PAID'] };

type Reply = [status: number, body: unknown];
const ok = (data: unknown): Reply => [200, { success: true, data, error: null }];
const fail = (status: number, message: string): Reply => [status, { success: false, data: null, error: { code: 'X', message } }];

/** 주소마다 돌려줄 응답을 순서대로 정한다. 마지막 응답은 계속 쓴다. */
function mockServer(replies: Record<string, Reply[]>) {
  const fetchMock = vi.fn(async (url: string, _init?: RequestInit) => {
    const queue = replies[url];
    if (!queue) {
      throw new Error(`예상하지 못한 요청: ${url}`);
    }
    const [status, body] = queue.length > 1 ? queue.shift()! : queue[0];
    return new Response(JSON.stringify(body), { status });
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

function open(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider>
        <App />
      </AuthProvider>
    </MemoryRouter>,
  );
  return userEvent.setup();
}

afterEach(cleanup);

describe('로그인', () => {
  it('실패하면 이유를 보여 주고, 성공하면 목록에서 상세로 들어갈 수 있다', async () => {
    mockServer({
      '/api/v1/auth/me': [fail(401, '로그인이 필요합니다.')],
      '/api/v1/auth/login': [fail(401, '아이디 또는 비밀번호가 올바르지 않습니다.'), ok(REVIEWER)],
      [LIST]: [ok({ items: [underReview], page: 0, hasNext: false })],
      [DETAIL]: [ok(underReview)],
    });
    const user = open('/');

    await user.type(await screen.findByLabelText('아이디'), 'reviewer1');
    await user.type(screen.getByLabelText('비밀번호'), 'pw');
    await user.click(screen.getByRole('button', { name: '로그인' }));
    expect((await screen.findByRole('alert')).textContent).toContain('올바르지 않습니다');

    await user.click(screen.getByRole('button', { name: '로그인' }));
    await user.click(await screen.findByRole('link', { name: CLAIM_NO }));

    expect(await screen.findByText('900230-1******')).toBeTruthy();
    expect(screen.getByText('진단서')).toBeTruthy();
  });

  it('체험 계정을 알려 주는 서버면 역할을 골라 버튼 한 번으로 로그인한다', async () => {
    const fetchMock = mockServer({
      '/api/v1/auth/me': [fail(401, '로그인이 필요합니다.')],
      '/api/v1/auth/demo-accounts': [
        ok([
          { role: 'CUSTOMER', username: 'customer1', password: 'open-pw' },
          { role: 'REVIEWER', username: 'reviewer1', password: 'open-pw' },
        ]),
      ],
      '/api/v1/auth/login': [ok(REVIEWER)],
      [LIST]: [ok({ items: [underReview], page: 0, hasNext: false })],
    });
    const user = open('/');

    await user.click(await screen.findByRole('button', { name: '심사자로 체험' }));

    expect(await screen.findByRole('link', { name: CLAIM_NO })).toBeTruthy();
    const [, init] = fetchMock.mock.calls.find(([url]) => url.endsWith('/login'))!;
    expect(String(init!.body)).toBe('username=reviewer1&password=open-pw');
  });

  it('체험 계정이 없는 서버면 안내를 보여 주지 않는다', async () => {
    const fetchMock = mockServer({
      '/api/v1/auth/me': [fail(401, '로그인이 필요합니다.')],
      '/api/v1/auth/demo-accounts': [ok([])],
    });
    open('/');

    await screen.findByLabelText('아이디');
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    expect(screen.queryByText('가입 없이 둘러보기')).toBeNull();
  });

  it('관리자에게는 안내만 보여 주고 청구를 조회하지 않는다', async () => {
    const fetchMock = mockServer({ '/api/v1/auth/me': [ok({ ...REVIEWER, role: 'ADMIN' })] });
    open('/');

    expect(await screen.findByText('관리자용 화면은 없습니다')).toBeTruthy();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('보는 중에 세션이 끝나면 로그인 화면으로 돌아간다', async () => {
    mockServer({ '/api/v1/auth/me': [ok(REVIEWER)], [LIST]: [fail(401, '로그인이 필요합니다.')] });
    open('/');

    expect(await screen.findByLabelText('비밀번호')).toBeTruthy();
  });
});

describe('청구번호로 찾기', () => {
  it('형식이 틀리면 알려 주고, 맞으면 상세로 이동한다', async () => {
    mockServer({
      '/api/v1/auth/me': [ok(REVIEWER)],
      [LIST]: [ok({ items: [], page: 0, hasNext: false })],
      [DETAIL]: [ok(underReview)],
    });
    const user = open('/');

    const input = await screen.findByLabelText('청구번호로 찾기');
    await user.type(input, '000001{Enter}');
    expect(screen.getByRole('alert').textContent).toContain('형식으로 입력');

    await user.clear(input);
    await user.type(input, ` ${CLAIM_NO.toLowerCase()} {Enter}`);
    expect(await screen.findByRole('heading', { name: CLAIM_NO })).toBeTruthy();
  });

  it('없는 청구면 이유를 보여 준다', async () => {
    mockServer({ '/api/v1/auth/me': [ok(REVIEWER)], [DETAIL]: [fail(404, '청구를 찾을 수 없습니다')] });
    open(`/claims/${CLAIM_NO}`);

    expect((await screen.findByRole('alert')).textContent).toBe('청구를 찾을 수 없습니다');
  });
});

describe('심사 처리', () => {
  it('한도를 넘는 금액은 보내지 않고, 올바른 금액은 CSRF 토큰과 함께 보낸다', async () => {
    const fetchMock = mockServer({
      '/api/v1/auth/me': [ok(REVIEWER)],
      [DETAIL]: [ok(underReview), ok(approved)],
      [`${DETAIL}/approve`]: [ok(approved)],
    });
    const user = open(`/claims/${CLAIM_NO}`);

    await user.click(await screen.findByLabelText('승인'));
    const amount = screen.getByLabelText('승인 금액(원)');
    await user.type(amount, '500001');
    await user.click(screen.getByRole('button', { name: '500,001원 승인' }));
    expect(screen.getByRole('alert').textContent).toBe('최대 500,000원까지 승인할 수 있습니다.');
    expect(fetchMock).toHaveBeenCalledTimes(2);

    await user.clear(amount);
    await user.type(amount, '450000');
    await user.click(screen.getByRole('button', { name: '450,000원 승인' }));

    expect(await screen.findByText('승인했습니다.')).toBeTruthy();
    expect(await screen.findByText('승인이 끝났습니다. 다음 정산 때 지급됩니다.')).toBeTruthy();
    const [, init] = fetchMock.mock.calls.find(([url]) => url.endsWith('/approve'))!;
    expect(init!.body).toBe('{"approvedAmount":450000}');
    expect((init!.headers as Record<string, string>)['X-CSRF-TOKEN']).toBe('token-1');
  });

  it('부지급은 사유가 있어야 보낼 수 있다', async () => {
    const fetchMock = mockServer({ '/api/v1/auth/me': [ok(REVIEWER)], [DETAIL]: [ok(underReview)] });
    const user = open(`/claims/${CLAIM_NO}`);

    await user.click(await screen.findByLabelText('부지급'));
    await user.type(screen.getByLabelText('부지급 사유'), '   ');
    await user.click(screen.getByRole('button', { name: '부지급' }));

    expect(screen.getByRole('alert').textContent).toBe('사유를 입력해 주세요.');
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it('다른 심사자가 먼저 처리했으면 알려 주고 바뀐 내용을 다시 불러온다', async () => {
    mockServer({
      '/api/v1/auth/me': [ok(REVIEWER)],
      [DETAIL]: [ok(underReview), ok(approved)],
      [`${DETAIL}/reject`]: [fail(409, '버전 충돌')],
    });
    const user = open(`/claims/${CLAIM_NO}`);

    await user.click(await screen.findByLabelText('부지급'));
    await user.type(screen.getByLabelText('부지급 사유'), '보장 제외');
    await user.click(screen.getByRole('button', { name: '부지급' }));

    expect(await screen.findByText(/다른 심사자가 먼저 처리한 청구입니다/)).toBeTruthy();
    await waitFor(() => expect(screen.queryByLabelText('부지급')).toBeNull());
  });

  it('서버가 허용하지 않은 처리는 버튼을 보여 주지 않는다', async () => {
    mockServer({
      '/api/v1/auth/me': [ok(REVIEWER)],
      [DETAIL]: [ok({ ...underReview, status: 'DOC_REQUESTED', nextStatuses: ['UNDER_REVIEW'] })],
    });
    open(`/claims/${CLAIM_NO}`);

    expect(await screen.findByRole('button', { name: '심사 시작' })).toBeTruthy();
    expect(screen.queryByLabelText('승인')).toBeNull();
  });
});

describe('고객 화면', () => {
  const CUSTOMER = { username: 'customer1', role: 'CUSTOMER', csrfToken: 'token-2' };
  const POLICY = { id: 1, productCode: 'HEALTH-STANDARD-01', coverageAmount: 50000000, active: true };
  const MY_DETAIL = `/api/v1/claims/${CLAIM_NO}`;
  const received: MyClaimDetail = {
    claimNo: CLAIM_NO,
    status: 'RECEIVED',
    claimAmount: 184300,
    approvedAmount: null,
    createdAt: '2026-12-29T16:41:23.19',
    customer: { name: '김*상', rrn: '900230-1******', phone: '010-****-0001' },
    canSubmitDocument: true,
    documents: [],
    history: [{ status: 'RECEIVED', reason: null, changedAt: '2026-12-29T16:41:23.19' }],
  };

  it('목록에서 상세로 들어갈 수 있고, 심사 처리 버튼은 없다', async () => {
    mockServer({
      '/api/v1/auth/me': [ok(CUSTOMER)],
      '/api/v1/claims?page=0': [ok({ items: [received], page: 0, hasNext: false })],
      [MY_DETAIL]: [ok(received)],
    });
    const user = open('/');

    await user.click(await screen.findByRole('link', { name: /184,300원/ }));

    expect(await screen.findByRole('heading', { name: '진행 과정' })).toBeTruthy();
    expect(screen.queryByText('심사 처리')).toBeNull();
  });

  it('응답을 못 받고 다시 누르면 같은 키를 보내고, 접수되면 상세로 간다', async () => {
    const fetchMock = mockServer({
      '/api/v1/auth/me': [ok(CUSTOMER)],
      '/api/v1/policies': [ok([POLICY])],
      '/api/v1/claims': [fail(500, '잠시 뒤 다시 시도해 주세요.'), ok(received)],
      [MY_DETAIL]: [ok(received)],
    });
    const user = open('/new');

    await user.type(await screen.findByLabelText('청구 금액(원)'), '184300');
    await user.click(screen.getByRole('button', { name: '184,300원 청구하기' }));
    await screen.findByRole('alert');
    await user.click(screen.getByRole('button', { name: '184,300원 청구하기' }));

    expect(await screen.findByText('청구를 접수했습니다.')).toBeTruthy();
    const sent = claimPosts(fetchMock);
    expect(sent.map(([, init]) => init!.body)).toEqual(Array(2).fill('{"policyId":1,"claimAmount":184300}'));
    expect(sent[0][1]!.headers).toMatchObject({ 'X-CSRF-TOKEN': 'token-2', 'Idempotency-Key': expect.stringMatching(/.{36}/) });
    expect(keyOf(sent[1])).toBe(keyOf(sent[0]));
  });

  it('금액을 고쳐서 다시 보내면 다른 청구이므로 새 키를 쓴다', async () => {
    const fetchMock = mockServer({
      '/api/v1/auth/me': [ok(CUSTOMER)],
      '/api/v1/policies': [ok([POLICY])],
      '/api/v1/claims': [fail(500, '오류')],
    });
    const user = open('/new');

    const amount = await screen.findByLabelText('청구 금액(원)');
    await user.type(amount, '1000');
    await user.click(screen.getByRole('button', { name: '1,000원 청구하기' }));
    await screen.findByRole('alert');
    await user.type(amount, '0');
    await user.click(screen.getByRole('button', { name: '10,000원 청구하기' }));

    await waitFor(() => expect(claimPosts(fetchMock)).toHaveLength(2));
    const [first, second] = claimPosts(fetchMock);
    expect(keyOf(second)).not.toBe(keyOf(first));
  });

  it('계약을 고르지 않았거나 금액이 없으면 보내지 않는다', async () => {
    const fetchMock = mockServer({
      '/api/v1/auth/me': [ok(CUSTOMER)],
      '/api/v1/policies': [ok([POLICY, { ...POLICY, id: 2, productCode: 'HEALTH-PREMIUM-01' }, { ...POLICY, id: 3, productCode: 'OLD', active: false }])],
    });
    const user = open('/new');

    await user.click(await screen.findByRole('button', { name: '청구하기' }));
    expect(screen.getByRole('alert').textContent).toBe('계약을 골라 주세요.');
    expect((screen.getByLabelText(/OLD/) as HTMLInputElement).disabled).toBe(true);

    await user.click(screen.getByLabelText(/건강보험 고급형/));
    await user.click(screen.getByRole('button', { name: '청구하기' }));
    expect(screen.getByRole('alert').textContent).toBe('청구 금액을 입력해 주세요.');
    expect(claimPosts(fetchMock)).toHaveLength(0);
  });

  it('보완 요청 사유를 보고 서류를 내면 목록에 나타난다', async () => {
    const requested: MyClaimDetail = {
      ...received,
      status: 'DOC_REQUESTED',
      history: [...received.history, { status: 'DOC_REQUESTED', reason: '영수증이 필요합니다', changedAt: '2026-12-29T17:00:00' }],
    };
    const submitted = { ...requested, documents: [{ docType: 'RECEIPT', source: 'CUSTOMER', receivedAt: '2026-12-29T18:00:00' }] };
    const fetchMock = mockServer({
      '/api/v1/auth/me': [ok(CUSTOMER)],
      [MY_DETAIL]: [ok(requested), ok(submitted)],
      [`${MY_DETAIL}/documents`]: [ok(null)],
    });
    const user = open(`/claims/${CLAIM_NO}`);

    expect(await screen.findByText('영수증이 필요합니다')).toBeTruthy();
    await user.selectOptions(screen.getByLabelText('제출할 서류'), '진료비 영수증');
    await user.click(screen.getByRole('button', { name: '서류 제출' }));

    expect(await screen.findByText('고객 제출')).toBeTruthy();
    const [, init] = fetchMock.mock.calls.find(([url]) => url.endsWith('/documents'))!;
    expect(init!.body).toBe('{"docType":"RECEIPT"}');
  });

  it('서버가 받지 않는 상태면 서류 제출 칸을 보여 주지 않는다', async () => {
    mockServer({ '/api/v1/auth/me': [ok(CUSTOMER)], [MY_DETAIL]: [ok({ ...received, status: 'PAID', canSubmitDocument: false })] });
    open(`/claims/${CLAIM_NO}`);

    expect(await screen.findByText('보험금을 지급했습니다.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: '서류 제출' })).toBeNull();
  });

  it('AI 비서용 토큰을 만들면 연결 명령어를 한 번 보여 주고, 끊으면 목록에서 사라진다', async () => {
    const token = { id: 7, name: '내 노트북', expiresAt: '2027-01-29T10:00:00', lastUsedAt: null };
    const fetchMock = mockServer({
      '/api/v1/auth/me': [ok(CUSTOMER)],
      '/api/v1/agent-tokens': [ok([]), ok({ token: 'cfa_secret' }), ok([token]), ok([])],
      '/api/v1/agent-tokens/7': [ok(null)],
    });
    vi.stubGlobal('confirm', () => true);
    const user = open('/agent');

    await screen.findByText('연결한 AI 비서가 없습니다.');
    await user.click(screen.getByRole('button', { name: '토큰 만들기' }));
    expect(screen.getByRole('alert').textContent).toBe('이름을 입력해 주세요.');
    expect(fetchMock).toHaveBeenCalledTimes(2);

    await user.type(screen.getByLabelText('이름'), ' 내 노트북 {Enter}');
    expect((await screen.findByText(/claude mcp add/)).textContent).toContain('/mcp --header "Authorization: Bearer cfa_secret"');
    expect(fetchMock.mock.calls[2][1]!.body).toBe('{"name":"내 노트북"}');

    await user.click(await screen.findByRole('button', { name: '내 노트북 연결 끊기' }));
    expect(await screen.findByText('연결한 AI 비서가 없습니다.')).toBeTruthy();
    expect(fetchMock.mock.calls[4][1]).toMatchObject({ method: 'DELETE', headers: { 'X-CSRF-TOKEN': 'token-2' } });
  });

  it('토큰을 더 만들 수 없으면 이유를 보여 주고, 끊기를 취소하면 요청하지 않는다', async () => {
    const token = { id: 7, name: '내 노트북', expiresAt: '2027-01-29T10:00:00', lastUsedAt: '2026-12-30T09:00:00' };
    const fetchMock = mockServer({
      '/api/v1/auth/me': [ok(CUSTOMER)],
      '/api/v1/agent-tokens': [ok([token]), fail(422, '토큰은 5개까지 만들 수 있습니다.')],
    });
    vi.stubGlobal('confirm', () => false);
    const user = open('/agent');

    await user.click(await screen.findByRole('button', { name: '내 노트북 연결 끊기' }));
    expect(fetchMock).toHaveBeenCalledTimes(2);

    await user.type(screen.getByLabelText('이름'), '하나 더{Enter}');
    expect((await screen.findByRole('alert')).textContent).toBe('토큰은 5개까지 만들 수 있습니다.');
    expect(screen.queryByText(/claude mcp add/)).toBeNull();
  });

  type Call = [url: string, init?: RequestInit];
  const claimPosts = (fetchMock: ReturnType<typeof mockServer>) =>
    fetchMock.mock.calls.filter(([url]) => url === '/api/v1/claims') as Call[];
  const keyOf = ([, init]: Call) => (init!.headers as Record<string, string>)['Idempotency-Key'];
});
