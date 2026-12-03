/**
 * True only inside a real Tauri host (the Android/iOS WebView or the desktop
 * shell). The Tauri bridge injects `window.__TAURI_INTERNALS__` before any page
 * script runs; without it, `@tauri-apps/api` window/app helpers throw as soon
 * as they are touched (e.g. `getCurrentWindow()` reads `.metadata` off it).
 *
 * The web build is meant to stay usable as a development shell, so every
 * startup-time Tauri call must degrade to a no-op when the bridge is absent
 * instead of crashing the whole React tree into a blank screen.
 */
export function isTauriRuntime(): boolean {
  if (typeof window === 'undefined') return false
  const w = window as Window & { __TAURI_INTERNALS__?: unknown }
  return typeof w.__TAURI_INTERNALS__ === 'object' && w.__TAURI_INTERNALS__ !== null
}
