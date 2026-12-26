import react from '@vitejs/plugin-react'
import { loadEnv } from 'vite'
import { defineConfig } from 'vitest/config'
import { fileURLToPath } from 'node:url'
import tailwindcss from '@tailwindcss/vite'

const workspace = fileURLToPath(new URL('..', import.meta.url))

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, workspace, '')
  const target = env.API_PROXY_TARGET || 'http://127.0.0.1:8080'
  return {
    plugins: [
      react(), 
      tailwindcss(),
    ],
    envDir: workspace,
    server: {
      host: '127.0.0.1', port: 5173, strictPort: true,
      proxy: {
        '/api': { target, changeOrigin: true },
        '/actuator/health': { target, changeOrigin: true },
      },
    },
    test: {
      environment: 'jsdom', setupFiles: './src/test/setup.js',
      restoreMocks: true, clearMocks: true,
    },
  }
})
