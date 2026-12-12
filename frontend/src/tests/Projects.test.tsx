import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Projects from '../pages/Projects';
import type { ProjectDetail, ProjectSummary } from '../types';

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>();
  return {
    ...actual,
    listProjects: vi.fn(),
    getProject: vi.fn(),
    deleteProject: vi.fn(),
    refreshProject: vi.fn(),
  };
});

import * as api from '../api/client';

const projects: ProjectSummary[] = [
  {
    id: 1,
    name: 'Alpha Service',
    groupId: 'com.example',
    artifactId: 'alpha',
    version: '1.0.0',
    dependencyCount: 3,
    outdatedCount: 1,
    upToDateCount: 1,
    unknownCount: 1,
    createdAt: '2026-01-01T10:00:00Z',
    updatedAt: '2026-01-02T10:00:00Z',
  },
  {
    id: 2,
    name: 'Beta Library',
    groupId: 'com.example',
    artifactId: 'beta',
    version: '2.0.0',
    dependencyCount: 7,
    outdatedCount: 0,
    upToDateCount: 6,
    unknownCount: 1,
    createdAt: '2026-01-03T10:00:00Z',
    updatedAt: '2026-01-04T10:00:00Z',
  },
];

const refreshedAlpha: ProjectDetail = {
  id: 1,
  name: 'Alpha Service',
  groupId: 'com.example',
  artifactId: 'alpha',
  version: '1.0.0',
  packaging: 'jar',
  parentGroupId: null,
  parentArtifactId: null,
  parentVersion: null,
  createdAt: '2026-01-01T10:00:00Z',
  updatedAt: '2026-01-05T10:00:00Z',
  dependencies: [],
  stats: {
    total: 4,
    outdated: 2,
    upToDate: 1,
    snapshot: 0,
    unknown: 1,
    managed: 0,
    plugins: 0,
    dependencyErrors: 0,
  },
};

function renderPage() {
  return render(
    <MemoryRouter>
      <Projects />
    </MemoryRouter>
  );
}

describe('Projects page', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    (api.listProjects as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(projects);
    (api.deleteProject as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(undefined);
    (api.refreshProject as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(refreshedAlpha);
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('searches saved projects by name or coordinates', async () => {
    renderPage();
    expect(await screen.findByText('Alpha Service')).toBeInTheDocument();
    expect(screen.getByText('Beta Library')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Search projects'), {
      target: { value: 'beta' },
    });

    expect(screen.queryByText('Alpha Service')).not.toBeInTheDocument();
    expect(screen.getByText('Beta Library')).toBeInTheDocument();
  });

  it('refreshes a project and updates its summary counts', async () => {
    renderPage();
    const alphaLink = await screen.findByText('Alpha Service');
    const row = alphaLink.closest('tr');
    expect(row).not.toBeNull();

    fireEvent.click(within(row as HTMLElement).getByRole('button', { name: /Refresh/i }));

    await waitFor(() =>
      expect(within(row as HTMLElement).getByText('2 outdated')).toBeInTheDocument()
    );
    expect(api.refreshProject).toHaveBeenCalledWith(1);
  });

  it('deletes a project after confirmation', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    renderPage();
    const alphaLink = await screen.findByText('Alpha Service');
    const row = alphaLink.closest('tr');
    expect(row).not.toBeNull();

    fireEvent.click(within(row as HTMLElement).getByRole('button', { name: /Delete/i }));

    await waitFor(() => expect(screen.queryByText('Alpha Service')).not.toBeInTheDocument());
    expect(api.deleteProject).toHaveBeenCalledWith(1);
  });
});
