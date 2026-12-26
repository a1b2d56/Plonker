import { cpSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

// The hand-maintained legal pages and screenshots already live in GitHub Pages.
// Reuse them for local development and a standalone dist without copying old bundles.
const docs = new URL('../docs/', import.meta.url);
const publicDir = new URL('./.static/', import.meta.url);
for (const path of ['icon.svg', 'images', 'privacy.html', 'terms.html', 'style.css', 'legal.css', 'base.css', 'tokens.css']) {
  cpSync(new URL(path, docs), new URL(path, publicDir), { recursive: true });
}

export default defineConfig(({ mode }) => ({
  base: './',
  publicDir: fileURLToPath(publicDir),
  plugins: [react(), tailwindcss()],
  build: {
    ...(mode === 'pages' && {
      outDir: fileURLToPath(docs),
      emptyOutDir: false,
      copyPublicDir: false,
    }),
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [{ name: 'react', test: /[\\/]node_modules[\\/](react|react-dom|scheduler)[\\/]/ }],
        },
      },
    },
  },
  server: {
    port: 5174,
  },
}));
