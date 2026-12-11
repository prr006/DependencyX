import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Dashboard from '../pages/Dashboard';
import type { ProjectSummary } from '../types';

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>();
  return {
    ...actual,
    listProjects: vi.fn(),
  };
});

import * as api from '../api/client';

const projects: ProjectSummary[] = [
  {
    id: 1,
    name: 'Alpha',
    groupId: 'com.example',
    artifactId: 'alpha',
    version: '1.0.0',
    dependencyCount: 6,
    outdatedCount: 2,
    upToDateCount: 3,
    unknownCount: 1,
    createdAt: null,
    updatedAt: '2026-01-02T10:00:00Z',
  },
  {
    id: 2,
    name: 'Beta',
    groupId: 'com.example',
    artifactId: 'beta',
    version: '2.0.0',
    dependencyCount: 4,
    outdatedCount: 1,
    upToDateCount: 2,
    unknownCount: 1,
    createdAt: null,
    updatedAt: '2026-01-01T10:00:00Z',
  },
];

function statValue(label: string): string | null {
  const stats = screen.getByLabelText('Dependency statistics');
  return within(stats).getByText(label).previousElementSibling?.textContent ?? null;
}

describe('Dashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    (api.listProjects as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(projects);
  });

  it('rolls up project and dependency statistics from the API', async () => {
    render(
      <MemoryRouter>
        <Dashboard />
      </MemoryRouter>
    );

    expect(await screen.findByText('Alpha')).toBeInTheDocument();
    expect(statValue('Projects')).toBe('2');
    expect(statValue('Artifacts')).toBe('10');
    expect(statValue('Outdated')).toBe('3');
    expect(statValue('Up to date')).toBe('5');
    expect(statValue('Unknown')).toBe('2');
  });

  it('shows recent projects with a link to their detail pages', async () => {
    render(
      <MemoryRouter>
        <Dashboard />
      </MemoryRouter>
    );

    const alpha = await screen.findByRole('link', { name: /Alpha/ });
    expect(alpha).toHaveAttribute('href', '/projects/1');
    expect(screen.getByRole('link', { name: /Beta/ })).toHaveAttribute('href', '/projects/2');
  });
});
