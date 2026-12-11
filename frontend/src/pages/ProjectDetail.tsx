import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { deleteProject, getProject, refreshProject } from '../api/client';
import type { ProjectDetail as ProjectDetailType } from '../types';
import Spinner from '../components/Spinner';
import ErrorMessage from '../components/ErrorMessage';
import StatsCards from '../components/StatsCards';
import DependencyTable from '../components/DependencyTable';
import { formatDate } from '../utils/format';

export default function ProjectDetail() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const [project, setProject] = useState<ProjectDetailType | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function load() {
    if (!id) return;
    setLoading(true);
    setError(null);
    getProject(Number(id))
      .then(setProject)
      .catch((e) => setError(e?.message ?? 'Failed to load project'))
      .finally(() => setLoading(false));
  }

  useEffect(load, [id]);

  async function handleRefresh() {
    if (!id) return;
    setBusy(true);
    setError(null);
    try {
      const updated = await refreshProject(Number(id));
      setProject(updated);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Refresh failed');
    } finally {
      setBusy(false);
    }
  }

  async function handleDelete() {
    if (!id || !project) return;
    if (!window.confirm(`Delete project "${project.name}"?`)) return;
    setBusy(true);
    try {
      await deleteProject(Number(id));
      navigate('/projects');
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Delete failed');
      setBusy(false);
    }
  }

  if (loading) return <Spinner label="Loading project…" />;
  if (error && !project) return <ErrorMessage message={error} />;

  return (
    <section>
      {error && <ErrorMessage message={error} />}
      {project && (
        <>
          <div className="detail-header">
            <div>
              <h1>{project.name}</h1>
              <p className="muted">
                {project.groupId}:{project.artifactId}
                {project.version ? `:${project.version}` : ''} · {project.packaging}
                {project.parentArtifactId
                  ? ` · parent ${project.parentGroupId}:${project.parentArtifactId}:${project.parentVersion}`
                  : ''}
              </p>
              <p className="muted">
                Created {formatDate(project.createdAt)} · Updated {formatDate(project.updatedAt)}
              </p>
            </div>
            <div className="cta-row">
              <button className="btn" disabled={busy} onClick={handleRefresh}>
                {busy ? 'Refreshing…' : 'Refresh versions'}
              </button>
              <button className="btn btn-danger" disabled={busy} onClick={handleDelete}>
                Delete
              </button>
            </div>
          </div>

          <StatsCards stats={project.stats} />
          <h3>Dependencies ({project.dependencies.length})</h3>
          <DependencyTable dependencies={project.dependencies} />
        </>
      )}
    </section>
  );
}
