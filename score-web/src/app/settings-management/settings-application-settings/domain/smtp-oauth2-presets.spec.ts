import { describe, expect, it } from 'vitest';
import {
  detectOAuth2Preset,
  microsoftTenant,
  microsoftTokenUrl,
  oauth2Preset,
  presetValues
} from './smtp-oauth2-presets';

const MS_URL = 'https://login.microsoftonline.com/contoso.onmicrosoft.com/oauth2/v2.0/token';

describe('SMTP OAuth2 presets', () => {
  it('Google sets the addresses and the scope', () => {
    expect(presetValues('google', '')).toEqual({
      authorizationUrl: 'https://accounts.google.com/o/oauth2/v2/auth',
      tokenUrl: 'https://oauth2.googleapis.com/token',
      scope: 'https://mail.google.com/'
    });
  });

  it('Microsoft builds the token URL from the tenant, and has none until there is one', () => {
    expect(presetValues('microsoft-app', ' contoso.onmicrosoft.com ')).toEqual({
      authorizationUrl: 'https://login.microsoftonline.com/contoso.onmicrosoft.com/oauth2/v2.0/authorize',
      tokenUrl: MS_URL,
      scope: 'https://outlook.office365.com/.default'
    });
    expect(presetValues('microsoft-user', '').tokenUrl).toBe('');
    expect(presetValues('microsoft-user', '').authorizationUrl).toBe('');
    expect(presetValues('microsoft-user', 'x').scope).toBe('https://outlook.office.com/SMTP.Send offline_access');
  });

  it('"Other" leaves what is typed alone', () => {
    expect(presetValues('custom', 'x')).toEqual({});
  });

  it('a saved setting shows as the preset it was, and as "Other" once it differs', () => {
    expect(detectOAuth2Preset('https://oauth2.googleapis.com/token', ' https://mail.google.com/ ')).toBe('google');
    expect(detectOAuth2Preset(MS_URL, 'https://outlook.office365.com/.default')).toBe('microsoft-app');
    expect(detectOAuth2Preset(MS_URL, 'https://outlook.office.com/SMTP.Send  offline_access')).toBe('microsoft-user');
    expect(detectOAuth2Preset(MS_URL, 'something else')).toBe('custom');
    expect(detectOAuth2Preset('https://oauth2.googleapis.com/token', '')).toBe('custom');
    expect(detectOAuth2Preset(undefined, undefined)).toBe('custom');
  });

  it('reads the tenant back from the token URL', () => {
    expect(microsoftTenant(MS_URL)).toBe('contoso.onmicrosoft.com');
    expect(microsoftTenant('https://example.com/token')).toBe('');
    expect(microsoftTokenUrl('  ')).toBe('');
  });

  it('every preset says what to do at the provider', () => {
    for (const id of ['google', 'microsoft-app', 'microsoft-user', 'custom'] as const) {
      expect(oauth2Preset(id).hint.length).toBeGreaterThan(10);
    }
  });
});
