import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { getHistory, getMe, getUsers, login, register } from './api'

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('API client', () => {
  const fetchMock = vi.fn()

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('register sends the expected JSON payload', async () => {
    const response = {
      token: 'register-token',
      user: { id: 1, username: 'alice', displayName: 'Alice', createdAt: '2026-01-01T00:00:00Z' },
    }
    fetchMock.mockResolvedValueOnce(jsonResponse(response, 201))

    await expect(register({
      username: 'alice',
      displayName: 'Alice',
      password: 'password123',
    })).resolves.toEqual(response)

    expect(fetchMock).toHaveBeenCalledOnce()
    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe('http://localhost:8080/api/auth/register')
    expect(options.method).toBe('POST')
    expect(JSON.parse(options.body as string)).toEqual({
      username: 'alice',
      displayName: 'Alice',
      password: 'password123',
    })
  })

  it('login sends credentials to the login endpoint', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({ token: 'login-token', user: {} }))

    await login({ username: 'alice', password: 'password123' })

    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe('http://localhost:8080/api/auth/login')
    expect(options.method).toBe('POST')
    expect(JSON.parse(options.body as string)).toEqual({
      username: 'alice',
      password: 'password123',
    })
  })

  it('getMe includes the bearer token', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({
      id: 1,
      username: 'alice',
      displayName: 'Alice',
      createdAt: '2026-01-01T00:00:00Z',
    }))

    await getMe('my-jwt')

    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    const headers = options.headers as Headers
    expect(url).toBe('http://localhost:8080/api/auth/me')
    expect(headers.get('Authorization')).toBe('Bearer my-jwt')
    expect(headers.get('Content-Type')).toBe('application/json')
  })

  it('getUsers requests the authenticated user directory', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse([]))

    await expect(getUsers('directory-token')).resolves.toEqual([])

    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe('http://localhost:8080/api/users')
    expect((options.headers as Headers).get('Authorization')).toBe('Bearer directory-token')
  })

  it('getHistory URL-encodes the participant and requests the maximum UI page', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse([]))

    await getHistory('history-token', 'bob/smith jr')

    const [url, options] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe('http://localhost:8080/api/messages/bob%2Fsmith%20jr?limit=200')
    expect((options.headers as Headers).get('Authorization')).toBe('Bearer history-token')
  })

  it('surfaces the structured backend error message', async () => {
    fetchMock.mockResolvedValueOnce(jsonResponse({
      status: 400,
      message: 'Username is already taken',
    }, 400))

    await expect(register({
      username: 'alice',
      displayName: 'Alice',
      password: 'password123',
    })).rejects.toThrow('Username is already taken')
  })

  it('falls back to the HTTP status when an error is not JSON', async () => {
    fetchMock.mockResolvedValueOnce(new Response('Bad gateway', { status: 502 }))

    await expect(getUsers('token')).rejects.toThrow('Request failed (502)')
  })

  it('turns a network failure into an actionable backend message', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('connection refused'))

    await expect(login({
      username: 'alice',
      password: 'password123',
    })).rejects.toThrow(
      'Cannot reach the backend. Make sure Spring Boot is running on port 8080.',
    )
  })
})
