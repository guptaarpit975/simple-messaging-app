import { Client } from '@stomp/stompjs'
import { FormEvent, useEffect, useRef, useState } from 'react'
import { API_URL, getHistory, getUsers } from '../api'
import type { AuthResponse, ChatMessage, User } from '../types'

interface ChatProps {
  session: AuthResponse
  onLogout: () => void
}

function avatarText(name: string) {
  return name
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0])
    .join('')
    .toUpperCase()
}

function formatTime(value: string) {
  return new Intl.DateTimeFormat([], { hour: '2-digit', minute: '2-digit' }).format(new Date(value))
}

function mergeMessages(current: ChatMessage[], incoming: ChatMessage[]) {
  const byId = new Map<number, ChatMessage>()
  for (const message of [...current, ...incoming]) byId.set(message.id, message)
  return [...byId.values()].sort((a, b) => {
    const timeDifference = new Date(a.sentAt).getTime() - new Date(b.sentAt).getTime()
    return timeDifference || a.id - b.id
  })
}

export default function Chat({ session, onLogout }: ChatProps) {
  const [users, setUsers] = useState<User[]>([])
  const [selectedUser, setSelectedUser] = useState<User | null>(null)
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [unread, setUnread] = useState<Record<string, number>>({})
  const [draft, setDraft] = useState('')
  const [connected, setConnected] = useState(false)
  const [loadingUsers, setLoadingUsers] = useState(true)
  const [loadingMessages, setLoadingMessages] = useState(false)
  const [error, setError] = useState('')
  const clientRef = useRef<Client | null>(null)
  const selectedUserRef = useRef<User | null>(null)
  const messageEndRef = useRef<HTMLDivElement | null>(null)

  useEffect(() => {
    selectedUserRef.current = selectedUser
  }, [selectedUser])

  const refreshUsers = async () => {
    setLoadingUsers(true)
    try {
      const result = await getUsers(session.token)
      setUsers(result)
      setError('')
      setSelectedUser((current) => current && result.some((user) => user.username === current.username)
        ? current
        : null)
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load users')
    } finally {
      setLoadingUsers(false)
    }
  }

  useEffect(() => {
    void refreshUsers()
    // Fetch once for this authenticated session.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [session.token])

  useEffect(() => {
    const websocketUrl = `${API_URL.replace(/^http/, 'ws')}/ws`
    const client = new Client({
      brokerURL: websocketUrl,
      connectHeaders: { Authorization: `Bearer ${session.token}` },
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      debug: () => undefined,
      onConnect: () => {
        setConnected(true)
        setError('')
        client.subscribe('/user/queue/messages', (frame) => {
          const message = JSON.parse(frame.body) as ChatMessage
          const otherUsername = message.senderUsername === session.user.username
            ? message.recipientUsername
            : message.senderUsername

          if (selectedUserRef.current?.username === otherUsername) {
            setMessages((current) => mergeMessages(current, [message]))
          } else if (message.senderUsername !== session.user.username) {
            setUnread((current) => ({
              ...current,
              [message.senderUsername]: (current[message.senderUsername] ?? 0) + 1,
            }))
          }
        })
      },
      onDisconnect: () => setConnected(false),
      onWebSocketClose: () => setConnected(false),
      onWebSocketError: () => setError('Realtime connection lost. Reconnecting…'),
      onStompError: (frame) => setError(frame.headers.message ?? 'Realtime connection failed'),
    })

    clientRef.current = client
    client.activate()

    return () => {
      clientRef.current = null
      void client.deactivate()
    }
  }, [session.token, session.user.username])

  useEffect(() => {
    if (!selectedUser) {
      setMessages([])
      return
    }

    let cancelled = false
    setLoadingMessages(true)
    getHistory(session.token, selectedUser.username)
      .then((history) => {
        if (!cancelled) {
          setMessages((current) => mergeMessages(history, current.filter((message) => {
            const participants = [message.senderUsername, message.recipientUsername]
            return participants.includes(selectedUser.username) && participants.includes(session.user.username)
          })))
          setError('')
        }
      })
      .catch((caught) => {
        if (!cancelled) setError(caught instanceof Error ? caught.message : 'Could not load chat history')
      })
      .finally(() => {
        if (!cancelled) setLoadingMessages(false)
      })

    return () => {
      cancelled = true
    }
  }, [selectedUser, session.token, session.user.username])

  useEffect(() => {
    messageEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages])

  const selectUser = (user: User) => {
    setMessages([])
    setSelectedUser(user)
    setUnread((current) => ({ ...current, [user.username]: 0 }))
  }

  const sendMessage = (event: FormEvent) => {
    event.preventDefault()
    const content = draft.trim()
    const client = clientRef.current
    if (!content || !selectedUser || !client?.connected) return

    client.publish({
      destination: '/app/chat.send',
      body: JSON.stringify({ recipientUsername: selectedUser.username, content }),
    })
    setDraft('')
  }

  return (
    <main className={`chat-shell ${selectedUser ? 'conversation-open' : ''}`}>
      <aside className="sidebar">
        <header className="sidebar-header">
          <div className="brand-lockup compact">
            <span className="logo-mark">L</span>
            <span>LocalChat</span>
          </div>
          <button className="icon-button" onClick={() => void refreshUsers()} title="Refresh users" type="button">
            ↻
          </button>
        </header>

        <div className="current-user">
          <div className="avatar self">{avatarText(session.user.displayName)}</div>
          <div className="user-copy">
            <strong>{session.user.displayName}</strong>
            <span>@{session.user.username}</span>
          </div>
          <button className="logout-button" onClick={onLogout} type="button">Log out</button>
        </div>

        <div className="people-heading">
          <span>PEOPLE</span>
          <span>{users.length}</span>
        </div>

        <div className="user-list">
          {loadingUsers ? (
            <p className="list-state">Loading people…</p>
          ) : users.length === 0 ? (
            <div className="list-state">
              <strong>No one else is here yet</strong>
              <span>Register another account in a different browser, then refresh.</span>
            </div>
          ) : users.map((user) => (
            <button
              className={`user-row ${selectedUser?.username === user.username ? 'selected' : ''}`}
              key={user.id}
              onClick={() => selectUser(user)}
              type="button"
            >
              <div className="avatar">{avatarText(user.displayName)}</div>
              <div className="user-copy">
                <strong>{user.displayName}</strong>
                <span>@{user.username}</span>
              </div>
              {Boolean(unread[user.username]) && <span className="unread-badge">{unread[user.username]}</span>}
            </button>
          ))}
        </div>

        <footer className="connection-state">
          <i className={connected ? 'status-dot' : 'status-dot offline'} />
          {connected ? 'Realtime connected' : 'Connecting…'}
        </footer>
      </aside>

      <section className="conversation">
        {selectedUser ? (
          <>
            <header className="conversation-header">
              <button className="mobile-back" onClick={() => setSelectedUser(null)} type="button">←</button>
              <div className="avatar">{avatarText(selectedUser.displayName)}</div>
              <div className="user-copy">
                <strong>{selectedUser.displayName}</strong>
                <span>@{selectedUser.username}</span>
              </div>
              <span className={`live-pill ${connected ? '' : 'offline'}`}>
                {connected ? 'LIVE' : 'OFFLINE'}
              </span>
            </header>

            {error && <div className="chat-error" role="alert">{error}</div>}

            <div className="message-list">
              {loadingMessages && messages.length === 0 ? (
                <p className="message-state">Loading messages…</p>
              ) : messages.length === 0 ? (
                <div className="empty-conversation">
                  <div className="empty-icon">✦</div>
                  <h2>Start the conversation</h2>
                  <p>Your message to {selectedUser.displayName} will appear here and be saved in MySQL.</p>
                </div>
              ) : messages.map((message) => {
                const mine = message.senderUsername === session.user.username
                return (
                  <div className={`message-row ${mine ? 'mine' : ''}`} key={message.id}>
                    <div className="message-bubble">
                      <p>{message.content}</p>
                      <time dateTime={message.sentAt}>{formatTime(message.sentAt)}</time>
                    </div>
                  </div>
                )
              })}
              <div ref={messageEndRef} />
            </div>

            <form className="composer" onSubmit={sendMessage}>
              <input
                aria-label="Message"
                autoComplete="off"
                disabled={!connected}
                maxLength={2000}
                onChange={(event) => setDraft(event.target.value)}
                placeholder={connected ? `Message ${selectedUser.displayName}` : 'Waiting for realtime connection…'}
                value={draft}
              />
              <button disabled={!connected || !draft.trim()} type="submit" title="Send message">➤</button>
            </form>
          </>
        ) : (
          <div className="conversation-placeholder">
            <div className="placeholder-art">
              <span>Hi</span>
              <span>Hey!</span>
              <span>●●●</span>
            </div>
            <h1>Your messages, right here.</h1>
            <p>Select someone from the left to open a conversation.</p>
          </div>
        )}
      </section>
    </main>
  )
}
