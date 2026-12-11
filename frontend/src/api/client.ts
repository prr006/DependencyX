import axios from 'axios';
import type { ProjectDetail, ProjectSummary } from '../types';

/** Matches the backend multipart and pomContent limits. */
export const MAX_POM_BYTES = 5_000_000;
export const MAX_PROJECT_NAME_LENGTH = 200;

/** Axios instance whose base URL is the backend API (proxied in dev). */
const http = axios.create({
  baseURL: '/api',
});

/**
 * Analyse a pom.xml without persisting it.
 */
export async function analyzePom(
  name: string | undefined,
  pomContent: string
): Promise<ProjectDetail> {
  const { data } = await http.post<ProjectDetail>('/analyze', { name, pomContent });
  return data;
}

/**
 * Upload a pom.xml file for analysis without persisting it.
 */
export async function analyzePomFile(
  name: string | undefined,
  file: File
): Promise<ProjectDetail> {
  const form = new FormData();
  form.append('file', file);
  if (name) {
    form.append('name', name);
  }
  const { data } = await http.post<ProjectDetail>('/analyze/upload', form);
  return data;
}

/**
 * Analyse and persist a pom.xml as a new project.
 */
export async function createProjectFromPom(
  name: string | undefined,
  pomContent: string
): Promise<ProjectDetail> {
  const { data } = await http.post<ProjectDetail>('/projects', { name, pomContent });
  return data;
}

/**
 * Upload and persist a pom.xml file as a new project.
 */
export async function createProjectFromFile(
  name: string | undefined,
  file: File
): Promise<ProjectDetail> {
  const form = new FormData();
  form.append('file', file);
  if (name) {
    form.append('name', name);
  }
  const { data } = await http.post<ProjectDetail>('/projects/upload', form);
  return data;
}

export async function listProjects(): Promise<ProjectSummary[]> {
  const { data } = await http.get<ProjectSummary[]>('/projects');
  return data;
}

export async function getProject(id: number): Promise<ProjectDetail> {
  const { data } = await http.get<ProjectDetail>(`/projects/${id}`);
  return data;
}

export async function deleteProject(id: number): Promise<void> {
  await http.delete(`/projects/${id}`);
}

export async function refreshProject(id: number): Promise<ProjectDetail> {
  const { data } = await http.post<ProjectDetail>(`/projects/${id}/refresh`);
  return data;
}

/**
 * Extract a safe, user-facing message from an API failure.
 *
 * The backend uses a stable ApiError envelope. We deliberately ignore raw
 * Axios messages such as "Request failed with status code 500" because they
 * are not actionable for users.
 */
export function getApiErrorMessage(error: unknown, fallback: string): string {
  const responseData = (error as { response?: { data?: unknown } } | null)?.response?.data;
  if (responseData && typeof responseData === 'object') {
    const message = (responseData as { message?: unknown }).message;
    if (typeof message === 'string' && message.trim().length > 0) {
      return message.trim();
    }
  }
  if (error instanceof Error) {
    const message = error.message.trim();
    if (message && !message.startsWith('Request failed with status code')) {
      return message;
    }
  }
  return fallback;
}
