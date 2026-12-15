import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// El front llama a /api/... en su propio origen (localhost:5173) y Vite lo reenvía a la API.
// Así no dependemos de CORS ni del puerto en el que arranque Vite.
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '.', '');
  const target = env.DUELMON_API_TARGET || 'http://localhost:8080';

  return {
    plugins: [react()],
    server: {
      port: 5173,
      proxy: {
        '/api': {
          target,
          changeOrigin: true,
          configure: (proxy) => {
            // Sin cabecera Origin la API no aplica CORS a estas peticiones (vienen del proxy, no del navegador)
            proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'));
          },
        },
        // Sprites, gritos y avatares también por el mismo origen: así el front puede leer los píxeles
        // de los sprites para apoyar cada Pokémon en su plataforma (ver src/lib/spriteBaseline.ts)
        '/static': {
          target,
          changeOrigin: true,
          configure: (proxy) => {
            proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'));
          },
        },
      },
    },
  };
});
