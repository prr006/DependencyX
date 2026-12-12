import { describe, expect, it } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import DependencyGraph from '../components/DependencyGraph';
import type { Dependency, ProjectDetail } from '../types';

const dependencies: Dependency[] = [
  {
    id: 1,
    groupId: 'org.springframework',
    artifactId: 'spring-core',
    version: '5.3.0',
    scope: 'compile',
    type: 'jar',
    classifier: null,
    optional: true,
    category: 'DEPENDENCY',
    latestVersion: '6.0.0',
    status: 'OUTDATED',
    outdated: true,
    lookupError: null,
  },
  {
    id: 2,
    groupId: 'org.junit.jupiter',
    artifactId: 'junit-jupiter',
    version: '5.10.0',
    scope: 'test',
    type: 'jar',
    classifier: null,
    optional: false,
    category: 'DEPENDENCY',
    latestVersion: '5.10.0',
    status: 'UP_TO_DATE',
    outdated: false,
    lookupError: null,
  },
  {
    id: 3,
    groupId: 'com.example',
    artifactId: 'snapshot-lib',
    version: '2.0-SNAPSHOT',
    scope: 'compile',
    type: 'jar',
    classifier: null,
    optional: false,
    category: 'DEPENDENCY',
    latestVersion: null,
    status: 'SNAPSHOT',
    outdated: false,
    lookupError: null,
  },
  {
    id: 4,
    groupId: 'com.example',
    artifactId: 'managed-lib',
    version: null,
    scope: 'provided',
    type: 'jar',
    classifier: null,
    optional: false,
    category: 'DEPENDENCY',
    latestVersion: null,
    status: 'MANAGED',
    outdated: false,
    lookupError: null,
  },
  {
    id: 5,
    groupId: 'org.apache.maven.plugins',
    artifactId: 'maven-compiler-plugin',
    version: '3.11.0',
    scope: 'build',
    type: 'maven-plugin',
    classifier: null,
    optional: false,
    category: 'PLUGIN',
    latestVersion: null,
    status: 'UNKNOWN',
    outdated: false,
    lookupError: 'metadata unavailable',
  },
];

const project: ProjectDetail = {
  id: 7,
  name: 'Graph Demo',
  groupId: 'com.example',
  artifactId: 'graph-demo',
  version: '1.0.0',
  packaging: 'jar',
  parentGroupId: 'org.example',
  parentArtifactId: 'parent',
  parentVersion: '2.0.0',
  createdAt: null,
  updatedAt: null,
  dependencies,
  stats: {
    total: 5,
    outdated: 1,
    upToDate: 1,
    snapshot: 1,
    unknown: 1,
    managed: 1,
    plugins: 1,
    dependencyErrors: 1,
  },
};

function renderGraph(value: ProjectDetail = project) {
  return render(<DependencyGraph project={value} />);
}

function details() {
  return screen.getByLabelText('Selected graph node');
}

