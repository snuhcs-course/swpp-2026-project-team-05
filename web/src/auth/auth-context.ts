import { createContext } from 'react'
import type { Session } from '../lib/types'
import type { EmailProof } from '../lib/api'

export interface AuthValue {
  session: Session | null
  loading: boolean
  login: (identifier: string, password: string) => Promise<void>
  register: (email: string, username: string, password: string, proof: EmailProof) => Promise<void>
  /** Exchange a provider ID token (issued for the challenge's nonce) for a FrameLESS session. */
  socialLogin: (challengeId: string, idToken: string) => Promise<void>
  logout: () => Promise<void>
}

export const AuthContext = createContext<AuthValue | null>(null)
