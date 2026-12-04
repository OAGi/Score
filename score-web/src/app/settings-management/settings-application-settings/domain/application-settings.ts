export class ApplicationSettingsInfo {
  smtpSettingsInfo: SMTPSettingsInfo;
  bieSchemaFilenameExpression: string;
  biePackageSchemaFilenameExpression: string;
  bieSchemaFilenameDuplicateHandlerExpression: string;
  biePackageSchemaFilenameDuplicateHandlerExpression: string;
}

export class SMTPSettingsInfo {
  host: string;
  port: number;
  auth: boolean;
  sslEnable: boolean;
  startTlsEnable: boolean;
  authMethod: string;
  authUsername: string;
  /** Sent only to change the password: omitted keeps it, an empty string clears it. Never returned. */
  authPassword?: string;
  /** Returned only: whether a password is stored. */
  authPasswordSet?: boolean;
  /** Blank: the address of the user who sends the mail, who then gets the replies. */
  fromAddress?: string;
  /** Seconds; 0 or blank uses the default (10, 30, 30). */
  connectionTimeout?: number | null;
  readTimeout?: number | null;
  writeTimeout?: number | null;
  /** Space-separated, e.g. "TLSv1.2 TLSv1.3". */
  sslProtocols?: string;
  /** Space-separated hosts to trust without a certificate check, or "*". */
  sslTrust?: string;
  checkServerIdentity?: boolean;
  /** The sign-in page of the provider, which the Authorize button sends the administrator to. */
  oauth2AuthorizationUrl?: string;
  oauth2TokenUrl?: string;
  oauth2ClientId?: string;
  oauth2Scope?: string;
  /** Like authPassword: sent only to change it, never returned. */
  oauth2ClientSecret?: string;
  oauth2ClientSecretSet?: boolean;
  oauth2RefreshToken?: string;
  oauth2RefreshTokenSet?: boolean;
}

/** The SMTP settings that are never sent to the browser; each one has a "...Set" flag that tells it is stored. */
export type SmtpSecret = 'authPassword' | 'oauth2ClientSecret' | 'oauth2RefreshToken';
export const SMTP_SECRETS: SmtpSecret[] = ['authPassword', 'oauth2ClientSecret', 'oauth2RefreshToken'];
