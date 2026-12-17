export interface Book {
  id: string
  title: string
  subtitle: string
  dedication: string
  ownerId: string
  status: string
  role?: 'owner' | 'collaborator' | 'storyteller' | 'reader'
  createdAt: string
  updatedAt: string
}

export type MemberRole = 'OWNER' | 'COLLABORATOR' | 'STORYTELLER' | 'READER'

export interface BookMember {
  bookId: string
  userId: string
  email: string | null
  displayName: string | null
  role: MemberRole
  createdAt: string
}

export interface BookInviteCreated {
  token: string
  bookId: string
  role: MemberRole
  expiresAt: string
}

export interface TrashedBook extends Book {
  trashedAt: string
  purgeAt: string
}

export interface Story {
  id: string
  bookId: string
  content: string
  status: string
  wordCount: number
  createdAt: string
}

export interface Asset {
  id: string
  bookId: string
  filename: string
  mime: string
  size: number
  width: number | null
  height: number | null
  url: string
}

export interface Conversation {
  id: string
  bookId: string
  storytellerId: string
  state: string
  lastTurnId: string | null
  summary?: string | null
  createdAt: string
  updatedAt: string
}

export interface Message {
  id: string
  conversationId: string
  turnId: string
  role: 'user' | 'assistant' | 'system'
  content: string
  createdAt: string
}

export interface ConversationTurn {
  conversation: Conversation
  userMessage: Message
  reply: Message
}

export interface ConversationDetail {
  conversation: Conversation
  messages: Message[]
}

export interface Memory {
  id: string
  bookId: string
  storyId: string
  type: string
  value: string
  quote: string
  status: string
  createdAt: string
  updatedAt: string
}

export type FactType = 'NUMBER' | 'DATE' | 'NAME' | 'PLACE' | 'RELATION' | 'ORG' | 'EVENT' | 'OTHER'
export type FactStatus = 'SUPPORTED' | 'UNVERIFIED' | 'CONTRADICTED' | 'UNKNOWN'
export type FactResolution = 'PENDING' | 'CONFIRMED' | 'CORRECTED' | 'REMOVED'
export type VerificationStatus = 'VERIFIED' | 'NEEDS_CONFIRMATION' | 'UNVERIFIED'

export interface DraftFact {
  id: string
  paragraphId: string
  orderNo: number
  type: FactType
  value: string
  status: FactStatus
  evidence: string | null
  resolution: FactResolution
  resolvedBy: string | null
  resolvedAt: string | null
}

export interface DraftParagraph {
  orderNo: number
  text: string
  sourceQuote: string
  needsConfirmation: boolean
  verificationStatus?: VerificationStatus
  facts?: DraftFact[]
}

export interface Draft {
  id: string
  storyId: string
  version: number
  title: string
  status: string
  generatedBy: string
  createdAt: string
  paragraphs: DraftParagraph[]
  pendingFacts?: number
  checkedFacts?: number
}

export interface DraftVersion {
  id: string
  version: number
  title: string
  createdAt: string
}

export type FinalSource = 'ORIGINAL' | 'DRAFT'

export interface ShareLink {
  id: string
  url: string
  expiresAt: string
}

export interface ShareLinkSummary {
  id: string
  draftId: string
  draftTitle: string
  createdAt: string
  expiresAt: string
  revokedAt: string | null
}

export interface FinalStatus {
  storyId: string
  confirmed: boolean
  source: FinalSource | null
  draftId: string | null
  draftVersion: number | null
  revision: number
  confirmedBy: string | null
  confirmedAt: string | null
}

export interface ParagraphRevision {
  text: string
  sourceQuote: string
}

export interface ReviseDraftPayload {
  baseVersion: number
  title: string
  paragraphs: ParagraphRevision[]
}

export interface DraftFacts {
  draftId: string
  version: number
  pendingFacts: number
  checkedFacts: number
  facts: DraftFact[]
}

export interface OutlineChapter {
  theme: string
  title: string
  count: number
  stories: { id: string }[]
}

export interface Outline {
  bookId: string
  version: number
  createdAt: string
  totalStories: number
  chapters: OutlineChapter[]
  gaps: string[]
}

export interface MemoryConflictGroup {
  type: string
  normalizedValue: string
  memories: Memory[]
}

export interface PreviewResult {
  blob: Blob
  pages: number
  unoutlinedStories: number
}

export interface AuthUser {
  id: string
  email: string
  displayName: string
}

export interface AuthSession {
  token: string
  expiresAt: string
  user: AuthUser
}

export interface AccountDeletion {
  status: 'PENDING_DELETION'
  deletionRequestedAt: string
  deletionDueAt: string
}

export interface AuditLogEntry {
  id: number
  action: string
  target: string
  detail: Record<string, string>
  createdAt: string
}

export interface MetaInfo {
  app: string
  version: string
  ai?: { mode: 'llm' | 'stub'; model: string }
}

export interface CreatedCaptureInvite {
  id: string
  token: string
  bookId: string
  expiresAt: string
}

export interface ActiveCaptureInvite {
  id: string
  createdAt: string
  expiresAt: string
}

export interface ActiveCaptureInviteList {
  items: ActiveCaptureInvite[]
}

export interface PublicCaptureInvite {
  bookTitle: string
  expiresAt: string
}

export interface GuestStoryReceipt {
  id: string
  wordCount: number
  createdAt: string
}
