import { defineConfig, type Plugin } from 'vite'
import react from '@vitejs/plugin-react'

const host = process.env.TAURI_DEV_HOST

// noVNC's browser.js sets `supportsWebCodecsH264Decode = await ...` at module
// top level. Rollup cannot emit that as a classic (non-module) script, and the
// Android WebView refuses the module script entirely. Rewrite the single
// top-level await into a fire-and-forget promise so the bundle stays IIFE-safe;
// the value only selects the H.264 decode path inside RFB, so a late async
// update is harmless.
function lowerNoVncTopLevelAwait(): Plugin {
  return {
    name: 'hermes-lower-novnc-tla',
    enforce: 'pre',
    transform(code, id) {
      if (!/node_modules[\\/]@novnc[\\/]novnc[\\/]core[\\/]util[\\/]browser\.js$/.test(id)) return
      return code.replace(
        'supportsWebCodecsH264Decode = await _checkWebCodecsH264DecodeSupport();',
        '_checkWebCodecsH264DecodeSupport().then((value) => { supportsWebCodecsH264Decode = value; }).catch(() => {});',
      )
    },
  }
}

// Vite emits the entry as `<script type="module" crossorigin>` regardless of the
// Rollup output format. That forces a CORS-mode fetch, which the Android WebView
// refuses for tauri.localhost. Rewrite it to a classic script once the IIFE
// bundle is in place.
function classicEntryScript(): Plugin {
  return {
    name: 'hermes-classic-entry-script',
    enforce: 'post',
    transformIndexHtml(html) {
      // `defer` keeps the classic script out of the synchronous head execution
      // order: it must run only after <body> (and #root) is parsed.
      return html.replace(
        /<script type="module"( crossorigin)? src="([^"]+)"><\/script>/g,
        '<script defer src="$2"></script>',
      )
    },
  }
}

export default defineConfig({
  plugins: [lowerNoVncTopLevelAwait(), react(), classicEntryScript()],
  server: {
    host: host || '127.0.0.1',
    port: 1420,
    strictPort: true,
    hmr: host ? { protocol: 'ws', host, port: 1421 } : undefined,
    // The Rust side rebuilds constantly inside src-tauri/target. Watching those
    // artifacts makes the frontend watcher crash with EBUSY on Windows while
    // Cargo is mid-write, so the native build directory is excluded.
    watch: { ignored: ['**/src-tauri/**', '**/.git/**'] },
  },
  build: {
    // Android WebView refuses Tauri's ES-module scripts served from
    // tauri.localhost (CORS/MIME). Emit a single classic IIFE bundle instead:
    // no type="module", no crossorigin, no top-level await, and syntax down to
    // es2019 so an older/misconfigured WebView still parses it.
    target: 'es2019',
    rollupOptions: {
      output: {
        format: 'iife',
        inlineDynamicImports: true,
      },
    },
  },
})
