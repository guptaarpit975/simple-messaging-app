import type { ChatMessage } from './types'

/**
 * Produces a compact two-character label for the circular user avatar.
 * The fallback prevents an empty display name from creating an invisible avatar.
 */
export function avatarText(name: string): string {
  const initials = name
    .trim()
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0])
    .join('')
    .toUpperCase()

  return initials || '?'
}

/**
 * Formats a server UTC timestamp for the message bubble. Locale and time zone
 * are optional parameters so tests and future callers can request deterministic
 * output while the UI continues to use the browser's local settings.
 */
export function formatTime(
  value: string,
  locales?: Intl.LocalesArgument,
  timeZone?: string,
): string {
  return new Intl.DateTimeFormat(locales, {
    hour: '2-digit',
    minute: '2-digit',
    ...(timeZone ? { timeZone } : {}),
  }).format(new Date(value))
}

/** Returns the participant who is not the currently authenticated user. */
export function getOtherParticipantUsername(
  message: ChatMessage,
  currentUsername: string,
): string {
  return message.senderUsername === currentUsername
    ? message.recipientUsername
    : message.senderUsername
}

/**
 * Checks both possible sender/recipient directions for a one-to-one
 * conversation. This keeps messages from a previously selected contact from
 * leaking into the newly selected conversation during asynchronous loading.
 */
export function messageBelongsToConversation(
  message: ChatMessage,
  currentUsername: string,
  otherUsername: string,
): boolean {
  const sentByCurrentUser = message.senderUsername === currentUsername
    && message.recipientUsername === otherUsername
  const receivedByCurrentUser = message.senderUsername === otherUsername
    && message.recipientUsername === currentUsername
  return sentByCurrentUser || receivedByCurrentUser
}

/** Returns a new unread map without mutating React state. */
export function incrementUnread(
  current: Readonly<Record<string, number>>,
  username: string,
): Record<string, number> {
  return {
    ...current,
    [username]: (current[username] ?? 0) + 1,
  }
}

/**
 * Combines REST history with WebSocket events. Message IDs are the stable
 * deduplication key. Later copies win, allowing a more recent server payload to
 * replace an older in-memory copy. The final list is chronological, with ID as
 * a deterministic tie-breaker for messages written in the same millisecond.
 */
export function mergeMessages(
  current: ReadonlyArray<ChatMessage>,
  incoming: ReadonlyArray<ChatMessage>,
): ChatMessage[] {
  const byId = new Map<number, ChatMessage>()

  for (const message of current) {
    byId.set(message.id, message)
  }
  for (const message of incoming) {
    byId.set(message.id, message)
  }

  return [...byId.values()].sort((first, second) => {
    const timeDifference = new Date(first.sentAt).getTime() - new Date(second.sentAt).getTime()
    return timeDifference || first.id - second.id
  })
}
