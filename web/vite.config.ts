import path from 'node:path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      '@': path.resolve(import.meta.dirname, './src'),
    },
  },
  // 빌드: 페이지는 App.tsx에서 라우트별 청크(lazy). 자주 안 바뀌는 라이브러리는 따로 묶어 배포 뒤에도 캐시를 재사용한다
  build: {
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            { name: 'vendor-react', test: /node_modules[\\/](react|react-dom|scheduler|react-router)[\\/]/ },
            { name: 'vendor-radix', test: /node_modules[\\/](radix-ui|@radix-ui)[\\/]/ },
          ],
        },
      },
    },
  },
  // 개발 서버: VITE_API_BASE_URL을 비우면 API를 같은 주소(/api)로 부르고, 여기서 백엔드로 넘긴다.
  // 브라우저 입장에서는 같은 출처라 CORS를 거치지 않는다
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  // E2E(vite preview): 개발 서버(8080)와 겹치지 않게 E2E 백엔드(8081)로 넘긴다 (playwright.config.ts)
  preview: {
    proxy: {
      '/api': 'http://localhost:8081',
    },
  },
})
