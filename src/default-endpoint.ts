/**
 * The gateway endpoint this build points at when nothing has been paired yet.
 * Android builds set VITE_HERMES_GATEWAY_URL in the cloud workflow so a fresh
 * install talks to the public gateway instead of the phone's own loopback.
 * Desktop (and any build without the env) keeps 127.0.0.1:9119 — the host's
 * own gateway.
 */
export const defaultHermesEndpoint =
  (import.meta.env.VITE_HERMES_GATEWAY_URL as string | undefined)?.trim().replace(/\/$/, '') ||
  'http://127.0.0.1:9119'

export function isLoopbackEndpoint(endpoint: string): boolean {
  try {
    const host = new URL(endpoint).hostname.toLowerCase()
    return host === 'localhost' || host === '127.0.0.1' || host === '::1' || host === '[::1]'
  } catch {
    return endpoint.includes('127.0.0.1') || endpoint.includes('localhost') || endpoint.includes('[::1]')
  }
}
