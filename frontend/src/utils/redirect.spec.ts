import { describe, expect, it } from 'vitest'

import { resolveLoginRedirect } from './redirect'

describe('resolveLoginRedirect', () => {
  it('缺省与非法值回到首页', () => {
    expect(resolveLoginRedirect(undefined)).toBe('/')
    expect(resolveLoginRedirect('')).toBe('/')
    expect(resolveLoginRedirect('https://evil.example.com')).toBe('/')
    expect(resolveLoginRedirect('//evil.example.com')).toBe('/')
    expect(resolveLoginRedirect('/\\evil.example.com')).toBe('/')
    expect(resolveLoginRedirect('/jw\\foo')).toBe('/')
  })

  it('登录页与认证回调页不参与回跳', () => {
    expect(resolveLoginRedirect('/login')).toBe('/')
    expect(resolveLoginRedirect('/login?redirect=/jw')).toBe('/')
    expect(resolveLoginRedirect('/auth/callback?code=1')).toBe('/')
  })

  it('保留站内目标路径', () => {
    expect(resolveLoginRedirect('/')).toBe('/')
    expect(resolveLoginRedirect('/jw')).toBe('/jw')
    expect(resolveLoginRedirect('/library?tab=paid')).toBe('/library?tab=paid')
    expect(resolveLoginRedirect('/holes')).toBe('/holes')
  })
})
