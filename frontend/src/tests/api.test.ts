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

  it('uploads a pom using multipart form data', async () => {
    const file = new File(['<project/>'], 'pom.xml', { type: 'application/xml' });
    await api.analyzePomFile('demo', file);
    expect(hoisted.mockHttp.post).toHaveBeenCalledWith(
      '/analyze/upload',
      expect.any(FormData)
    );
    const form = hoisted.mockHttp.post.mock.calls[0][1] as FormData;
    expect(form.get('name')).toBe('demo');
    expect(form.get('file')).toBe(file);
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

describe('getApiErrorMessage', () => {
  it('prefers the backend ApiError message', () => {
    expect(
      api.getApiErrorMessage(
        { response: { data: { message: 'The pom.xml could not be parsed.' } } },
        'fallback'
      )
    ).toBe('The pom.xml could not be parsed.');
  });

  it('keeps useful non-Axios error messages', () => {
    expect(api.getApiErrorMessage(new Error('Network Error'), 'fallback')).toBe('Network Error');
  });

  it('hides generic Axios status messages', () => {
    expect(
      api.getApiErrorMessage(new Error('Request failed with status code 500'), 'fallback')
    ).toBe('fallback');
  });
});
