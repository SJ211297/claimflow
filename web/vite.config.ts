import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  server: {
    // 기본값 5173은 Windows가 예약해 둔 포트 범위에 걸려 열리지 않을 때가 있다.
    port: 3000,
    strictPort: true,
    // 브라우저에는 화면과 API가 같은 주소로 보인다. 그래서 CORS 설정이 필요 없고 SameSite=Strict 세션 쿠키도 그대로 쓸 수 있다.
    proxy: { '/api': 'http://localhost:8080', '/mcp': 'http://localhost:8100' },
  },
  test: { environment: 'jsdom', restoreMocks: true, unstubGlobals: true },
});
