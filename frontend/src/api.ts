import type { ApiError, AuthResponse, ChatMessage, User } from './types'

export const API_URL = import.meta.env.VITE_API_URL ?? 'http://localhost:8080'

async function request<T>(path: string, options: RequestInit = {}, token?: string): Promise<T> {
  const headers = new Headers(options.headers)
  headers.set('Content-Type', 'application/json')
  if (token) {
    headers.set('Authorization', `Bearer ${token}`)
  }

  let response: Response
  try {
    response = await fetch(`${API_URL}${path}`, { ...options, headers })
  } catch {
    throw new Error('Cannot reach the backend. Make sure Spring Boot is running on port 8080.')
  }

  if (!response.ok) {
    let error: ApiError = {}
    try {
      error = (await response.json()) as ApiError
    } catch {
      // The response may have no JSON body.
    }
    throw new Error(error.message ?? `Request failed (${response.status})`)
  }

  return response.json() as Promise<T>
}

export function register(payload: { username: string; displayName: string; password: string }) {
  return request<AuthResponse>('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function login(payload: { username: string; password: string }) {
  return request<AuthResponse>('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function getMe(token: string) {
  return request<User>('/api/auth/me', {}, token)
}

export function getUsers(token: string) {
  return request<User[]>('/api/users', {}, token)
}

export function getHistory(token: string, username: string) {
  return request<ChatMessage[]>(`/api/messages/${encodeURIComponent(username)}?limit=200`, {}, token)
}
