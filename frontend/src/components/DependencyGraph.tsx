import { useEffect, useId, useMemo, useRef, useState } from 'react';
import type {
  KeyboardEvent as ReactKeyboardEvent,
  PointerEvent as ReactPointerEvent,
} from 'react';
import type { Dependency, DependencyStatus, ProjectDetail } from '../types';
import StatusBadge from './StatusBadge';
import { coordinates, statusClass, statusLabel } from '../utils/format';

const NODE_WIDTH = 236;
const NODE_HEIGHT = 66;
const ROOT_WIDTH = 248;
const ROOT_HEIGHT = 88;
const ROW_GAP = 16;
const COLUMN_GAP = 28;
const LANE_GAP = 44;
const LANE_PAD = 16;
const LANE_HEADER = 34;
const MARGIN = 28;
const MIN_HEIGHT = 380;
const MAX_ROWS = 7;
const ZOOM_MIN = 0.6;
const ZOOM_MAX = 2.4;
const ZOOM_STEP = 1.2;
const KEYBOARD_PAN = 36;
const STATUSES: DependencyStatus[] = [
  'UP_TO_DATE',
  'OUTDATED',
  'SNAPSHOT',
  'UNKNOWN',
  'MANAGED',
];

interface Point {
  x: number;
  y: number;
}

interface GraphNode {
  key: string;
  dependency: Dependency;
  x: number;
  y: number;
}

interface GraphLane {
  key: string;
  title: string;
  count: number;
  x: number;
  y: number;
  width: number;
  height: number;
  plugin: boolean;
}

interface GraphLayout {
  width: number;
  height: number;
  root: {
    x: number;
    y: number;
    centerX: number;
    centerY: number;
  };
  lanes: GraphLane[];
  nodes: GraphNode[];
}

interface DragState {
  pointerId: number;
  start: Point;
  origin: Point;
}

function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}

function truncate(value: string, maxLength: number): string {
  return value.length > maxLength ? `${value.slice(0, maxLength - 1)}…` : value;
}

function isGraphable(dep: Dependency): boolean {
  return Boolean(dep.groupId && dep.artifactId);
}

function dependencyKey(dep: Dependency, index: number): string {
  if (dep.id != null) {
    return `dependency-${dep.id}`;
  }
  return [
    'dependency',
    index,
    dep.category,
    dep.groupId,
    dep.artifactId,
    dep.classifier,
    dep.scope,
    dep.type,
  ].join(':');
}

function buildLayout(dependencies: Dependency[], plugins: Dependency[]): GraphLayout {
  const groups = [
    {
      key: 'dependencies',
      title: 'Direct dependencies',
      items: dependencies,
      plugin: false,
    },
    {
      key: 'plugins',
      title: 'Build plugins',
      items: plugins,
      plugin: true,
    },
  ].filter((group) => group.items.length > 0);

  const maxCount = Math.max(1, ...groups.map((group) => group.items.length));
  const visibleRows = Math.min(MAX_ROWS, maxCount);
  const laneHeight =
    LANE_HEADER + LANE_PAD * 2 + visibleRows * (NODE_HEIGHT + ROW_GAP) - ROW_GAP;
  const height = Math.max(MIN_HEIGHT, laneHeight + MARGIN * 2);
  const root = {
    x: MARGIN,
    y: height / 2 - ROOT_HEIGHT / 2,
    centerX: MARGIN + ROOT_WIDTH / 2,
    centerY: height / 2,
  };

  const lanes: GraphLane[] = [];
  const nodes: GraphNode[] = [];
  let nextX = MARGIN + ROOT_WIDTH + LANE_GAP;

  groups.forEach((group) => {
    const columns = Math.ceil(group.items.length / MAX_ROWS);
    const width =
      LANE_PAD * 2 + columns * NODE_WIDTH + Math.max(0, columns - 1) * COLUMN_GAP;
    const laneX = nextX;
    const lane: GraphLane = {
      key: group.key,
      title: group.title,
      count: group.items.length,
      x: laneX,
      y: MARGIN,
      width,
      height: height - MARGIN * 2,
      plugin: group.plugin,
    };
    lanes.push(lane);

    group.items.forEach((dependency, index) => {
      const column = Math.floor(index / MAX_ROWS);
      const row = index % MAX_ROWS;
      nodes.push({
        key: dependencyKey(dependency, index),
        dependency,
        x: laneX + LANE_PAD + column * (NODE_WIDTH + COLUMN_GAP),
        y: lane.y + LANE_HEADER + LANE_PAD + row * (NODE_HEIGHT + ROW_GAP),
      });
    });

    nextX += width + LANE_GAP;
  });

  return {
    width: groups.length > 0 ? nextX - LANE_GAP + MARGIN : ROOT_WIDTH + MARGIN * 2,
    height,
    root,
    lanes,
    nodes,
  };
}

