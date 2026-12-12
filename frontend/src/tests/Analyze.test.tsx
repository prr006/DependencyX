import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import Analyze from '../pages/Analyze';

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>();
  return {
    ...actual,
    listProjects: vi.fn(),
    getProject: vi.fn(),
    deleteProject: vi.fn(),
    refreshProject: vi.fn(),
    analyzePom: vi.fn(),
    analyzePomFile: vi.fn(),
    createProjectFromPom: vi.fn(),
    createProjectFromFile: vi.fn(),
  };
});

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
      optional: false,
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

function renderPage() {
  return render(
    <MemoryRouter>
      <Analyze />
    </MemoryRouter>
  );
}

describe('Analyze page', () => {
  beforeEach(() => vi.clearAllMocks());

  it('loads the example pom into the textarea', () => {
    renderPage();
    fireEvent.click(screen.getByRole('button', { name: /Load example/i }));
    const textarea = screen.getByPlaceholderText(/Paste the contents/i) as HTMLTextAreaElement;
    expect(textarea.value).toContain('<project');
    expect(textarea.value).toContain('spring-core');
  });

  it('analyses a pasted pom and renders the dependency result', async () => {
    (api.analyzePom as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(sampleDetail);
    renderPage();
    const textarea = screen.getByPlaceholderText(/Paste the contents/i);
    fireEvent.change(textarea, { target: { value: '<project></project>' } });
    fireEvent.click(screen.getByRole('button', { name: /Analyze \(preview\)/i }));

    expect(await screen.findByText(/Analysis result/i)).toBeInTheDocument();
    expect(
      screen.getAllByText(/org\.springframework:spring-core:5\.3\.0/).length
    ).toBeGreaterThan(0);
    expect(screen.getByText('Direct-dependency graph')).toBeInTheDocument();
    expect(screen.getAllByText(/Outdated/).length).toBeGreaterThan(0);
    expect(screen.getByText(/6\.0\.0/)).toBeInTheDocument();
  });

  it('disables analyse buttons until input is provided', () => {
    renderPage();
    expect(screen.getByRole('button', { name: /Analyze \(preview\)/i })).toBeDisabled();
    expect(screen.getByRole('button', { name: /Save as project/i })).toBeDisabled();
  });

  it('clears a previously selected file when the example is loaded', async () => {
    (api.analyzePom as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(sampleDetail);
    renderPage();

    const fileInput = screen.getByLabelText(/Or upload a file/i) as HTMLInputElement;
    const file = new File(['<project/>'], 'stale-pom.xml', { type: 'application/xml' });
    fireEvent.change(fileInput, { target: { files: [file] } });
    expect(fileInput.files).toHaveLength(1);

    fireEvent.click(screen.getByRole('button', { name: /Load example/i }));
    expect(screen.queryByText('stale-pom.xml')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Analyze \(preview\)/i }));
    await waitFor(() => expect(api.analyzePom).toHaveBeenCalledTimes(1));
    expect(api.analyzePomFile).not.toHaveBeenCalled();
  });

  it('uses the upload endpoint when a file is selected', async () => {
    (api.analyzePomFile as unknown as ReturnType<typeof vi.fn>).mockResolvedValue(sampleDetail);
    renderPage();

    const fileInput = screen.getByLabelText(/Or upload a file/i);
    const file = new File(['<project/>'], 'pom.xml', { type: 'application/xml' });
    fireEvent.change(fileInput, { target: { files: [file] } });
    fireEvent.click(screen.getByRole('button', { name: /Analyze \(preview\)/i }));

    await waitFor(() =>
      expect(api.analyzePomFile).toHaveBeenCalledWith(undefined, file)
    );
    expect(api.analyzePom).not.toHaveBeenCalled();
    expect(await screen.findByText(/Analysis result/i)).toBeInTheDocument();
  });

  it('shows the safe error message returned by the API', async () => {
    (api.analyzePom as unknown as ReturnType<typeof vi.fn>).mockRejectedValue({
      response: { data: { message: 'The pom.xml could not be parsed.' } },
    });
    renderPage();

    fireEvent.change(screen.getByPlaceholderText(/Paste the contents/i), {
      target: { value: '<project>' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Analyze \(preview\)/i }));

    expect(await screen.findByText('The pom.xml could not be parsed.')).toBeInTheDocument();
  });
});
