import { FormEvent, useEffect, useState } from 'react'
import { getMe, login, register } from './api'
import Chat from './components/Chat'
import type { AuthResponse } from './types'

const SESSION_KEY = 'localchat-session'

function readSession(): AuthResponse | null {
  try {
    const value = localStorage.getItem(SESSION_KEY)
    return value ? (JSON.parse(value) as AuthResponse) : null
  } catch {
    localStorage.removeItem(SESSION_KEY)
    return null
  }
}

export default function App() {
  const [session, setSession] = useState<AuthResponse | null>(() => readSession())
  const [checkingSession, setCheckingSession] = useState(Boolean(session))

  useEffect(() => {
    if (!session) {
      setCheckingSession(false)
      return
    }

    let cancelled = false
    getMe(session.token)
      .then((user) => {
        if (!cancelled) {
          const refreshed = { ...session, user }
          setSession(refreshed)
          localStorage.setItem(SESSION_KEY, JSON.stringify(refreshed))
        }
      })
      .catch(() => {
        if (!cancelled) {
          localStorage.removeItem(SESSION_KEY)
          setSession(null)
        }
      })
      .finally(() => {
        if (!cancelled) setCheckingSession(false)
      })

    return () => {
      cancelled = true
    }
    // Validate only the session that was restored when the app starts.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const handleAuthenticated = (authenticated: AuthResponse) => {
    localStorage.setItem(SESSION_KEY, JSON.stringify(authenticated))
    setSession(authenticated)
  }

  const logout = () => {
    localStorage.removeItem(SESSION_KEY)
    setSession(null)
  }

  if (checkingSession) {
    return (
      <main className="loading-screen">
        <div className="logo-mark">L</div>
        <p>Opening LocalChat…</p>
      </main>
    )
  }

  return session ? (
    <Chat session={session} onLogout={logout} />
  ) : (
    <AuthScreen onAuthenticated={handleAuthenticated} />
  )
}

function AuthScreen({ onAuthenticated }: { onAuthenticated: (session: AuthResponse) => void }) {
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [username, setUsername] = useState('')
  const [displayName, setDisplayName] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    setError('')
    setSubmitting(true)
    try {
      const response = mode === 'login'
        ? await login({ username, password })
        : await register({ username, displayName, password })
      onAuthenticated(response)
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Something went wrong')
    } finally {
      setSubmitting(false)
    }
  }

  const switchMode = () => {
    setMode((current) => (current === 'login' ? 'register' : 'login'))
    setError('')
  }

  return (
    <main className="auth-page">
      <section className="auth-intro">
        <div className="brand-lockup">
          <span className="logo-mark">L</span>
          <span>LocalChat</span>
        </div>
        <div>
          <p className="eyebrow">PRIVATE. LOCAL. INSTANT.</p>
          <h1>Messages that stay<br />on your machine.</h1>
          <p className="intro-copy">
            A simple one-to-one messenger for your local network of browsers—powered by Spring Boot,
            WebSockets, and MySQL.
          </p>
        </div>
        <div className="feature-row">
          <span><i className="status-dot" /> Realtime delivery</span>
          <span>Persistent history</span>
        </div>
      </section>

      <section className="auth-panel">
        <form className="auth-card" onSubmit={submit}>
          <div className="mobile-brand">
            <span className="logo-mark">L</span>
            <span>LocalChat</span>
          </div>
          <p className="eyebrow">{mode === 'login' ? 'WELCOME BACK' : 'CREATE AN ACCOUNT'}</p>
          <h2>{mode === 'login' ? 'Sign in to continue' : 'Join LocalChat'}</h2>
          <p className="form-hint">
            {mode === 'login' ? 'Your conversations are waiting.' : 'Use this account in one of your browsers.'}
          </p>

          {mode === 'register' && (
            <label>
              Display name
              <input
                autoComplete="name"
                maxLength={80}
                onChange={(event) => setDisplayName(event.target.value)}
                placeholder="e.g. Alice"
                required
                value={displayName}
              />
            </label>
          )}

          <label>
            Username
            <input
              autoCapitalize="none"
              autoComplete="username"
              minLength={3}
              onChange={(event) => setUsername(event.target.value)}
              pattern="[a-zA-Z0-9_]+"
              placeholder="your_username"
              required
              value={username}
            />
          </label>

          <label>
            Password
            <input
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
              minLength={8}
              onChange={(event) => setPassword(event.target.value)}
              placeholder="At least 8 characters"
              required
              type="password"
              value={password}
            />
          </label>

          {error && <div className="error-banner" role="alert">{error}</div>}

          <button className="primary-button" disabled={submitting} type="submit">
            {submitting ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Create account'}
          </button>

          <p className="switch-mode">
            {mode === 'login' ? 'New to LocalChat?' : 'Already have an account?'}{' '}
            <button onClick={switchMode} type="button">
              {mode === 'login' ? 'Create an account' : 'Sign in'}
            </button>
          </p>
        </form>
      </section>
    </main>
  )
}
