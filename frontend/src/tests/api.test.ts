import { describe, it, expect, vi, beforeEach } from 'vitest';

const hoisted = vi.hoisted(() => {
  const mockHttp = {
    post: vi.fn(),
    get: vi.fn(),
    delete: vi.fn(),
  };
  return { mockHttp };
});

vi.mock('axios', () => ({
  default: { create: () => hoisted.mockHttp },
}));

import * as api from '../api/client';

describe('API client', () => {
  beforeEach(() => {
    hoisted.mockHttp.post.mockReset();
    hoisted.mockHttp.get.mockReset();
    hoisted.mockHttp.delete.mockReset();
    hoisted.mockHttp.post.mockResolvedValue({ data: {} });
    hoisted.mockHttp.get.mockResolvedValue({ data: [] });
    hoisted.mockHttp.delete.mockResolvedValue({ data: undefined });
  });

  it('analyzePom posts to /analyze with the pom content', async () => {
    hoisted.mockHttp.post.mockResolvedValueOnce({
      data: { name: 'demo', dependencies: [], stats: {} },
    });
    await api.analyzePom('demo', '<project/>');
    expect(hoisted.mockHttp.post).toHaveBeenCalledWith('/analyze', {
      name: 'demo',
      pomContent: '<project/>',
    });
  });

  it('listProjects GETs /projects', async () => {
    hoisted.mockHttp.get.mockResolvedValueOnce({ data: [{ id: 1, name: 'x' }] });
    const result = await api.listProjects();
    expect(hoisted.mockHttp.get).toHaveBeenCalledWith('/projects');
    expect(result).toHaveLength(1);
  });

  it('createProjectFromPom posts to /projects', async () => {
    await api.createProjectFromPom(undefined, '<project/>');
    expect(hoisted.mockHttp.post).toHaveBeenCalledWith('/projects', {
      name: undefined,
      pomContent: '<project/>',
    });
  });

  it('deleteProject DELETEs /projects/:id', async () => {
    await api.deleteProject(42);
    expect(hoisted.mockHttp.delete).toHaveBeenCalledWith('/projects/42');
  });

  it('refreshProject POSTs to /projects/:id/refresh', async () => {
    await api.refreshProject(7);
    expect(hoisted.mockHttp.post).toHaveBeenCalledWith('/projects/7/refresh');
  });
});
