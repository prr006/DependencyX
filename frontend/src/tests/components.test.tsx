import { describe, it, expect } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import StatusBadge from '../components/StatusBadge';
import DependencyTable from '../components/DependencyTable';
import StatsCards from '../components/StatsCards';
import type { Dependency, AnalysisStats } from '../types';

const deps: Dependency[] = [
  {
    groupId: 'org.springframework',
    artifactId: 'spring-core',
    version: '5.3.0',
    scope: 'compile',
    type: 'jar',
    classifier: null,
    optional: false,
    category: 'DEPENDENCY',
    latestVersion: '6.0.0',
    status: 'OUTDATED',
    outdated: true,
    lookupError: null,
  },
  {
    groupId: 'com.example',
    artifactId: 'lib',
    version: '1.0-SNAPSHOT',
    scope: 'compile',
    type: 'jar',
    classifier: null,
    optional: true,
    category: 'DEPENDENCY',
    latestVersion: null,
    status: 'UNKNOWN',
    outdated: false,
    lookupError: 'metadata unavailable',
  },
];

describe('StatusBadge', () => {
  it('renders a human-friendly label for each status', () => {
    render(<StatusBadge status="OUTDATED" />);
    expect(screen.getByText('Outdated')).toBeInTheDocument();
  });
});

describe('DependencyTable', () => {
  it('renders a row per dependency', () => {
    render(<DependencyTable dependencies={deps} />);
    expect(screen.getByText(/org\.springframework:spring-core:5\.3\.0/)).toBeInTheDocument();
    expect(screen.getByText(/com\.example:lib:1\.0-SNAPSHOT/)).toBeInTheDocument();
    expect(screen.getByText(/optional/)).toBeInTheDocument();
  });

  it('filters dependencies by text search', () => {
    render(<DependencyTable dependencies={deps} />);
    fireEvent.change(screen.getByLabelText('Search dependencies'), {
      target: { value: 'spring' },
    });
    expect(screen.getByText(/org\.springframework:spring-core/)).toBeInTheDocument();
    expect(screen.queryByText(/com\.example:lib/)).not.toBeInTheDocument();
    expect(screen.getByText('Showing 1 of 2')).toBeInTheDocument();
  });

  it('filters dependencies by status and can clear filters', () => {
    render(<DependencyTable dependencies={deps} />);
    fireEvent.change(screen.getByLabelText('Filter by status'), {
      target: { value: 'OUTDATED' },
    });
    expect(screen.getByText(/org\.springframework:spring-core/)).toBeInTheDocument();
    expect(screen.queryByText(/com\.example:lib/)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Clear filters/i }));
    expect(screen.getByText(/com\.example:lib/)).toBeInTheDocument();
  });

  it('shows an empty message when there are no dependencies', () => {
    render(<DependencyTable dependencies={[]} />);
    expect(screen.getByText(/No dependencies were found/i)).toBeInTheDocument();
  });
});

describe('StatsCards', () => {
  it('renders the totals', () => {
    const stats: AnalysisStats = {
      total: 2,
      outdated: 1,
      upToDate: 0,
      snapshot: 0,
      unknown: 1,
      managed: 0,
      plugins: 0,
      dependencyErrors: 1,
    };
    render(<StatsCards stats={stats} />);
    expect(screen.getByText('2')).toBeInTheDocument();
    expect(screen.getByText('Outdated')).toBeInTheDocument();
  });
});
