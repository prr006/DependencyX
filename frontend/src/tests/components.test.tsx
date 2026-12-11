import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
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
