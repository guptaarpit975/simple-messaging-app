export interface User {
  id: number
  username: string
  displayName: string
  createdAt: string
}

export interface AuthResponse {
  token: string
  user: User
}

export interface ChatMessage {
  id: number
  senderUsername: string
  senderDisplayName: string
  recipientUsername: string
  recipientDisplayName: string
  content: string
  sentAt: string
}

export interface ApiError {
  status?: number
  message?: string
}
