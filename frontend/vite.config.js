import { fileURLToPath, URL } from 'node:url'

import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'BACKEND_ORIGIN')
  const backendOrigin = env.BACKEND_ORIGIN || 'http://localhost:8080'

  return {
    plugins: [vue()],

    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
        // jsmediatags 的主入口会加载 react-native-fs，浏览器使用支持 Blob 的 UMD 版本。
        jsmediatags: fileURLToPath(
          new URL('./node_modules/jsmediatags/dist/jsmediatags.min.js', import.meta.url)
        )
      },
    },

    server: {
      proxy: {
        '/api': {
          target: backendOrigin,
          changeOrigin: true,
          rewrite: (path) => path.replace(/^\/api/, '')
        },
        '/uploads': {
          target: backendOrigin,
          changeOrigin: true
        },
        '/ws/rooms': {
          target: backendOrigin,
          ws: true
        }
      }
    }
  }
})
