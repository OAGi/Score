import { SMTPSettingsInfo } from './application-settings';

export type SmtpField = 'port' | 'fromAddress' | 'oauth2AuthorizationUrl' | 'oauth2TokenUrl' | 'connectionTimeout' | 'readTimeout' | 'writeTimeout';

export type SmtpErrors = Partial<Record<SmtpField, string>>;

/** The protocols the JVM offers by default; an older one is disabled by the JDK's security settings. */
export const TLS_PROTOCOLS = ['TLSv1.2', 'TLSv1.3'];

const TIMEOUT_MESSAGE = 'Enter a whole number of seconds, or leave it empty to use the default.';

function isEmpty(value: unknown): boolean {
  return value === null || value === undefined || String(value).trim() === '';
}

function isWholeNumber(value: unknown, min: number, max = Number.MAX_SAFE_INTEGER): boolean {
  const text = String(value).trim();
  if (!/^\d+$/.test(text)) {
    return false;
  }
  const n = Number(text);
  return n >= min && n <= max;
}

function isHttpsUrl(value: string): boolean {
  try {
    const url = new URL(value.trim());
    return url.protocol === 'https:' && !!url.hostname;
  } catch {
    return false;
  }
}

/** What is wrong with the SMTP settings, by field; the server checks the same, so that nothing wrong is stored. */
export function validateSmtpSettings(smtp: SMTPSettingsInfo | undefined): SmtpErrors {
  const errors: SmtpErrors = {};
  if (!smtp) {
    return errors;
  }
  if (!isEmpty(smtp.host) && !isWholeNumber(smtp.port, 1, 65535)) {
    errors.port = 'Enter a port from 1 to 65535.';
  }
  if (!isEmpty(smtp.fromAddress) && !/^[^\s@<>,;]+@[^\s@<>,;]+$/.test(String(smtp.fromAddress).trim())) {
    errors.fromAddress = 'Enter an e-mail address, such as noreply@example.com.';
  }
  if (smtp.auth && smtp.authMethod === 'OAuth2' && (isEmpty(smtp.oauth2TokenUrl) || !isHttpsUrl(String(smtp.oauth2TokenUrl)))) {
    errors.oauth2TokenUrl = 'Enter an https URL, such as https://login.example.com/oauth2/token.';
  }
  if (smtp.auth && smtp.authMethod === 'OAuth2' && !isEmpty(smtp.oauth2AuthorizationUrl) && !isHttpsUrl(String(smtp.oauth2AuthorizationUrl))) {
    errors.oauth2AuthorizationUrl = 'Enter an https URL, such as https://login.example.com/oauth2/authorize.';
  }
  for (const field of ['connectionTimeout', 'readTimeout', 'writeTimeout'] as const) {
    if (!isEmpty(smtp[field]) && !isWholeNumber(smtp[field], 0)) {
      errors[field] = TIMEOUT_MESSAGE;
    }
  }
  return errors;
}

export function isTlsProtocolSelected(sslProtocols: string | undefined, protocol: string): boolean {
  return (sslProtocols ?? '').split(/\s+/).includes(protocol);
}

/** Selects or unselects one protocol in the space-separated value; a protocol the page does not list is kept. */
export function toggleTlsProtocol(sslProtocols: string | undefined, protocol: string, selected: boolean): string {
  const others = (sslProtocols ?? '').split(/\s+/).filter(p => p && p !== protocol);
  return (selected ? [...others, protocol] : others).join(' ');
}
