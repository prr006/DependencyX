import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { deleteProject, listProjects } from '../api/client';
import type { ProjectSummary } from '../types';
import Spinner from '../components/Spinner';
import ErrorMessage from '../components/ErrorMessage';
import { formatDate } from '../utils/format';

export default function Projects() {
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  function load() {
    setLoading(true);
    setError(null);
    listProjects()
      .then(setProjects)
      .catch((e) => setError(e?.message ?? 'Failed to load projects'))
      .finally(() => setLoading(false));
  }

  useEffect(load, []);

  async function handleDelete(id: number, projectName: string) {
    if (!window.confirm(`Delete project "${projectName}" and its dependencies?`)) {
      return;
    }
    try {
      await deleteProject(id);
      setProjects((prev) => prev.filter((p) => p.id !== id));
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Delete failed');
    }
  }

  return (
    <section>
      <h1>Projects</h1>
      <p className="lead">All analysed projects stored in the database.</p>

      {loading && <Spinner label="Loading…" />}
      {error && <ErrorMessage message={error} />}

      {!loading && !error && (
        <div className="card">
          {projects.length === 0 ? (
            <p className="empty">
              No projects yet. <Link to="/analyze">Analyze a pom.xml</Link> to create one.
            </p>
          ) : (
            <table className="dep-table">
              <thead>
                <tr>
                  <th>Name</th>
                  <th>Coordinates</th>
                  <th>Deps</th>
                  <th>Outdated</th>
                  <th>Updated</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {projects.map((p) => (
                  <tr key={p.id}>
                    <td>
                      <Link to={`/projects/${p.id}`}>{p.name}</Link>
                    </td>
                    <td>
                      {p.groupId}:{p.artifactId}
                      {p.version ? `:${p.version}` : ''}
                    </td>
                    <td>{p.dependencyCount}</td>
                    <td className={p.outdatedCount > 0 ? 'text-bad' : 'text-ok'}>
                      {p.outdatedCount}
                    </td>
                    <td className="muted">{formatDate(p.updatedAt)}</td>
                    <td>
                      <button
                        className="btn btn-danger btn-sm"
                        onClick={() => handleDelete(p.id, p.name)}
                      >
                        Delete
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </section>
  );
}
