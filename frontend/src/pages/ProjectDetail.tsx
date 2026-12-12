import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  deleteProject,
  getApiErrorMessage,
  getProject,
  refreshProject,
} from '../api/client';
import type { ProjectDetail as ProjectDetailType } from '../types';
import Spinner from '../components/Spinner';
import ErrorMessage from '../components/ErrorMessage';
import StatsCards from '../components/StatsCards';
import DependencyGraph from '../components/DependencyGraph';
import DependencyTable from '../components/DependencyTable';
import { formatDate } from '../utils/format';

export default function ProjectDetail() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const projectId = Number(id);
  const validId = Number.isInteger(projectId) && projectId > 0;
  const [project, setProject] = useState<ProjectDetailType | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!validId) {
      setProject(null);
      setBusy(false);
      setLoading(false);
      setError('This project id is invalid.');
      return;
    }
    let cancelled = false;
    // Drop any previously loaded project immediately so that a pending or
    // failed request for another id can never render stale project state.
    setProject(null);
    setLoading(true);
    setError(null);
    getProject(projectId)
      .then((data) => {
        if (!cancelled) setProject(data);
      })
      .catch((requestError) => {
        if (!cancelled) {
          setError(getApiErrorMessage(requestError, 'Failed to load project.'));
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [projectId, validId]);

  async function handleRefresh() {
    if (!validId) return;
    setBusy(true);
    setError(null);
    try {
      const updated = await refreshProject(projectId);
      setProject(updated);
    } catch (requestError) {
      setError(getApiErrorMessage(requestError, 'The project could not be refreshed.'));
    } finally {
      setBusy(false);
    }
  }

  async function handleDelete() {
    if (!validId || !project) return;
    if (!window.confirm(`Delete project "${project.name}"?`)) return;
    setBusy(true);
    setError(null);
    try {
      await deleteProject(projectId);
      navigate('/projects');
    } catch (requestError) {
      setError(getApiErrorMessage(requestError, 'The project could not be deleted.'));
      setBusy(false);
    }
  }

  if (loading) return <Spinner label="Loading project…" />;

  if (!project) {
    return (
      <section>
        <Link className="text-link" to="/projects">
          ← Back to projects
        </Link>
        <h1>Project</h1>
        {error ? <ErrorMessage message={error} /> : <p className="empty">Project not found.</p>}
      </section>
    );
  }

  return (
    <section aria-busy={busy}>
      <Link className="text-link" to="/projects">
        ← Back to projects
      </Link>

      <div className="detail-header">
        <div>
          <p className="eyebrow">Project detail</p>
          <h1>{project.name}</h1>
          <p className="project-coord detail-coordinates">
            {project.groupId ?? '?'}:{project.artifactId ?? '?'}
            {project.version ? `:${project.version}` : ''}
            {project.packaging ? ` · ${project.packaging}` : ''}
          </p>
          {project.parentArtifactId && (
            <p className="muted">
              Parent: {project.parentGroupId ?? '?'}:{project.parentArtifactId}
              {project.parentVersion ? `:${project.parentVersion}` : ''}
            </p>
          )}
          <p className="muted">
            Created {formatDate(project.createdAt)} · Updated {formatDate(project.updatedAt)}
          </p>
        </div>
        <div className="cta-row detail-actions">
          <button
            type="button"
            className="btn"
            disabled={busy}
            onClick={handleRefresh}
          >
            {busy ? 'Refreshing…' : 'Refresh versions'}
          </button>
          <button
            type="button"
            className="btn btn-danger"
            disabled={busy}
            onClick={handleDelete}
          >
            Delete
          </button>
        </div>
      </div>

      {error && <ErrorMessage message={error} />}

      <StatsCards stats={project.stats} />

      <div className="card">
        <DependencyGraph project={project} />
      </div>

      <div className="card">
        <div className="card-heading">
          <div>
            <h2>Dependencies</h2>
            <p className="muted">
              Declared dependencies and build plugins from the saved pom.xml.
            </p>
          </div>
          <span className="badge badge-muted">{project.dependencies.length} artifacts</span>
        </div>
        <DependencyTable dependencies={project.dependencies} />
      </div>
    </section>
  );
}
