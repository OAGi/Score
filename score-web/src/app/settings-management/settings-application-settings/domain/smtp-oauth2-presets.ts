export type SmtpOAuth2PresetId = 'google' | 'microsoft-app' | 'microsoft-user' | 'custom';

export interface SmtpOAuth2Preset {
  id: SmtpOAuth2PresetId;
  label: string;
  scope: string;
  /** What the administrator has to do at the provider, which the page cannot do for them. */
  hint: string;
}

const GOOGLE_TOKEN_URL = 'https://oauth2.googleapis.com/token';
const GOOGLE_AUTHORIZATION_URL = 'https://accounts.google.com/o/oauth2/v2/auth';
const MICROSOFT_TOKEN_URL = /^https:\/\/login\.microsoftonline\.com\/([^/]+)\/oauth2\/v2\.0\/token$/;

export const SMTP_OAUTH2_PRESETS: SmtpOAuth2Preset[] = [
  {
    id: 'google',
    label: 'Google (Gmail, Google Workspace)',
    scope: 'https://mail.google.com/',
    hint: 'Create an OAuth client of the type "Web application" in the Google Cloud Console and register the redirect URI shown below. Gmail needs a refresh token: sign in once with the "Authorize" button.'
  },
  {
    id: 'microsoft-app',
    label: 'Microsoft 365: the application itself (no refresh token)',
    scope: 'https://outlook.office365.com/.default',
    hint: 'In Microsoft Entra, add the SMTP.SendAsApp permission to the app and grant admin consent. Then register the app\'s service principal in Exchange (New-ServicePrincipal) and give it access to the mailbox.'
  },
  {
    id: 'microsoft-user',
    label: 'Microsoft 365: a user (refresh token)',
    scope: 'https://outlook.office.com/SMTP.Send offline_access',
    hint: 'In Microsoft Entra, register the app with a "Web" redirect URI (shown below) and add the delegated SMTP.Send permission. The refresh token comes from signing in once with the "Authorize" button.'
  },
  {
    id: 'custom',
    label: 'Other',
    scope: '',
    hint: 'Enter the token URL and the scope that the mail provider documents for SMTP.'
  }
];

export function oauth2Preset(id: SmtpOAuth2PresetId): SmtpOAuth2Preset {
  return SMTP_OAUTH2_PRESETS.find(p => p.id === id)!;
}

export function isMicrosoftPreset(id: SmtpOAuth2PresetId): boolean {
  return id === 'microsoft-app' || id === 'microsoft-user';
}

/** The tenant (a tenant ID or a domain) in the token URL of Microsoft, or empty when it is not that URL. */
export function microsoftTenant(tokenUrl: string | undefined): string {
  return MICROSOFT_TOKEN_URL.exec((tokenUrl ?? '').trim())?.[1] ?? '';
}

export function microsoftTokenUrl(tenant: string): string {
  const trimmed = tenant.trim();
  return trimmed ? `https://login.microsoftonline.com/${trimmed}/oauth2/v2.0/token` : '';
}

export function microsoftAuthorizationUrl(tenant: string): string {
  const trimmed = tenant.trim();
  return trimmed ? `https://login.microsoftonline.com/${trimmed}/oauth2/v2.0/authorize` : '';
}

/** Which preset the token URL and the scope in the settings are, so that a saved setting shows as the preset it was. */
export function detectOAuth2Preset(tokenUrl: string | undefined, scope: string | undefined): SmtpOAuth2PresetId {
  const url = (tokenUrl ?? '').trim();
  const normalizedScope = (scope ?? '').trim().split(/\s+/).join(' ');
  if (url === GOOGLE_TOKEN_URL && normalizedScope === oauth2Preset('google').scope) {
    return 'google';
  }
  if (microsoftTenant(url)) {
    for (const id of ['microsoft-app', 'microsoft-user'] as const) {
      if (normalizedScope === oauth2Preset(id).scope) {
        return id;
      }
    }
  }
  return 'custom';
}

/** The addresses and the scope a preset sets; "Other" leaves what is typed alone. */
export function presetValues(id: SmtpOAuth2PresetId, tenant: string):
  { authorizationUrl?: string; tokenUrl?: string; scope?: string } {
  if (id === 'custom') {
    return {};
  }
  return id === 'google'
    ? { authorizationUrl: GOOGLE_AUTHORIZATION_URL, tokenUrl: GOOGLE_TOKEN_URL, scope: oauth2Preset(id).scope }
    : {
      authorizationUrl: microsoftAuthorizationUrl(tenant),
      tokenUrl: microsoftTokenUrl(tenant),
      scope: oauth2Preset(id).scope
    };
}
