import { describe, expect, it } from 'vitest'

import { defaultHermesEndpoint, isLoopbackEndpoint } from './default-endpoint'

describe('defaultHermesEndpoint', () => {
  it('falls back to the host loopback when no build-time gateway is set', () => {
    expect(defaultHermesEndpoint).toBe('http://127.0.0.1:9119')
  })
})

describe('isLoopbackEndpoint', () => {
  it('recognises loopback hosts in any spelling', () => {
    expect(isLoopbackEndpoint('http://127.0.0.1:9119')).toBe(true)
    expect(isLoopbackEndpoint('http://localhost:9119')).toBe(true)
    expect(isLoopbackEndpoint('http://[::1]:9119')).toBe(true)
  })

  it('rejects a public gateway and a tailnet host', () => {
    expect(isLoopbackEndpoint('https://hm.fflab.party')).toBe(false)
    expect(isLoopbackEndpoint('http://100.118.101.75:9119')).toBe(false)
  })
})
