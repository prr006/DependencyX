import axios from 'axios';
import type { ProjectDetail, ProjectSummary } from '../types';

/** Axios instance whose base URL is the backend API (proxied in dev). */
const http = axios.create({
  baseURL: '/api',
  headers: { 'Content-Type': 'application/json' },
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
