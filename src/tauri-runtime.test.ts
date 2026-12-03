import { afterEach, describe, expect, it, vi } from 'vitest'

import { isTauriRuntime } from './tauri-runtime'

describe('isTauriRuntime', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('is false when the Tauri bridge is absent', () => {
    vi.stubGlobal('window', {})
    expect(isTauriRuntime()).toBe(false)
  })

  it('is false when the Tauri bridge is only partially injected', () => {
    vi.stubGlobal('window', { __TAURI_INTERNALS__: null })
    expect(isTauriRuntime()).toBe(false)
  })

  it('is true when the Tauri bridge is present', () => {
    vi.stubGlobal('window', { __TAURI_INTERNALS__: { metadata: { currentWindow: { label: 'main' } } } })
    expect(isTauriRuntime()).toBe(true)
  })
})
