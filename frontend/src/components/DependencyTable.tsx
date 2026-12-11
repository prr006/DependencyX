import { useMemo, useState } from 'react';
import type { Dependency, DependencyStatus } from '../types';
import StatusBadge from './StatusBadge';
import { coordinates, statusLabel } from '../utils/format';

type SortKey = 'artifact' | 'status' | 'declared' | 'latest';
type StatusFilter = DependencyStatus | 'ALL';
type CategoryFilter = 'ALL' | 'DEPENDENCY' | 'PLUGIN';

const STATUS_ORDER: Record<DependencyStatus, number> = {
  OUTDATED: 0,
  SNAPSHOT: 1,
  UNKNOWN: 2,
  MANAGED: 3,
  UP_TO_DATE: 4,
};

export default function DependencyTable({ dependencies }: { dependencies: Dependency[] }) {
  const [query, setQuery] = useState('');
  const [status, setStatus] = useState<StatusFilter>('ALL');
  const [category, setCategory] = useState<CategoryFilter>('ALL');
  const [sort, setSort] = useState<SortKey>('artifact');

  const filtered = useMemo(() => {
    const needle = query.trim().toLowerCase();
    const rows = dependencies.filter((dep) => {
      if (status !== 'ALL' && dep.status !== status) {
        return false;
      }
      if (category !== 'ALL' && dep.category !== category) {
        return false;
      }
      if (!needle) {
        return true;
      }
      return [
        dep.groupId,
        dep.artifactId,
        dep.version,
        dep.latestVersion,
        dep.scope,
        dep.type,
        dep.classifier,
      ]
        .filter((value): value is string => typeof value === 'string')
        .some((value) => value.toLowerCase().includes(needle));
    });

    return [...rows].sort((a, b) => {
      switch (sort) {
        case 'status':
          return STATUS_ORDER[a.status] - STATUS_ORDER[b.status] ||
            coordinates(a).localeCompare(coordinates(b), undefined, { numeric: true });
        case 'declared':
          return (a.version ?? '').localeCompare(b.version ?? '', undefined, { numeric: true });
        case 'latest':
          return (a.latestVersion ?? '').localeCompare(b.latestVersion ?? '', undefined, {
            numeric: true,
          });
        case 'artifact':
        default:
          return coordinates(a).localeCompare(coordinates(b), undefined, { numeric: true });
      }
    });
  }, [dependencies, query, status, category, sort]);

  if (!dependencies || dependencies.length === 0) {
    return <p className="empty">No dependencies were found in this pom.xml.</p>;
  }

  const hasFilters = query.trim().length > 0 || status !== 'ALL' || category !== 'ALL';

  function clearFilters() {
    setQuery('');
    setStatus('ALL');
    setCategory('ALL');
  }

  return (
    <div className="dependency-results">
      <div className="table-toolbar">
        <label className="search-control">
          <span className="sr-only">Search dependencies</span>
          <input
            type="search"
            aria-label="Search dependencies"
            placeholder="Search group, artifact, version…"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
        </label>

        <label className="compact-control">
          <span>Status</span>
          <select
            aria-label="Filter by status"
            value={status}
            onChange={(event) => setStatus(event.target.value as StatusFilter)}
          >
            <option value="ALL">All statuses</option>
            <option value="OUTDATED">Outdated</option>
            <option value="UP_TO_DATE">Up to date</option>
            <option value="SNAPSHOT">Snapshot</option>
            <option value="UNKNOWN">Unknown</option>
            <option value="MANAGED">Managed</option>
          </select>
        </label>

        <label className="compact-control">
          <span>Type</span>
          <select
            aria-label="Filter by type"
            value={category}
            onChange={(event) => setCategory(event.target.value as CategoryFilter)}
          >
            <option value="ALL">All artifacts</option>
            <option value="DEPENDENCY">Dependencies</option>
            <option value="PLUGIN">Plugins</option>
          </select>
        </label>

        <label className="compact-control">
          <span>Sort</span>
          <select
            aria-label="Sort dependencies"
            value={sort}
            onChange={(event) => setSort(event.target.value as SortKey)}
          >
            <option value="artifact">Artifact</option>
            <option value="status">Status</option>
            <option value="declared">Declared version</option>
            <option value="latest">Latest version</option>
          </select>
        </label>
      </div>

      <div className="table-summary">
        <span>
          Showing {filtered.length} of {dependencies.length}
        </span>
        {hasFilters && (
          <button type="button" className="link-button" onClick={clearFilters}>
            Clear filters
          </button>
        )}
      </div>

      {filtered.length === 0 ? (
        <p className="empty">No dependencies match the current filters.</p>
      ) : (
        <div className="table-wrap">
          <table className="dep-table" aria-label="Dependencies">
            <thead>
              <tr>
                <th scope="col">Artifact</th>
                <th scope="col">Scope</th>
                <th scope="col">Declared</th>
                <th scope="col">Latest</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {filtered.map((dep, index) => (
                <tr key={dep.id ?? `${dep.groupId}:${dep.artifactId}:${index}`}
                    className={dep.outdated ? 'row-outdated' : ''}>
                  <td>
                    <div className="coord">{coordinates(dep)}</div>
                    <div className="coord-meta">
                      {dep.category === 'PLUGIN' ? 'build plugin' : 'dependency'}
                      {dep.optional ? ' · optional' : ''}
                      {dep.classifier ? ` · ${dep.classifier}` : ''} · {dep.type}
                    </div>
                  </td>
                  <td>{dep.scope}</td>
                  <td className="version-cell">{dep.version ?? '—'}</td>
                  <td className="version-cell">{dep.latestVersion ?? '—'}</td>
                  <td>
                    <StatusBadge status={dep.status} />
                    {dep.lookupError ? (
                      <div className="lookup-error" title={dep.lookupError}>
                        ⚠ {statusLabel(dep.status) === 'Unknown' ? 'metadata unavailable' : 'lookup issue'}
                      </div>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
