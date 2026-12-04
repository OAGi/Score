import { describe, expect, it } from 'vitest';
import { SMTPSettingsInfo } from './application-settings';
import { isTlsProtocolSelected, toggleTlsProtocol, validateSmtpSettings } from './smtp-settings-validation';

function smtp(values: Partial<SMTPSettingsInfo> = {}): SMTPSettingsInfo {
  return {host: 'smtp.example.com', port: 587, auth: true, sslEnable: false, startTlsEnable: true,
    authMethod: 'Password', authUsername: 'u', ...values};
}

describe('validateSmtpSettings', () => {
  it('accepts valid settings, and empty optional ones', () => {
    expect(validateSmtpSettings(smtp())).toEqual({});
    expect(validateSmtpSettings(smtp({ fromAddress: 'noreply@example.com', connectionTimeout: 5, readTimeout: null }))).toEqual({});
  });

  it('needs a port from 1 to 65535 once there is a host', () => {
    for (const port of [0, 70000, -1, 1.5, '', null, 'abc'] as any[]) {
      expect(validateSmtpSettings(smtp({ port })).port, String(port)).toBeTruthy();
    }
    expect(validateSmtpSettings(smtp({ host: '', port: 0 }))).toEqual({});
  });

  it('refuses something that is not an e-mail address', () => {
    for (const fromAddress of ['not an address', 'a@', '@b.com', 'a b@c.com']) {
      expect(validateSmtpSettings(smtp({ fromAddress })).fromAddress, fromAddress).toBeTruthy();
    }
  });

  it('needs an https token URL only for OAuth2', () => {
    expect(validateSmtpSettings(smtp({ oauth2TokenUrl: 'http://x' })).oauth2TokenUrl).toBeUndefined();
    const oauth = { authMethod: 'OAuth2' };
    for (const oauth2TokenUrl of ['', 'http://login.example.com/token', 'login.example.com', 'ftp://x']) {
      expect(validateSmtpSettings(smtp({ ...oauth, oauth2TokenUrl })).oauth2TokenUrl, oauth2TokenUrl).toBeTruthy();
    }
    expect(validateSmtpSettings(smtp({ ...oauth, oauth2TokenUrl: 'https://login.example.com/token' }))).toEqual({});
    expect(validateSmtpSettings(smtp({ ...oauth, auth: false, oauth2TokenUrl: '' }))).toEqual({});
  });

  it('refuses an authorization URL that is not https, and needs none to save', () => {
    const oauth = { authMethod: 'OAuth2', oauth2TokenUrl: 'https://login.example.com/token' };
    expect(validateSmtpSettings(smtp({ ...oauth, oauth2AuthorizationUrl: '' }))).toEqual({});
    expect(validateSmtpSettings(smtp({ ...oauth, oauth2AuthorizationUrl: 'http://x/authorize' })).oauth2AuthorizationUrl).toBeTruthy();
  });

  it('refuses a timeout that is not a whole number of seconds', () => {
    for (const readTimeout of [-1, 1.5, 'abc'] as any[]) {
      expect(validateSmtpSettings(smtp({ readTimeout })).readTimeout, String(readTimeout)).toBeTruthy();
    }
  });
});

describe('TLS protocols', () => {
  it('selects and unselects one, and keeps one the page does not list', () => {
    expect(toggleTlsProtocol('', 'TLSv1.2', true)).toBe('TLSv1.2');
    expect(toggleTlsProtocol('TLSv1.2', 'TLSv1.3', true)).toBe('TLSv1.2 TLSv1.3');
    expect(toggleTlsProtocol('TLSv1.1 TLSv1.2', 'TLSv1.2', false)).toBe('TLSv1.1');
    expect(toggleTlsProtocol(undefined, 'TLSv1.3', false)).toBe('');
    expect(isTlsProtocolSelected('TLSv1.2  TLSv1.3', 'TLSv1.3')).toBe(true);
    expect(isTlsProtocolSelected(undefined, 'TLSv1.3')).toBe(false);
  });
});
