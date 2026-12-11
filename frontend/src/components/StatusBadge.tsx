import type { DependencyStatus } from '../types';
import { statusClass, statusLabel } from '../utils/format';

export default function StatusBadge({ status }: { status: DependencyStatus }) {
  return <span className={`badge badge-${statusClass(status)}`}>{statusLabel(status)}</span>;
}
