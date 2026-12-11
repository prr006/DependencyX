import type { Dependency } from '../types';
import StatusBadge from './StatusBadge';
import { coordinates } from '../utils/format';

export default function DependencyTable({ dependencies }: { dependencies: Dependency[] }) {
  if (!dependencies || dependencies.length === 0) {
    return <p className="empty">No dependencies were found in this pom.xml.</p>;
  }

  return (
    <div className="table-wrap">
      <table className="dep-table">
        <thead>
          <tr>
            <th>Artifact</th>
            <th>Scope</th>
            <th>Declared</th>
            <th>Latest</th>
            <th>Status</th>
          </tr>
        </thead>
        <tbody>
          {dependencies.map((dep, idx) => (
            <tr key={dep.id ?? idx} className={dep.outdated ? 'row-outdated' : ''}>
              <td>
                <div className="coord">{coordinates(dep)}</div>
                <div className="coord-meta">
                  {dep.category}
                  {dep.classifier ? ` · ${dep.classifier}` : ''} · {dep.type}
                </div>
              </td>
              <td>{dep.scope}</td>
              <td>{dep.version ?? '—'}</td>
              <td>{dep.latestVersion ?? '—'}</td>
              <td>
                <StatusBadge status={dep.status} />
                {dep.lookupError ? (
                  <div className="lookup-error" title={dep.lookupError}>
                    ⚠ metadata unavailable
                  </div>
                ) : null}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
