export const STATUSES = ['RECEIVED', 'DOC_REQUESTED', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'PAID'] as const;
export type ClaimStatus = (typeof STATUSES)[number];

export const STATUS_LABEL: Record<ClaimStatus, string> = {
  RECEIVED: '접수',
  DOC_REQUESTED: '서류 보완',
  UNDER_REVIEW: '심사 중',
  APPROVED: '승인',
  REJECTED: '부지급',
  PAID: '지급 완료',
};

export const DOCUMENT_LABEL: Record<string, string> = {
  DIAGNOSIS: '진단서',
  RECEIPT: '진료비 영수증',
  ADMISSION_CERTIFICATE: '입퇴원 확인서',
  ETC: '기타 서류',
};

export const SOURCE_LABEL: Record<string, string> = { CUSTOMER: '고객 제출', HOSPITAL: '병원 제공' };

export const PRODUCT_LABEL: Record<string, string> = {
  'HEALTH-STANDARD-01': '건강보험 표준형',
  'HEALTH-PREMIUM-01': '건강보험 고급형',
};

export interface Policy {
  id: number;
  productCode: string;
  coverageAmount: number;
  active: boolean;
}

export interface Claim {
  claimNo: string;
  status: ClaimStatus;
  claimAmount: number;
  approvedAmount: number | null;
  createdAt: string;
}

export interface ClaimPage {
  items: Claim[];
  page: number;
  hasNext: boolean;
}

export interface SubmittedDocument {
  docType: string;
  source: string;
  receivedAt: string;
}

/** 고객이 보는 상세. 누가 심사했는지는 서버가 보내지 않는다. */
export interface MyClaimDetail extends Claim {
  customer: { name: string; rrn: string | null; phone: string };
  canSubmitDocument: boolean;
  documents: SubmittedDocument[];
  history: { status: ClaimStatus; reason: string | null; changedAt: string }[];
}

export interface ReviewDetail extends Claim {
  /** 서버가 이미 가려서 보낸 값이다. 화면은 원본을 받지 않는다. */
  customer: { name: string; rrn: string | null; phone: string };
  approvalLimit: number;
  nextStatuses: ClaimStatus[];
  documents: SubmittedDocument[];
  history: { toStatus: ClaimStatus; actor: string; reason: string | null; changedAt: string }[];
}

export function won(amount: number): string {
  return `${amount.toLocaleString('ko-KR')}원`;
}

/** 서버 시각은 시간대 표시가 없는 한국 시각이다. 날짜로 바꾸지 않고 그대로 잘라 보여 준다. */
export function dateTime(value: string): string {
  return value.slice(0, 16).replace('T', ' ').replaceAll('-', '.');
}

/** 이만큼 지나도 결정되지 않은 청구는 목록에서 강조한다. */
const LONG_WAIT_DAYS = 3;

/** 접수한 뒤 며칠째 결정을 기다리는지. 이미 결정된 청구는 기다리는 것이 아니므로 null이다. */
export function waiting(claim: Claim, now = new Date()): { label: string; long: boolean } | null {
  if (!['RECEIVED', 'DOC_REQUESTED', 'UNDER_REVIEW'].includes(claim.status)) {
    return null;
  }
  // 24시간 단위가 아니라 날짜로 센다. 어제 저녁에 접수했으면 오늘 아침에는 '1일 지남'이다.
  const [year, month, day] = claim.createdAt.slice(0, 10).split('-').map(Number);
  const today = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate());
  const days = Math.round((today - Date.UTC(year, month - 1, day)) / 86_400_000);
  return { label: days <= 0 ? '오늘 접수' : `${days}일 지남`, long: days >= LONG_WAIT_DAYS };
}

/** 검색창에 붙여 넣은 값을 청구번호로 바꾼다. 형식이 다르면 null이다. */
export function parseClaimNo(input: string): string | null {
  const claimNo = input.trim().toUpperCase();
  return /^CL-\d{8}-\d{6,}$/.test(claimNo) ? claimNo : null;
}

/** 승인 금액이 잘못됐으면 이유를 돌려준다. 서버도 같은 검사를 하며, 여기서는 보내기 전에 미리 알려 준다. */
export function approvalError(amount: number, limit: number): string | null {
  if (amount <= 0) {
    return '승인 금액을 입력해 주세요.';
  }
  return amount > limit ? `최대 ${won(limit)}까지 승인할 수 있습니다.` : null;
}
