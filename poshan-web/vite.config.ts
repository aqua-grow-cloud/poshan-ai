import { fileURLToPath } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// The API owns login and the session cookie, so the browser must see one origin.
// In development Vite forwards these paths to poshan-api and keeps the original Host header,
// which makes the API build its OAuth redirect URI for this origin.
const apiPaths = ['/api', '/oauth2', '/login', '/logout']
const apiTarget = process.env.POSHAN_API_URL ?? 'http://localhost:8080'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    port: 5173,
    strictPort: true,
    proxy: Object.fromEntries(apiPaths.map((path) => [path, { target: apiTarget, changeOrigin: false }])),
  },
  test: {
    environment: 'jsdom',
    // A phone far away from every market: a time that is right here does not come from the device by chance.
    env: { TZ: 'Asia/Tokyo' },
    environmentOptions: { jsdom: { url: 'http://localhost:5173' } },
    setupFiles: ['./src/test/setup.ts'],
    restoreMocks: true,
  },
})
