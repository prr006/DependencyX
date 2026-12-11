import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  deleteProject,
  getApiErrorMessage,
  listProjects,
  refreshProject,
} from '../api/client';
import type { ProjectSummary } from '../types';
import Spinner from '../components/Spinner';
import ErrorMessage from '../components/ErrorMessage';
import { formatDate } from '../utils/format';

type SortKey = 'updated' | 'name' | 'dependencies' | 'outdated';

export default function Projects() {
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [query, setQuery] = useState('');
  const [sort, setSort] = useState<SortKey>('updated');
  const [busyId, setBusyId] = useState<number | null>(null);

  function load() {
    setLoading(true);
    setError(null);
    listProjects()
      .then(setProjects)
      .catch((requestError) => {
        setError(getApiErrorMessage(requestError, 'Failed to load projects.'));
      })
      .finally(() => setLoading(false));
  }

  useEffect(load, []);

  const visibleProjects = useMemo(() => {
    const needle = query.trim().toLowerCase();
    const filtered = needle
      ? projects.filter((project) =>
          [project.name, project.groupId, project.artifactId, project.version]
            .filter((value): value is string => typeof value === 'string')
            .some((value) => value.toLowerCase().includes(needle))
        )
      : projects;

    return [...filtered].sort((a, b) => {
      switch (sort) {
        case 'name':
          return a.name.localeCompare(b.name);
        case 'dependencies':
          return b.dependencyCount - a.dependencyCount ||
            a.name.localeCompare(b.name);
        case 'outdated':
          return b.outdatedCount - a.outdatedCount ||
            a.name.localeCompare(b.name);
        case 'updated':
        default:
          return (b.updatedAt ?? '').localeCompare(a.updatedAt ?? '');
      }
    });
  }, [projects, query, sort]);

  async function handleRefresh(project: ProjectSummary) {
    setBusyId(project.id);
    setError(null);
    try {
      const updated = await refreshProject(project.id);
      setProjects((current) =>
        current.map((item) =>
          item.id === project.id
            ? {
                ...item,
                name: updated.name,
                groupId: updated.groupId,
                artifactId: updated.artifactId,
                version: updated.version,
                dependencyCount: updated.stats.total,
                outdatedCount: updated.stats.outdated,
                upToDateCount: updated.stats.upToDate,
                unknownCount: updated.stats.unknown,
                updatedAt: updated.updatedAt,
              }
            : item
        )
      );
    } catch (requestError) {
      setError(getApiErrorMessage(requestError, 'The project could not be refreshed.'));
    } finally {
      setBusyId(null);
    }
  }

  async function handleDelete(project: ProjectSummary) {
    if (!window.confirm(`Delete project "${project.name}" and its dependencies?`)) {
      return;
    }
    setBusyId(project.id);
    setError(null);
    try {
      await deleteProject(project.id);
      setProjects((current) => current.filter((item) => item.id !== project.id));
    } catch (requestError) {
      setError(getApiErrorMessage(requestError, 'The project could not be deleted.'));
    } finally {
      setBusyId(null);
    }
  }

  return (
    <section>
      <div className="page-heading">
        <div>
          <p className="eyebrow">Projects</p>
          <h1>Saved projects</h1>
          <p className="lead">Browse, search, refresh and delete persisted analyses.</p>
        </div>
        <Link className="btn btn-primary" to="/analyze">
          New analysis
        </Link>
      </div>

      {loading && <Spinner label="Loading projects…" />}
      {error && <ErrorMessage message={error} />}

      {!loading && !error && projects.length > 0 && (
        <div className="table-toolbar projects-toolbar">
          <label className="search-control">
            <span className="sr-only">Search projects</span>
            <input
              type="search"
              aria-label="Search projects"
              placeholder="Search projects…"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
            />
          </label>
          <label className="compact-control">
            <span>Sort</span>
            <select
              aria-label="Sort projects"
              value={sort}
              onChange={(event) => setSort(event.target.value as SortKey)}
            >
              <option value="updated">Recently updated</option>
              <option value="name">Name</option>
              <option value="dependencies">Dependency count</option>
              <option value="outdated">Outdated count</option>
            </select>
          </label>
        </div>
      )}

      {!loading && !error && (
        <div className="card">
          {projects.length === 0 ? (
            <div className="empty-state">
              <p className="empty">No projects yet.</p>
              <Link className="btn btn-primary" to="/analyze">
                Analyze a pom.xml to create one
              </Link>
            </div>
          ) : visibleProjects.length === 0 ? (
            <p className="empty">No projects match “{query}”.</p>
          ) : (
            <div className="table-wrap">
              <table className="dep-table projects-table" aria-label="Saved projects">
                <thead>
                  <tr>
                    <th scope="col">Project</th>
                    <th scope="col">Coordinates</th>
                    <th scope="col">Artifacts</th>
                    <th scope="col">Freshness</th>
                    <th scope="col">Updated</th>
                    <th scope="col"><span className="sr-only">Actions</span></th>
                  </tr>
                </thead>
                <tbody>
                  {visibleProjects.map((project) => (
                    <tr key={project.id}>
                      <td>
                        <Link to={`/projects/${project.id}`} className="table-primary-link">
                          {project.name}
                        </Link>
                      </td>
                      <td className="project-coord">
                        {project.groupId ?? '?'}:{project.artifactId ?? '?'}
                        {project.version ? `:${project.version}` : ''}
                      </td>
                      <td>{project.dependencyCount}</td>
                      <td>
                        <div className="freshness-line">
                          <span className={project.outdatedCount > 0 ? 'text-bad' : 'text-ok'}>
                            {project.outdatedCount} outdated
                          </span>
                          <span className="muted">{project.upToDateCount} current</span>
                          {project.unknownCount > 0 && (
                            <span className="text-unknown">{project.unknownCount} unknown</span>
                          )}
                        </div>
                      </td>
                      <td className="muted">{formatDate(project.updatedAt)}</td>
                      <td>
                        <div className="row-actions">
                          <button
                            type="button"
                            className="btn btn-sm"
                            disabled={busyId === project.id}
                            onClick={() => handleRefresh(project)}
                          >
                            {busyId === project.id ? 'Working…' : 'Refresh'}
                          </button>
                          <button
                            type="button"
                            className="btn btn-danger btn-sm"
                            disabled={busyId === project.id}
                            onClick={() => handleDelete(project)}
                          >
                            Delete
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
