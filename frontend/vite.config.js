import { defineConfig } from 'vite'

const backend = process.env.VITE_BACKEND_PROXY || 'http://localhost:8080'

export default defineConfig({
  server: {
    proxy: {
      '/api': backend,
      '/ws': { target: backend, ws: true },
    },
  },
})
