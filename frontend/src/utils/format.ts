import type { DependencyStatus } from '../types';

/** Human-friendly label for a dependency status. */
export function statusLabel(status: DependencyStatus): string {
  switch (status) {
    case 'UP_TO_DATE':
      return 'Up to date';
    case 'OUTDATED':
      return 'Outdated';
    case 'SNAPSHOT':
      return 'Snapshot';
    case 'UNKNOWN':
      return 'Unknown';
    case 'MANAGED':
      return 'Managed';
    default:
      return status;
  }
}

/** CSS class suffix used for the status badge colour. */
export function statusClass(status: DependencyStatus): string {
  switch (status) {
    case 'UP_TO_DATE':
      return 'ok';
    case 'OUTDATED':
      return 'bad';
    case 'SNAPSHOT':
      return 'warn';
    case 'UNKNOWN':
      return 'unknown';
    case 'MANAGED':
      return 'muted';
    default:
      return 'muted';
  }
}

/** Format an ISO timestamp for display, falling back to a dash. */
export function formatDate(iso: string | null | undefined): string {
  if (!iso) {
    return '—';
  }
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) {
    return iso;
  }
  return d.toLocaleString();
}

/** Render a coordinate string, tolerating null parts. */
export function coordinates(dep: {
  groupId: string | null;
  artifactId: string | null;
  version: string | null;
}): string {
  const g = dep.groupId ?? '?';
  const a = dep.artifactId ?? '?';
  return dep.version ? `${g}:${a}:${dep.version}` : `${g}:${a}`;
}
