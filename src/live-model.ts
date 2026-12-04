export type ActivitySession = { id: string; resolved_id?: string; preview?: string; last_active?: number; message_count?: number; title?: string }
export type RosterProfile = {
  name: string
  display_name?: string
  model?: string
  provider?: string
  description?: string
  has_avatar?: boolean
  ui_meta?: { 'hermes-bots'?: { color?: string; image?: string | null; imageKind?: string; shape?: string; groups?: string[]; group?: string } }
  canonical_session?: ActivitySession | null
  last_session?: ActivitySession | null
}
export type BotRow = { profile: RosterProfile; session: ActivitySession | null }

/**
 * Client-side display-name overrides keyed by profile id. The default profile is
 * Ferry's chief assistant "Pokedex"; the gateway reports it as "default", so it
 * would otherwise render as "Default". An override wins over any gateway display_name.
 */
const PROFILE_DISPLAY_OVERRIDES: Record<string, string> = { default: 'Pokedex' }

/**
 * The name to show for a profile: the client-side override first, then the
 * gateway's display_name. Returns null when neither is present so a caller can
 * fall back to a session title or a titleized profile id.
 */
export function profileDisplayName(profile: { name: string; display_name?: string | null } | null | undefined): string | null {
  if (!profile) return null
  if (PROFILE_DISPLAY_OVERRIDES[profile.name]) return PROFILE_DISPLAY_OVERRIDES[profile.name]
  return profile.display_name || null
}

export function resolveCanonicalSessionId(session: ActivitySession): string {
  return session.resolved_id || session.id
}

export function buildBotRows(profiles: RosterProfile[]): BotRow[] {
  return profiles
    .map(profile => ({ profile, session: profile.canonical_session || null }))
    .sort((a, b) => (b.session?.last_active || 0) - (a.session?.last_active || 0))
}
