import { type ClaimStatus, STATUS_LABEL } from '../claim';

export function StatusBadge({ status }: { status: ClaimStatus }) {
  return <span className={`badge badge-${status.toLowerCase().replace('_', '-')}`}>{STATUS_LABEL[status]}</span>;
}
