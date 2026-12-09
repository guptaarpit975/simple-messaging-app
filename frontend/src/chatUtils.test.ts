import { describe, expect, it } from 'vitest'
import {
  avatarText,
  formatTime,
  getOtherParticipantUsername,
  incrementUnread,
  mergeMessages,
  messageBelongsToConversation,
} from './chatUtils'
import type { ChatMessage } from './types'

function message(overrides: Partial<ChatMessage> = {}): ChatMessage {
  return {
    id: 1,
    senderUsername: 'alice',
    senderDisplayName: 'Alice',
    recipientUsername: 'bob',
    recipientDisplayName: 'Bob',
    content: 'Hello',
    sentAt: '2026-01-10T12:30:00.000Z',
    ...overrides,
  }
}

describe('avatarText', () => {
  it('uses the first letter of a single-word name', () => {
    expect(avatarText('Alice')).toBe('A')
  })

  it('uses the first letters of the first two words', () => {
    expect(avatarText('Alice Smith')).toBe('AS')
  })

  it('ignores extra whitespace and words after the second', () => {
    expect(avatarText('  Alice   Beth  Cooper  ')).toBe('AB')
  })

  it('returns a visible fallback for a blank name', () => {
    expect(avatarText('   ')).toBe('?')
  })
})

describe('formatTime', () => {
  it('formats an ISO timestamp with a deterministic locale and time zone', () => {
    expect(formatTime('2026-01-10T12:34:00.000Z', 'en-US', 'UTC')).toBe('12:34 PM')
  })
})

describe('conversation helpers', () => {
  it('returns the recipient when the current user sent the message', () => {
    expect(getOtherParticipantUsername(message(), 'alice')).toBe('bob')
  })

  it('returns the sender when the current user received the message', () => {
    expect(getOtherParticipantUsername(message(), 'bob')).toBe('alice')
  })

  it('matches messages sent in either direction', () => {
    const sent = message()
    const received = message({ senderUsername: 'bob', recipientUsername: 'alice' })

    expect(messageBelongsToConversation(sent, 'alice', 'bob')).toBe(true)
    expect(messageBelongsToConversation(received, 'alice', 'bob')).toBe(true)
  })

  it('rejects a message involving another conversation', () => {
    const fromCarol = message({ senderUsername: 'carol', recipientUsername: 'alice' })

    expect(messageBelongsToConversation(fromCarol, 'alice', 'bob')).toBe(false)
  })
})

describe('incrementUnread', () => {
  it('starts a missing unread counter at one without mutating input', () => {
    const current = { alice: 2 }

    const result = incrementUnread(current, 'bob')

    expect(result).toEqual({ alice: 2, bob: 1 })
    expect(current).toEqual({ alice: 2 })
  })

  it('increments an existing unread counter', () => {
    expect(incrementUnread({ bob: 4 }, 'bob')).toEqual({ bob: 5 })
  })
})

describe('mergeMessages', () => {
  it('sorts messages chronologically', () => {
    const later = message({ id: 2, sentAt: '2026-01-10T12:31:00.000Z' })
    const earlier = message({ id: 1, sentAt: '2026-01-10T12:30:00.000Z' })

    expect(mergeMessages([later], [earlier]).map((item) => item.id)).toEqual([1, 2])
  })

  it('uses the ID to order timestamps that are identical', () => {
    const second = message({ id: 8 })
    const first = message({ id: 7 })

    expect(mergeMessages([second], [first]).map((item) => item.id)).toEqual([7, 8])
  })

  it('deduplicates messages by database ID', () => {
    const sameMessage = message({ id: 11 })

    expect(mergeMessages([sameMessage], [sameMessage])).toHaveLength(1)
  })

  it('keeps the incoming copy when an ID is duplicated', () => {
    const oldCopy = message({ id: 11, content: 'Old value' })
    const updatedCopy = message({ id: 11, content: 'Updated value' })

    expect(mergeMessages([oldCopy], [updatedCopy])[0].content).toBe('Updated value')
  })

  it('does not mutate either source array', () => {
    const current = [message({ id: 2 })]
    const incoming = [message({ id: 1 })]

    mergeMessages(current, incoming)

    expect(current.map((item) => item.id)).toEqual([2])
    expect(incoming.map((item) => item.id)).toEqual([1])
  })
})