describe('DependencyGraph', () => {
  it('resets a stale node selection when the dependency set changes', async () => {
    const { rerender } = renderGraph();

    fireEvent.click(
      screen.getByRole('button', { name: /spring-core, dependency, Outdated/i })
    );
    expect(details()).toHaveTextContent('spring-core');

    // Same project identity, but the dependency set changes (as after a
    // re-analysis that drops the selected artifact). The selection key is now
    // stale and must fall back to the project root.
    const refreshedProject: ProjectDetail = {
      ...project,
      dependencies: dependencies.filter((dep) => dep.artifactId !== 'spring-core'),
    };
    rerender(<DependencyGraph project={refreshedProject} />);

    await waitFor(() =>
      expect(
        screen.getByRole('button', { name: /Graph Demo, project root/i })
      ).toHaveAttribute('aria-pressed', 'true')
    );
    expect(details()).toHaveTextContent('Project root');
    expect(
      screen.queryByRole('button', { name: /spring-core/i })
    ).not.toBeInTheDocument();
  });

  it('renders the project root, separate lanes and one direct edge per artifact', () => {
    const { container } = renderGraph();

    expect(screen.getByRole('heading', { name: 'Direct-dependency graph' })).toBeInTheDocument();
    expect(
      screen.getByRole('button', {
        name: /Graph Demo, project root, 4 dependencies and 1 build plugin/i,
      })
    ).toBeInTheDocument();
    expect(screen.getByText('Direct dependencies · 4')).toBeInTheDocument();
    expect(screen.getByText('Build plugins · 1')).toBeInTheDocument();
    expect(screen.getByText(/No transitive relationships are inferred/i)).toBeInTheDocument();

    expect(container.querySelectorAll('.graph-edge')).toHaveLength(5);
    expect(container.querySelectorAll('.graph-edge--plugin')).toHaveLength(1);
  });

  it('uses each backend status for node colouring and the legend', () => {
    renderGraph();
    const legend = screen.getByRole('list', { name: 'Graph legend' });

    for (const label of ['Up to date', 'Outdated', 'Snapshot', 'Unknown', 'Managed']) {
      expect(within(legend).getByText(label)).toBeInTheDocument();
    }

    expect(
      screen.getByRole('button', {
        name: /spring-core, dependency, Outdated, declared version 5\.3\.0/i,
      })
    ).toHaveClass('graph-node--bad');
    expect(
      screen.getByRole('button', {
        name: /junit-jupiter, dependency, Up to date, declared version 5\.10\.0/i,
      })
    ).toHaveClass('graph-node--ok');
    expect(
      screen.getByRole('button', {
        name: /snapshot-lib, dependency, Snapshot, declared version 2\.0-SNAPSHOT/i,
      })
    ).toHaveClass('graph-node--warn');
    expect(
      screen.getByRole('button', {
        name: /managed-lib, dependency, Managed, version unresolved/i,
      })
    ).toHaveClass('graph-node--muted');
    expect(
      screen.getByRole('button', {
        name: /maven-compiler-plugin, build plugin, Unknown, declared version 3\.11\.0/i,
      })
    ).toHaveClass('graph-node--unknown', 'graph-node--plugin');
  });

  it('shows dependency details when a node is selected', () => {
    renderGraph();
    fireEvent.click(
      screen.getByRole('button', {
        name: /spring-core, dependency, Outdated, declared version 5\.3\.0/i,
      })
    );

    const panel = details();
    expect(
      within(panel).getByRole('heading', { level: 4, name: 'spring-core' })
    ).toBeInTheDocument();
    expect(within(panel).getByText('org.springframework:spring-core:5.3.0')).toBeInTheDocument();
    expect(within(panel).getByText('Outdated')).toBeInTheDocument();
    expect(within(panel).getByText('6.0.0')).toBeInTheDocument();
    expect(within(panel).getByText('Yes')).toBeInTheDocument();
    expect(within(panel).getByText('compile')).toBeInTheDocument();
  });

  it('identifies build plugins and keeps their category in the details panel', () => {
    renderGraph();
    fireEvent.click(
      screen.getByRole('button', {
        name: /maven-compiler-plugin, build plugin, Unknown, declared version 3\.11\.0/i,
      })
    );

    const panel = details();
    expect(within(panel).getByText('Build plugin')).toBeInTheDocument();
    expect(within(panel).getByText('Unknown')).toBeInTheDocument();
    expect(within(panel).getByText('metadata unavailable', { exact: false })).toBeInTheDocument();
  });

  it('explains managed dependencies without concrete versions', () => {
    renderGraph();
    fireEvent.click(
      screen.getByRole('button', {
        name: /managed-lib, dependency, Managed, version unresolved/i,
      })
    );

    expect(
      within(details()).getByText(/No concrete version was resolved/i)
    ).toBeInTheDocument();
    expect(within(details()).getByText('Unresolved')).toBeInTheDocument();
  });

  it('pans the graph with pointer dragging', () => {
    const { container } = renderGraph();
    const svg = container.querySelector('.dependency-graph-svg') as SVGSVGElement;
    Object.defineProperty(svg, 'getScreenCTM', {
      value: () => ({ inverse: () => ({}) }),
    });
    Object.defineProperty(svg, 'createSVGPoint', {
      value: () => {
        const point = {
          x: 0,
          y: 0,
          matrixTransform: () => ({ x: point.x, y: point.y }),
        };
        return point;
      },
    });

    const pointerDown = new MouseEvent('pointerdown', {
      bubbles: true,
      button: 0,
      clientX: 40,
      clientY: 30,
    });
    const pointerMove = new MouseEvent('pointermove', {
      bubbles: true,
      clientX: 110,
      clientY: 75,
    });
    Object.defineProperty(pointerDown, 'pointerId', { value: 1 });
    Object.defineProperty(pointerMove, 'pointerId', { value: 1 });
    fireEvent(svg, pointerDown);
    fireEvent(svg, pointerMove);

    expect(container.querySelector('svg > g')).toHaveAttribute(
      'transform',
      'translate(70 45) scale(1)'
    );
  });

  it('supports keyboard selection and zoom/fit controls', () => {
    renderGraph();
    const node = screen.getByRole('button', {
      name: /junit-jupiter, dependency, Up to date, declared version 5\.10\.0/i,
    });

    node.focus();
    fireEvent.keyDown(node, { key: 'Enter' });
    expect(
      within(details()).getByRole('heading', { level: 4, name: 'junit-jupiter' })
    ).toBeInTheDocument();

    expect(screen.getByText('100%')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Zoom in' }));
    expect(screen.getByText('120%')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Fit graph' }));
    expect(screen.getByText('100%')).toBeInTheDocument();
  });

  it('shows a useful empty state when there are no graphable artifacts', () => {
    renderGraph({
      ...project,
      dependencies: [],
      stats: {
        total: 0,
        outdated: 0,
        upToDate: 0,
        snapshot: 0,
        unknown: 0,
        managed: 0,
        plugins: 0,
        dependencyErrors: 0,
      },
    });

    expect(
      screen.getByText('No direct dependencies or build plugins to graph.')
    ).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Zoom in' })).not.toBeInTheDocument();
    expect(screen.queryByText('Build plugins · 1')).not.toBeInTheDocument();
  });
});
