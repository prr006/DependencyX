import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import App from '../App';

vi.mock('../api/client', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/client')>();
  return {
    ...actual,
    listProjects: vi.fn().mockResolvedValue([]),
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

describe('App shell & routing', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    (api.listProjects as unknown as ReturnType<typeof vi.fn>).mockResolvedValue([]);
  });

  it('renders the dashboard with an empty state when there are no projects', async () => {
    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>
    );
    expect(screen.getByText('DependencyX')).toBeInTheDocument();
    expect(await screen.findByText(/No projects yet/i)).toBeInTheDocument();
  });

  it('navigates from the nav to the Analyze page', async () => {
    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>
    );
    fireEvent.click(screen.getByRole('link', { name: /^Analyze$/i }));
    expect(await screen.findByText(/Analyze a pom\.xml/i)).toBeInTheDocument();
  });

  it('navigates to the Projects page', async () => {
    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>
    );
    fireEvent.click(screen.getByRole('link', { name: /^Projects$/i }));
    expect(await screen.findByText(/Saved projects/i)).toBeInTheDocument();
  });

  it('navigates to the About page', async () => {
    render(
      <MemoryRouter>
        <App />
      </MemoryRouter>
    );
    fireEvent.click(screen.getByRole('link', { name: /^About$/i }));
    expect(await screen.findByText(/What DependencyX does/i)).toBeInTheDocument();
  });
});
