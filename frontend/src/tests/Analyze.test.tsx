import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Analyze from '../pages/Analyze';

vi.mock('../api/client', () => ({
  listProjects: vi.fn(),
  getProject: vi.fn(),
  deleteProject: vi.fn(),
  refreshProject: vi.fn(),
  analyzePom: vi.fn(),
  analyzePomFile: vi.fn(),
  createProjectFromPom: vi.fn(),
  createProjectFromFile: vi.fn(),
}));

import * as api from '../api/client';

const sampleDetail = {
  id: 1,
  name: 'demo',
  groupId: 'com.example',
  artifactId: 'demo',
  version: '1.0.0',
  packaging: 'jar',
  parentGroupId: null,
  parentArtifactId: null,
  parentVersion: null,
  createdAt: null,
  updatedAt: null,
  dependencies: [
    {
      groupId: 'org.springframework',
      artifactId: 'spring-core',
      version: '5.3.0',
      scope: 'compile',
      type: 'jar',
      classifier: null,
      category: 'DEPENDENCY' as const,
      latestVersion: '6.0.0',
      status: 'OUTDATED' as const,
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

describe('Analyze page', () => {
  beforeEach(() => vi.clearAllMocks());

  it('loads the example pom into the textarea', () => {
    render(
      <MemoryRouter>
        <Analyze />
      </MemoryRouter>
    );
    fireEvent.click(screen.getByRole('button', { name: /Load example/i }));
    const ta = screen.getByPlaceholderText(/Paste the contents/i) as HTMLTextAreaElement;
    expect(ta.value).toContain('<project');
    expect(ta.value).toContain('spring-core');
  });

  it('analyses a pasted pom and renders the dependency result', async () => {
    (api.analyzePom as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(sampleDetail);
    render(
      <MemoryRouter>
        <Analyze />
      </MemoryRouter>
    );
    const ta = screen.getByPlaceholderText(/Paste the contents/i);
    fireEvent.change(ta, { target: { value: '<project></project>' } });
    fireEvent.click(screen.getByRole('button', { name: /Analyze \(preview\)/i }));

    expect(await screen.findByText(/Analysis: demo/i)).toBeInTheDocument();
    expect(screen.getByText(/org\.springframework:spring-core:5\.3\.0/)).toBeInTheDocument();
    // "Outdated" appears in both the status badge and the summary stats card
    expect(screen.getAllByText(/Outdated/).length).toBeGreaterThan(0);
    expect(screen.getByText(/6\.0\.0/)).toBeInTheDocument();
  });

  it('disables analyse buttons until input is provided', () => {
    render(
      <MemoryRouter>
        <Analyze />
      </MemoryRouter>
    );
    expect(screen.getByRole('button', { name: /Analyze \(preview\)/i })).toBeDisabled();
    expect(screen.getByRole('button', { name: /Save as project/i })).toBeDisabled();
  });
});