function edgePath(layout: GraphLayout, node: GraphNode): string {
  const startX = layout.root.x + ROOT_WIDTH;
  const startY = layout.root.centerY;
  const endX = node.x;
  const endY = node.y + NODE_HEIGHT / 2;
  const curve = Math.max(48, (endX - startX) * 0.45);
  return `M ${startX} ${startY} C ${startX + curve} ${startY}, ${endX - curve} ${endY}, ${endX} ${endY}`;
}

function nodeLabel(dependency: Dependency): string {
  const category = dependency.category === 'PLUGIN' ? 'build plugin' : 'dependency';
  const version = dependency.version
    ? `declared version ${dependency.version}`
    : 'version unresolved';
  return `${dependency.artifactId ?? 'Unknown artifact'}, ${category}, ${statusLabel(
    dependency.status
  )}, ${version}`;
}

function projectCoordinate(project: ProjectDetail): string {
  const group = project.groupId ?? '?';
  const artifact = project.artifactId ?? '?';
  return project.version ? `${group}:${artifact}:${project.version}` : `${group}:${artifact}`;
}

export default function DependencyGraph({ project }: { project: ProjectDetail }) {
  const headingId = useId();
  const titleId = useId();
  const descriptionId = useId();
  const svgRef = useRef<SVGSVGElement>(null);
  const dragRef = useRef<DragState | null>(null);
  const [selectedKey, setSelectedKey] = useState('root');
  const [zoom, setZoom] = useState(1);
  const [pan, setPan] = useState<Point>({ x: 0, y: 0 });
  const [isPanning, setIsPanning] = useState(false);

  const { graphable, directDependencies, plugins } = useMemo(() => {
    const available = (project.dependencies ?? []).filter(isGraphable);
    return {
      graphable: available,
      directDependencies: available.filter((dep) => dep.category !== 'PLUGIN'),
      plugins: available.filter((dep) => dep.category === 'PLUGIN'),
    };
  }, [project.dependencies]);

  const layout = useMemo(
    () => buildLayout(directDependencies, plugins),
    [directDependencies, plugins]
  );

  const projectIdentity = [
    project.id ?? 'preview',
    project.groupId,
    project.artifactId,
    project.version,
  ].join(':');

  useEffect(() => {
    setSelectedKey('root');
    setZoom(1);
    setPan({ x: 0, y: 0 });
  }, [projectIdentity]);

  // A dependency refresh can change the node set while the project identity
  // stays the same. When the selected key no longer matches a node it is stale
  // (the detail panel would silently fall back while aria-pressed still points
  // at the vanished node), so fall back to the project root selection.
  useEffect(() => {
    if (
      selectedKey !== 'root' &&
      !layout.nodes.some((node) => node.key === selectedKey)
    ) {
      setSelectedKey('root');
    }
  }, [layout, selectedKey]);

  const selectedNode = layout.nodes.find((node) => node.key === selectedKey);
  const selectedDependency = selectedNode?.dependency;

  function selectNode(key: string) {
    setSelectedKey(key);
  }

  function handleNodeKeyDown(
    event: ReactKeyboardEvent<SVGGElement>,
    key: string
  ) {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      event.stopPropagation();
      selectNode(key);
    }
  }

  function changeZoom(factor: number) {
    const nextZoom = clamp(zoom * factor, ZOOM_MIN, ZOOM_MAX);
    if (nextZoom === zoom) {
      return;
    }
    const centerX = layout.width / 2;
    const centerY = layout.height / 2;
    setPan((current) => ({
      x: centerX - (centerX - current.x) * (nextZoom / zoom),
      y: centerY - (centerY - current.y) * (nextZoom / zoom),
    }));
    setZoom(nextZoom);
  }

  function fitGraph() {
    setZoom(1);
    setPan({ x: 0, y: 0 });
  }

  function pointerToViewBox(
    event: ReactPointerEvent<SVGSVGElement>
  ): Point | null {
    const svg = svgRef.current;
    if (!svg) {
      return null;
    }
    const screenMatrix = svg.getScreenCTM?.();
    if (!screenMatrix) {
      return null;
    }
    const point = svg.createSVGPoint?.();
    if (!point) {
      return null;
    }
    point.x = event.clientX;
    point.y = event.clientY;
    const local = point.matrixTransform(screenMatrix.inverse());
    return { x: local.x, y: local.y };
  }

  function handlePointerDown(event: ReactPointerEvent<SVGSVGElement>) {
    if (event.button > 0) {
      return;
    }
    const target = event.target as Element;
    if (target.closest('.graph-node')) {
      return;
    }
    const point = pointerToViewBox(event);
    if (!point) {
      return;
    }
    dragRef.current = {
      pointerId: event.pointerId,
      start: point,
      origin: pan,
    };
    setIsPanning(true);
    event.currentTarget.setPointerCapture?.(event.pointerId);
  }

  function handlePointerMove(event: ReactPointerEvent<SVGSVGElement>) {
    const drag = dragRef.current;
    if (!drag || drag.pointerId !== event.pointerId) {
      return;
    }
    const point = pointerToViewBox(event);
    if (!point) {
      return;
    }
    setPan({
      x: drag.origin.x + (point.x - drag.start.x),
      y: drag.origin.y + (point.y - drag.start.y),
    });
  }

  function stopPanning(event: ReactPointerEvent<SVGSVGElement>) {
    if (dragRef.current?.pointerId !== event.pointerId) {
      return;
    }
    dragRef.current = null;
    setIsPanning(false);
    event.currentTarget.releasePointerCapture?.(event.pointerId);
  }

  function handleGraphKeyDown(event: ReactKeyboardEvent<SVGSVGElement>) {
    if (event.target !== event.currentTarget) {
      return;
    }
    switch (event.key) {
      case 'ArrowLeft':
        setPan((current) => ({ ...current, x: current.x + KEYBOARD_PAN }));
        break;
      case 'ArrowRight':
        setPan((current) => ({ ...current, x: current.x - KEYBOARD_PAN }));
        break;
      case 'ArrowUp':
        setPan((current) => ({ ...current, y: current.y + KEYBOARD_PAN }));
        break;
      case 'ArrowDown':
        setPan((current) => ({ ...current, y: current.y - KEYBOARD_PAN }));
        break;
      case '+':
      case '=':
        changeZoom(ZOOM_STEP);
        break;
      case '-':
        changeZoom(1 / ZOOM_STEP);
        break;
      case '0':
        fitGraph();
        break;
      default:
        return;
    }
    event.preventDefault();
  }

  const zoomPercent = Math.round(zoom * 100);
  const projectLabel = project.name || project.artifactId || 'Maven project';
  const heading = (
    <div className="graph-heading">
      <div>
        <p className="eyebrow">Dependency graph</p>
        <h3 id={headingId}>Direct-dependency graph</h3>
        <p className="muted">
          The project root and its declared direct dependencies and build plugins. No
          transitive relationships are inferred.
        </p>
      </div>
      <span className="badge badge-muted">
        {graphable.length} direct {graphable.length === 1 ? 'artifact' : 'artifacts'}
      </span>
    </div>
  );

  if (graphable.length === 0) {
    return (
      <section className="dependency-graph" aria-labelledby={headingId}>
        {heading}
        <div className="graph-empty empty-state" role="status">
          <p className="empty">No direct dependencies or build plugins to graph.</p>
          <p className="muted">
            This pom.xml does not declare any graphable artifacts. Add a dependency or
            build plugin, then analyse it again.
          </p>
        </div>
      </section>
    );
  }

  return (
    <section className="dependency-graph" aria-labelledby={headingId}>
      {heading}

      <div className="graph-toolbar">
        <div className="graph-controls" role="group" aria-label="Graph navigation">
          <button
            type="button"
            className="btn btn-sm"
            aria-label="Zoom out"
            onClick={() => changeZoom(1 / ZOOM_STEP)}
            disabled={zoom <= ZOOM_MIN}
          >
            −
          </button>
          <span className="graph-zoom" aria-live="polite">
            {zoomPercent}%
          </span>
          <button
            type="button"
            className="btn btn-sm"
            aria-label="Zoom in"
            onClick={() => changeZoom(ZOOM_STEP)}
            disabled={zoom >= ZOOM_MAX}
          >
            +
          </button>
          <button type="button" className="btn btn-sm btn-ghost" onClick={fitGraph}>
            Fit graph
          </button>
        </div>
        <p className="graph-hint">
          Drag to pan · use the zoom controls or arrow keys · select a node for details
        </p>
      </div>

      <ul className="graph-legend" aria-label="Graph legend">
        <li>
          <span className="graph-legend-dot graph-legend-dot--root" aria-hidden="true" />
          Project root
        </li>
        {STATUSES.map((status) => (
          <li key={status}>
            <span
              className={`graph-legend-dot graph-legend-dot--${statusClass(status)}`}
              aria-hidden="true"
            />
            {statusLabel(status)}
          </li>
        ))}
        <li>
          <span className="graph-legend-line" aria-hidden="true" />
          Build plugin
        </li>
      </ul>

      <div className="graph-layout">
        <div className="graph-canvas">
          <svg
            ref={svgRef}
            className={`dependency-graph-svg${isPanning ? ' is-panning' : ''}`}
            viewBox={`0 0 ${layout.width} ${layout.height}`}
            role="group"
            aria-labelledby={`${titleId} ${descriptionId}`}
            tabIndex={0}
            onPointerDown={handlePointerDown}
            onPointerMove={handlePointerMove}
            onPointerUp={stopPanning}
            onPointerCancel={stopPanning}
            onLostPointerCapture={() => {
              dragRef.current = null;
              setIsPanning(false);
            }}
            onKeyDown={handleGraphKeyDown}
          >
            <title id={titleId}>Direct-dependency graph for {projectLabel}</title>
            <desc id={descriptionId}>
              The project root connects to {directDependencies.length} declared{' '}
              {directDependencies.length === 1 ? 'dependency' : 'dependencies'} and{' '}
              {plugins.length} build {plugins.length === 1 ? 'plugin' : 'plugins'}. Build
              plugins are shown in a separate lane. No transitive dependencies are shown.
            </desc>

            <g transform={`translate(${pan.x} ${pan.y}) scale(${zoom})`}>
              {layout.lanes.map((lane) => (
                <g key={lane.key}>
                  <rect
                    x={lane.x}
                    y={lane.y}
                    width={lane.width}
                    height={lane.height}
                    rx={14}
                    className={`graph-lane${lane.plugin ? ' graph-lane--plugins' : ''}`}
                  />
                  <text
                    x={lane.x + LANE_PAD}
                    y={lane.y + 22}
                    className="graph-lane-title"
                  >
                    {lane.title} · {lane.count}
                  </text>
                </g>
              ))}

              <g aria-hidden="true">
                {layout.nodes.map((node) => {
                  const token = statusClass(node.dependency.status);
                  const plugin = node.dependency.category === 'PLUGIN';
                  return (
                    <path
                      key={node.key}
                      d={edgePath(layout, node)}
                      className={`graph-edge graph-edge--${token}${
                        plugin ? ' graph-edge--plugin' : ''
                      }`}
                    />
                  );
                })}
              </g>

              <g
                role="button"
                tabIndex={0}
                aria-label={`${projectLabel}, project root, ${directDependencies.length} ${
                  directDependencies.length === 1 ? 'dependency' : 'dependencies'
                } and ${plugins.length} build ${
                  plugins.length === 1 ? 'plugin' : 'plugins'
                }`}
                aria-pressed={selectedKey === 'root'}
                className={`graph-node graph-root${
                  selectedKey === 'root' ? ' is-selected' : ''
                }`}
                onClick={() => selectNode('root')}
                onKeyDown={(event) => handleNodeKeyDown(event, 'root')}
              >
                <rect
                  x={layout.root.x}
                  y={layout.root.y}
                  width={ROOT_WIDTH}
                  height={ROOT_HEIGHT}
                  rx={14}
                  className="graph-node-box graph-root-box"
                />
                <text
                  x={layout.root.x + 16}
                  y={layout.root.y + 26}
                  className="graph-root-title"
                >
                  {truncate(projectLabel, 28)}
                </text>
                <text
                  x={layout.root.x + 16}
                  y={layout.root.y + 46}
                  className="graph-root-coordinate"
                >
                  {truncate(projectCoordinate(project), 30)}
                </text>
                <text
                  x={layout.root.x + 16}
                  y={layout.root.y + 68}
                  className="graph-root-meta"
                >
                  Project root · {project.packaging ?? 'jar'}
                </text>
                <title>{`${projectLabel} (${projectCoordinate(project)})`}</title>
              </g>

              {layout.nodes.map((node) => {
                const dependency = node.dependency;
                const token = statusClass(dependency.status);
                const plugin = dependency.category === 'PLUGIN';
                return (
                  <g
                    key={node.key}
                    role="button"
                    tabIndex={0}
                    aria-label={nodeLabel(dependency)}
                    aria-pressed={selectedKey === node.key}
                    className={`graph-node graph-node--${token}${
                      plugin ? ' graph-node--plugin' : ''
                    }${selectedKey === node.key ? ' is-selected' : ''}`}
                    onClick={() => selectNode(node.key)}
                    onKeyDown={(event) => handleNodeKeyDown(event, node.key)}
                  >
                    <rect
                      x={node.x}
                      y={node.y}
                      width={NODE_WIDTH}
                      height={NODE_HEIGHT}
                      rx={12}
                      className="graph-node-box"
                    />
                    <circle
                      cx={node.x + NODE_WIDTH - 15}
                      cy={node.y + 17}
                      r={5}
                      className={`graph-status-dot graph-status-dot--${token}`}
                    />
                    <text
                      x={node.x + 14}
                      y={node.y + 22}
                      className="graph-node-title"
                    >
                      {truncate(dependency.artifactId ?? 'Unknown artifact', 27)}
                    </text>
                    <text
                      x={node.x + 14}
                      y={node.y + 40}
                      className="graph-node-subtitle"
                    >
                      {truncate(dependency.groupId ?? '?', 30)}
                    </text>
                    <text
                      x={node.x + 14}
                      y={node.y + 57}
                      className="graph-node-meta"
                    >
                      {truncate(
                        `${plugin ? 'build plugin' : 'dependency'} · ${statusLabel(
                          dependency.status
                        )} · ${dependency.version ?? 'version unresolved'}`,
                        38
                      )}
                    </text>
                    <title>{coordinates(dependency)}</title>
                  </g>
                );
              })}
            </g>
          </svg>
        </div>

        <aside
          className="graph-detail-panel"
          aria-label="Selected graph node"
          aria-live="polite"
        >
          <p className="eyebrow">Selected node</p>
          {selectedDependency ? (
            <>
              <h4>{selectedDependency.artifactId ?? 'Unknown artifact'}</h4>
              <p className="graph-detail-coordinate">
                {coordinates(selectedDependency)}
              </p>
              <StatusBadge status={selectedDependency.status} />
              <dl className="graph-detail-list">
                <div>
                  <dt>Category</dt>
                  <dd>
                    {selectedDependency.category === 'PLUGIN'
                      ? 'Build plugin'
                      : 'Dependency'}
                  </dd>
                </div>
                <div>
                  <dt>Scope</dt>
                  <dd>{selectedDependency.scope || '—'}</dd>
                </div>
                <div>
                  <dt>Type</dt>
                  <dd>{selectedDependency.type || '—'}</dd>
                </div>
                <div>
                  <dt>Classifier</dt>
                  <dd>{selectedDependency.classifier ?? '—'}</dd>
                </div>
                <div>
                  <dt>Optional</dt>
                  <dd>{selectedDependency.optional ? 'Yes' : 'No'}</dd>
                </div>
                <div>
                  <dt>Declared</dt>
                  <dd>{selectedDependency.version ?? 'Unresolved'}</dd>
                </div>
                <div>
                  <dt>Latest</dt>
                  <dd>{selectedDependency.latestVersion ?? '—'}</dd>
                </div>
              </dl>
              {selectedDependency.status === 'MANAGED' && (
                <p className="graph-detail-note">
                  No concrete version was resolved. Parent and BOM versions are not
                  downloaded.
                </p>
              )}
              {selectedDependency.lookupError && (
                <p className="graph-detail-note">
                  Lookup note: {selectedDependency.lookupError}
                </p>
              )}
            </>
          ) : (
            <>
              <h4>{project.name}</h4>
              <p className="graph-detail-coordinate">{projectCoordinate(project)}</p>
              <span className="badge badge-muted">Project root</span>
              <dl className="graph-detail-list">
                <div>
                  <dt>Packaging</dt>
                  <dd>{project.packaging ?? 'jar'}</dd>
                </div>
                <div>
                  <dt>Direct dependencies</dt>
                  <dd>{directDependencies.length}</dd>
                </div>
                <div>
                  <dt>Build plugins</dt>
                  <dd>{plugins.length}</dd>
                </div>
                {project.parentArtifactId && (
                  <div>
                    <dt>Parent POM</dt>
                    <dd>
                      {project.parentGroupId ?? '?'}:{project.parentArtifactId}
                      {project.parentVersion ? `:${project.parentVersion}` : ''}
                    </dd>
                  </div>
                )}
              </dl>
              <p className="graph-detail-note">
                The graph shows declared direct artifacts only. Transitive dependencies
                are not resolved or displayed.
              </p>
            </>
          )}
        </aside>
      </div>
    </section>
  );
}
