import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getApiErrorMessage, listProjects } from '../api/client';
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
      .catch((requestError) => {
        if (!cancelled) {
          setError(getApiErrorMessage(requestError, 'Failed to load projects.'));
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const totalDeps = projects.reduce((sum, project) => sum + project.dependencyCount, 0);
  const totalOutdated = projects.reduce((sum, project) => sum + project.outdatedCount, 0);
  const totalUpToDate = projects.reduce((sum, project) => sum + project.upToDateCount, 0);
  const totalUnknown = projects.reduce((sum, project) => sum + project.unknownCount, 0);
  const recentProjects = projects.slice(0, 5);

  return (
    <section>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Overview</p>
          <h1>Dashboard</h1>
          <p className="lead">
            DependencyX analyses Maven <code>pom.xml</code> files, persists the results and
            checks each artifact against the latest versions available on Maven Central.
          </p>
        </div>
        <Link className="btn btn-primary" to="/analyze">
          Analyze a pom.xml
        </Link>
      </div>

      <div className="stats-grid dashboard-stats" aria-label="Dependency statistics">
        <div className="stat-card stat-neutral">
          <div className="stat-value">{projects.length}</div>
          <div className="stat-label">Projects</div>
        </div>
        <div className="stat-card stat-neutral">
          <div className="stat-value">{totalDeps}</div>
          <div className="stat-label">Artifacts</div>
        </div>
        <div className={`stat-card ${totalOutdated > 0 ? 'stat-bad' : 'stat-neutral'}`}>
          <div className="stat-value">{totalOutdated}</div>
          <div className="stat-label">Outdated</div>
        </div>
        <div className={`stat-card ${totalUpToDate > 0 ? 'stat-ok' : 'stat-neutral'}`}>
          <div className="stat-value">{totalUpToDate}</div>
          <div className="stat-label">Up to date</div>
        </div>
        <div className={`stat-card ${totalUnknown > 0 ? 'stat-unknown' : 'stat-neutral'}`}>
          <div className="stat-value">{totalUnknown}</div>
          <div className="stat-label">Unknown</div>
        </div>
      </div>

      <div className="cta-row">
        <Link className="btn" to="/projects">
          View all projects
        </Link>
        <Link className="btn btn-ghost" to="/about">
          How it works
        </Link>
      </div>

      {loading && <Spinner label="Loading projects…" />}
      {error && <ErrorMessage message={error} />}

      {!loading && !error && (
        <div className="card">
          <div className="card-heading">
            <div>
              <h2>Recent projects</h2>
              <p className="muted">The five most recently analysed projects.</p>
            </div>
            {projects.length > recentProjects.length && (
              <Link className="text-link" to="/projects">
                View all {projects.length}
              </Link>
            )}
          </div>

          {projects.length === 0 ? (
            <div className="empty-state">
              <p className="empty">No projects yet. Run your first analysis to get started.</p>
              <Link className="btn btn-primary" to="/analyze">
                Analyze your first pom.xml
              </Link>
            </div>
          ) : (
            <ul className="project-list">
              {recentProjects.map((project) => (
                <li key={project.id}>
                  <Link to={`/projects/${project.id}`} className="project-link">
                    <div>
                      <div className="project-name">{project.name}</div>
                      <div className="project-coord">
                        {project.groupId ?? '?'}:{project.artifactId ?? '?'}
                        {project.version ? `:${project.version}` : ''}
                      </div>
                    </div>
                    <div className="project-stats">
                      <span>{project.dependencyCount} artifacts</span>
                      <span className={project.outdatedCount > 0 ? 'text-bad' : 'text-ok'}>
                        {project.outdatedCount} outdated
                      </span>
                      <span className="muted">{formatDate(project.updatedAt)}</span>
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
