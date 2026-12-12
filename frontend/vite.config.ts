/// <reference types="vitest" />
import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // Accept the Arena preview host (and any other *.e2b.app alias) in addition
    // to localhost; Vite 8 rejects unknown hosts by default.
    allowedHosts: ['.e2b.app'],
    proxy: {
      // Forward API calls to the Spring Boot backend during development.
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
  test: {
    globals: true,
    environment: 'jsdom',
    setupFiles: './src/tests/setup.ts',
    css: false,
  },
});
