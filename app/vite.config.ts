import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 8080 落在 Windows 的保留端口段（netsh excludedportrange），dev 固定 18080。
const backend = process.env.ECHOBOOK_API_URL || 'http://127.0.0.1:18080'

export default defineConfig({
  plugins: [vue()],
  server: {
    host: '127.0.0.1',
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': { target: backend, changeOrigin: true },
      '/s/': { target: backend, changeOrigin: true },
    },
  },
  preview: {
    host: '127.0.0.1',
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': { target: backend, changeOrigin: true },
      '/s/': { target: backend, changeOrigin: true },
    },
  },
})
