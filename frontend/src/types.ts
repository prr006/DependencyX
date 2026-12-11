export type DependencyStatus =
  | 'UP_TO_DATE'
  | 'OUTDATED'
  | 'SNAPSHOT'
  | 'UNKNOWN'
  | 'MANAGED';

export type DependencyCategory = 'DEPENDENCY' | 'PLUGIN';

export interface Dependency {
  id?: number;
  groupId: string | null;
  artifactId: string | null;
  version: string | null;
  scope: string;
  type: string;
  classifier: string | null;
  optional: boolean;
  category: DependencyCategory;
  latestVersion: string | null;
  status: DependencyStatus;
  outdated: boolean;
  lookupError: string | null;
}

export interface AnalysisStats {
  total: number;
  outdated: number;
  upToDate: number;
  snapshot: number;
  unknown: number;
  managed: number;
  plugins: number;
  dependencyErrors: number;
}

export interface ProjectDetail {
  id?: number;
  name: string;
  groupId: string | null;
  artifactId: string | null;
  version: string | null;
  packaging: string | null;
  parentGroupId: string | null;
  parentArtifactId: string | null;
  parentVersion: string | null;
  createdAt: string | null;
  updatedAt: string | null;
  dependencies: Dependency[];
  stats: AnalysisStats;
}

export interface ProjectSummary {
  id: number;
  name: string;
  groupId: string | null;
  artifactId: string | null;
  version: string | null;
  dependencyCount: number;
  outdatedCount: number;
  upToDateCount: number;
  unknownCount: number;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface ApiError {
  status: number;
  error: string;
  message: string;
  timestamp: string;
}
