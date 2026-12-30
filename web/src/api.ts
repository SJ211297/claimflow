/** 서버의 공통 응답 형식(ApiResponse). */
interface ApiResponse<T> {
  success: boolean;
  data: T;
  error: { code: string; message: string } | null;
}

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

export interface LoginUser {
  username: string;
  role: 'CUSTOMER' | 'REVIEWER' | 'ADMIN';
}

// 토큰은 메모리에만 둔다. 새로고침하면 사라지지만 /auth/me로 다시 받는다.
let csrfToken = '';
let onSessionExpired = () => {};

export function setSessionExpiredHandler(handler: () => void) {
  onSessionExpired = handler;
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  let body: ApiResponse<T>;
  let status: number;
  try {
    const response = await fetch(`/api/v1${path}`, init);
    status = response.status;
    body = await response.json();
  } catch {
    // 서버가 꺼져 있으면 연결이 실패하거나, 개발 서버가 JSON이 아닌 오류를 돌려준다.
    throw new ApiError(0, '서버에 연결할 수 없습니다. 잠시 뒤 다시 시도해 주세요.');
  }
  if (!body.success) {
    if (status === 401) {
      onSessionExpired();
    }
    throw new ApiError(status, body.error?.message ?? '요청을 처리하지 못했습니다.');
  }
  return body.data;
}

function keepToken({ csrfToken: token, ...user }: LoginUser & { csrfToken: string }): LoginUser {
  csrfToken = token;
  return user;
}

export function get<T>(path: string): Promise<T> {
  return request<T>(path);
}

export function post<T>(path: string, body?: unknown, headers: Record<string, string> = {}): Promise<T> {
  return request<T>(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrfToken, ...headers },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

export function del(path: string): Promise<void> {
  return request(path, { method: 'DELETE', headers: { 'X-CSRF-TOKEN': csrfToken } });
}

export async function fetchMe(): Promise<LoginUser> {
  return keepToken(await request('/auth/me'));
}

export async function login(username: string, password: string): Promise<LoginUser> {
  // 본문이 URLSearchParams면 브라우저가 폼 형식으로 보낸다. Spring Security의 로그인 필터가 이 형식을 받는다.
  return keepToken(await request('/auth/login', { method: 'POST', body: new URLSearchParams({ username, password }) }));
}

export interface DemoAccount {
  role: LoginUser['role'];
  username: string;
  password: string;
}

/** 공개용 서버가 아니면 비어 있다. */
export function fetchDemoAccounts(): Promise<DemoAccount[]> {
  return get('/auth/demo-accounts');
}

export async function logout(): Promise<void> {
  await post('/auth/logout');
  csrfToken = '';
}
