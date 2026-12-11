import type { AnalysisStats } from '../types';

interface Card {
  label: string;
  value: number;
  tone: string;
}

export default function StatsCards({ stats }: { stats: AnalysisStats }) {
  const cards: Card[] = [
    { label: 'Total', value: stats.total, tone: 'neutral' },
    { label: 'Outdated', value: stats.outdated, tone: stats.outdated > 0 ? 'bad' : 'neutral' },
    { label: 'Up to date', value: stats.upToDate, tone: 'ok' },
    { label: 'Snapshots', value: stats.snapshot, tone: 'warn' },
    { label: 'Unknown', value: stats.unknown, tone: stats.unknown > 0 ? 'unknown' : 'neutral' },
    { label: 'Managed', value: stats.managed, tone: 'muted' },
    { label: 'Plugins', value: stats.plugins, tone: 'neutral' },
    { label: 'Lookup errors', value: stats.dependencyErrors, tone: stats.dependencyErrors > 0 ? 'unknown' : 'neutral' },
  ];

  return (
    <div className="stats-grid">
      {cards.map((c) => (
        <div key={c.label} className={`stat-card stat-${c.tone}`}>
          <div className="stat-value">{c.value}</div>
          <div className="stat-label">{c.label}</div>
        </div>
      ))}
    </div>
  );
}
