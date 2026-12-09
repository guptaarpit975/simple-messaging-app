import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { getMe, login, register } from './api'
import type { AuthResponse, User } from './types'

vi.mock('./api', () => ({
  getMe: vi.fn(),
  login: vi.fn(),
  register: vi.fn(),
}))

vi.mock('./components/Chat', () => ({
  default: ({ session, onLogout }: { session: AuthResponse; onLogout: () => void }) => (
    <div data-testid="chat-screen">
      <span>{session.user.displayName}</span>
      <button onClick={onLogout} type="button">Mock logout</button>
    </div>
  ),
}))

const alice: User = {
  id: 1,
  username: 'alice',
  displayName: 'Alice',
  createdAt: '2026-01-01T00:00:00.000Z',
}

const session: AuthResponse = {
  token: 'alice-token',
  user: alice,
}

describe('App authentication flow', () => {
  const mockedGetMe = vi.mocked(getMe)
  const mockedLogin = vi.mocked(login)
  const mockedRegister = vi.mocked(register)

  beforeEach(() => {
    localStorage.clear()
    mockedGetMe.mockReset()
    mockedLogin.mockReset()
    mockedRegister.mockReset()
  })

  it('shows the login form when no session is stored', () => {
    render(<App />)

    expect(screen.getByRole('heading', { name: 'Sign in to continue' })).toBeInTheDocument()
    expect(screen.getByLabelText('Username')).toBeInTheDocument()
    expect(screen.getByLabelText('Password')).toBeInTheDocument()
    expect(screen.queryByLabelText('Display name')).not.toBeInTheDocument()
  })

  it('switches from login to registration mode', async () => {
    const user = userEvent.setup()
    render(<App />)

    await user.click(screen.getByRole('button', { name: 'Create an account' }))

    expect(screen.getByRole('heading', { name: 'Join LocalChat' })).toBeInTheDocument()
    expect(screen.getByLabelText('Display name')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Create account' })).toBeInTheDocument()
  })

  it('submits login credentials and persists the returned session', async () => {
    const user = userEvent.setup()
    mockedLogin.mockResolvedValue(session)
    render(<App />)

    await user.type(screen.getByLabelText('Username'), 'alice')
    await user.type(screen.getByLabelText('Password'), 'password123')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByTestId('chat-screen')).toHaveTextContent('Alice')
    expect(mockedLogin).toHaveBeenCalledWith({
      username: 'alice',
      password: 'password123',
    })
    expect(JSON.parse(localStorage.getItem('localchat-session') ?? '{}')).toEqual(session)
  })

  it('submits all fields when registering', async () => {
    const user = userEvent.setup()
    mockedRegister.mockResolvedValue(session)
    render(<App />)

    await user.click(screen.getByRole('button', { name: 'Create an account' }))
    await user.type(screen.getByLabelText('Display name'), 'Alice')
    await user.type(screen.getByLabelText('Username'), 'alice')
    await user.type(screen.getByLabelText('Password'), 'password123')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByTestId('chat-screen')).toBeInTheDocument()
    expect(mockedRegister).toHaveBeenCalledWith({
      displayName: 'Alice',
      username: 'alice',
      password: 'password123',
    })
  })

  it('shows authentication errors without leaving the form', async () => {
    const user = userEvent.setup()
    mockedLogin.mockRejectedValue(new Error('Invalid username or password'))
    render(<App />)

    await user.type(screen.getByLabelText('Username'), 'alice')
    await user.type(screen.getByLabelText('Password'), 'wrong-password')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid username or password')
    expect(screen.getByRole('heading', { name: 'Sign in to continue' })).toBeInTheDocument()
    expect(localStorage.getItem('localchat-session')).toBeNull()
  })

  it('validates a restored session and refreshes its user profile', async () => {
    const refreshedUser = { ...alice, displayName: 'Alice Updated' }
    localStorage.setItem('localchat-session', JSON.stringify(session))
    mockedGetMe.mockResolvedValue(refreshedUser)

    render(<App />)

    expect(screen.getByText('Opening LocalChat…')).toBeInTheDocument()
    expect(await screen.findByTestId('chat-screen')).toHaveTextContent('Alice Updated')
    expect(mockedGetMe).toHaveBeenCalledWith('alice-token')
    expect(JSON.parse(localStorage.getItem('localchat-session') ?? '{}').user)
      .toEqual(refreshedUser)
  })

  it('clears an expired restored session and returns to login', async () => {
    localStorage.setItem('localchat-session', JSON.stringify(session))
    mockedGetMe.mockRejectedValue(new Error('Unauthorized'))

    render(<App />)

    expect(await screen.findByRole('heading', { name: 'Sign in to continue' })).toBeInTheDocument()
    expect(localStorage.getItem('localchat-session')).toBeNull()
  })

  it('logs out of an active session and clears local storage', async () => {
    const user = userEvent.setup()
    localStorage.setItem('localchat-session', JSON.stringify(session))
    mockedGetMe.mockResolvedValue(alice)
    render(<App />)

    await user.click(await screen.findByRole('button', { name: 'Mock logout' }))

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Sign in to continue' })).toBeInTheDocument()
    })
    expect(localStorage.getItem('localchat-session')).toBeNull()
  })
})
