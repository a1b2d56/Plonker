# Plonker website

GitHub Pages serves [the project website](https://a1b2d56.github.io/Plonker/) from `main/docs`. The browser music player lives in `web/`.

Use Node.js 22.12 or newer and run these commands from the repository root.

```sh
cd site
npm ci
npm run dev
```

For a local production preview, run `npm run build` and then `npm run preview`. Vite copies the shared images and legal pages from `docs/` into the local build.

To publish, run `npm run build:pages` in this folder. It type-checks the site, writes `docs/index.html` and creates hashed bundles in `docs/assets/`. Commit the source and generated files together. Remove obsolete generated bundles when their filenames change. Keep the hand-maintained pages, images, verification file and technical notes in `docs/`.

The download picker checks GitHub for a complete release covering all nine APKs. Update the fallback in `src/data/plonkerData.ts` and the release timeline when publishing a new version.
