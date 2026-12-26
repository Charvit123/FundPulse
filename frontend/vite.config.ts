import { appendFile, readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { loadEnv, type Plugin } from 'vite';
import { defineConfig } from 'vitest/config';

const LICENCES = 'licenses.txt';

/** Vite lists the licences of scripts only. Fonts are bundled too. */
function fontLicences(...packages: string[]): Plugin {
  return {
    name: 'font-licences',
    apply: 'build',
    async writeBundle({ dir }) {
      for (const name of packages) {
        const text = await readFile(
          join(import.meta.dirname, 'node_modules', name, 'LICENSE'),
          'utf8',
        );
        await appendFile(join(dir!, LICENCES), `\n## ${name} (OFL-1.1)\n\n${text}\n`);
      }
    },
  };
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, import.meta.dirname, 'FUNDPULSE_');
  const proxy = {
    '/api': {
      target: env.FUNDPULSE_API_PROXY_TARGET ?? 'http://localhost:8080',
      changeOrigin: true,
    },
  };

  return {
    plugins: [
      react(),
      tailwindcss(),
      fontLicences('@fontsource-variable/figtree', '@fontsource-variable/source-serif-4'),
    ],
    resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
    // Licences of the bundled software, which most of them require to be passed on.
    build: { license: { fileName: LICENCES } },
    server: { port: 5173, strictPort: true, proxy },
    preview: { port: 4173, strictPort: true, proxy },
    test: {
      environment: 'jsdom',
      include: ['src/**/*.test.{ts,tsx}'],
      setupFiles: './src/test/setup.ts',
      restoreMocks: true,
      unstubAllGlobals: true,
      coverage: { include: ['src/**/*.{ts,tsx}'], exclude: ['src/test/**', 'src/main.tsx'] },
    },
  };
});
