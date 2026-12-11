import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { listProjects } from '../api/client';
import type { ProjectSummary } from '../types';
import Spinner from '../components/Spinner';
import ErrorMessage from '../components/ErrorMessage';
import { formatDate } from '../utils/format';

export default function Dashboard() {
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    listProjects()
      .then((data) => {
        if (!cancelled) setProjects(data);
      })
      .catch((e) => {
        if (!cancelled) setError(e?.message ?? 'Failed to load projects');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const totalDeps = projects.reduce((s, p) => s + p.dependencyCount, 0);
  const totalOutdated = projects.reduce((s, p) => s + p.outdatedCount, 0);

  return (
    <section>
      <h1>Dashboard</h1>
      <p className="lead">
        DependencyX analyses Maven <code>pom.xml</code> files, persists the results and
        checks each dependency against the latest versions available on Maven Central.
      </p>

      <div className="stats-grid">
        <div className="stat-card stat-neutral">
          <div className="stat-value">{projects.length}</div>
          <div className="stat-label">Projects</div>
        </div>
        <div className="stat-card stat-neutral">
          <div className="stat-value">{totalDeps}</div>
          <div className="stat-label">Dependencies</div>
        </div>
        <div className={`stat-card ${totalOutdated > 0 ? 'stat-bad' : 'stat-neutral'}`}>
          <div className="stat-value">{totalOutdated}</div>
          <div className="stat-label">Outdated</div>
        </div>
      </div>

      <div className="cta-row">
        <Link className="btn btn-primary" to="/analyze">
          Analyze a pom.xml
        </Link>
        <Link className="btn" to="/projects">
          View all projects
        </Link>
      </div>

      {loading && <Spinner label="Loading projects…" />}
      {error && <ErrorMessage message={error} />}

      {!loading && !error && (
        <div className="card">
          <h2>Recent projects</h2>
          {projects.length === 0 ? (
            <p className="empty">No projects yet. Run your first analysis to get started.</p>
          ) : (
            <ul className="project-list">
              {projects.map((p) => (
                <li key={p.id}>
                  <Link to={`/projects/${p.id}`} className="project-link">
                    <div>
                      <div className="project-name">{p.name}</div>
                      <div className="project-coord">
                        {p.groupId ?? '?'}:{p.artifactId ?? '?'}
                        {p.version ? `:${p.version}` : ''}
                      </div>
                    </div>
                    <div className="project-stats">
                      <span>{p.dependencyCount} deps</span>
                      <span className={p.outdatedCount > 0 ? 'text-bad' : 'text-ok'}>
                        {p.outdatedCount} outdated
                      </span>
                      <span className="muted">{formatDate(p.updatedAt)}</span>
                    </div>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </section>
  );
}
