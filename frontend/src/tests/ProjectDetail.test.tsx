import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Link, Route, Routes } from 'react-router-dom';
import ProjectDetail from '../pages/ProjectDetail';
import type { ProjectDetail as ProjectDetailType } from '../types';

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>();
  return {
    ...actual,
    getProject: vi.fn(),
    refreshProject: vi.fn(),
    deleteProject: vi.fn(),
  };
});

import * as api from '../api/client';

const detail: ProjectDetailType = {
  id: 1,
  name: 'Detail Demo',
  groupId: 'com.example',
  artifactId: 'detail-demo',
  version: '1.0.0',
  packaging: 'jar',
  parentGroupId: 'org.example',
  parentArtifactId: 'parent',
  parentVersion: '2.0.0',
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-02T10:00:00Z',
  dependencies: [
    {
      id: 10,
      groupId: 'org.example',
      artifactId: 'lib',
      version: '1.0.0',
      scope: 'compile',
      type: 'jar',
      classifier: null,
      optional: false,
      category: 'DEPENDENCY',
      latestVersion: '2.0.0',
      status: 'OUTDATED',
      outdated: true,
      lookupError: null,
    },
  ],
  stats: {
    total: 1,
    outdated: 1,
    upToDate: 0,
    snapshot: 0,
    unknown: 0,
    managed: 0,
    plugins: 0,
    dependencyErrors: 0,
  },
};

const refreshed: ProjectDetailType = {
  ...detail,
  updatedAt: '2026-01-03T10:00:00Z',
  dependencies: [{ ...detail.dependencies[0], latestVersion: '3.0.0' }],
  stats: { ...detail.stats, total: 2 },
};

function renderPage() {
  return render(
    <MemoryRouter initialEntries={['/projects/1']}>
      <Routes>
        <Route path="/projects/:id" element={<ProjectDetail />} />
      </Routes>
    </MemoryRouter>
  );
}

describe('ProjectDetail page', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    (api.getProject as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(detail);
    (api.refreshProject as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(refreshed);
  });

  it('renders project metadata, the graph and its dependency breakdown', async () => {
    renderPage();
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Detail Demo' })
    ).toBeInTheDocument();
    expect(screen.getByText('Direct-dependency graph')).toBeInTheDocument();
    const table = screen.getByRole('table', { name: 'Dependencies' });
    expect(within(table).getByText(/org\.example:lib:1\.0\.0/)).toBeInTheDocument();
    expect(screen.getByText(/Parent:/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Back to projects/i })).toHaveAttribute(
      'href',
      '/projects'
    );
  });

  it('refreshes versions and updates the dependency table', async () => {
    renderPage();
    await screen.findByRole('heading', { level: 1, name: 'Detail Demo' });
    fireEvent.click(screen.getByRole('button', { name: /Refresh versions/i }));

    await waitFor(() => expect(api.refreshProject).toHaveBeenCalledWith(1));
    expect(await screen.findByText(/3\.0\.0/)).toBeInTheDocument();
  });

  it('never renders the previous project when another id fails to load', async () => {
    (api.getProject as unknown as ReturnType<typeof vi.fn>)
      .mockResolvedValueOnce(detail)
      .mockRejectedValueOnce(new Error('project lookup failed'));

    render(
      <MemoryRouter initialEntries={['/projects/1']}>
        <Routes>
          <Route
            path="/projects/:id"
            element={
              <>
                <Link to="/projects/2">Go to project 2</Link>
                <ProjectDetail />
              </>
            }
          />
        </Routes>
      </MemoryRouter>
    );

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Detail Demo' })
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('link', { name: 'Go to project 2' }));

    expect(await screen.findByText('project lookup failed')).toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 1, name: 'Detail Demo' })
    ).not.toBeInTheDocument();
    expect(screen.queryByText('Direct-dependency graph')).not.toBeInTheDocument();
  });

  it('clears the previous project when navigating to an invalid id', async () => {
    render(
      <MemoryRouter initialEntries={['/projects/1']}>
        <Routes>
          <Route
            path="/projects/:id"
            element={
              <>
                <Link to="/projects/invalid">Go to invalid project</Link>
                <ProjectDetail />
              </>
            }
          />
        </Routes>
      </MemoryRouter>
    );

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Detail Demo' })
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole('link', { name: 'Go to invalid project' }));

    expect(await screen.findByText('This project id is invalid.')).toBeInTheDocument();
    expect(
      screen.queryByRole('heading', { level: 1, name: 'Detail Demo' })
    ).not.toBeInTheDocument();
    expect(screen.queryByText('Direct-dependency graph')).not.toBeInTheDocument();
    expect(api.getProject).toHaveBeenCalledTimes(1);
  });
});