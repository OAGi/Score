import {TestBed} from '@angular/core/testing';
import {provideHttpClient} from '@angular/common/http';
import {provideHttpClientTesting} from '@angular/common/http/testing';
import {Router} from '@angular/router';
import {AuthService} from './auth.service';

describe('AuthService.canUsePasskeys', () => {
  let service: AuthService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [AuthService, provideHttpClient(), provideHttpClientTesting(), {provide: Router, useValue: {}}]
    });
    service = TestBed.inject(AuthService);
  });

  function signedIn(authentication: string, passkeyEnabled: boolean | undefined) {
    service.storeUserInfo({
      username: 'alice', roles: ['end-user'], authentication, enabled: true,
      ...(passkeyEnabled === undefined ? {} : {passkey: {enabled: passkeyEnabled}})
    } as any);
  }

  it('is true for a password or passkey account when passkey sign-in is on', () => {
    signedIn('basic', true);
    expect(service.canUsePasskeys()).toBe(true);
    signedIn('passkey', true);
    expect(service.canUsePasskeys()).toBe(true);
  });

  it('is false when passkey sign-in is off', () => {
    signedIn('basic', false);
    expect(service.canUsePasskeys()).toBe(false);
  });

  it('is false for a single sign-on account, which uses its provider\'s passkeys', () => {
    signedIn('oauth2', true);
    expect(service.canUsePasskeys()).toBe(false);
  });

  it('is false for an older stored session that predates the setting', () => {
    signedIn('basic', undefined);
    expect(service.canUsePasskeys()).toBe(false);
  });

  it('is false when nobody is signed in', () => {
    expect(service.canUsePasskeys()).toBe(false);
  });
});

describe('AuthService user token storage', () => {
  let service: AuthService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [AuthService, provideHttpClient(), provideHttpClientTesting(), {provide: Router, useValue: {}}]
    });
    service = TestBed.inject(AuthService);
  });

  it('stores and reads back a token whose username has a non-Latin-1 character', () => {
    service.storeUserInfo({username: '홍길동', roles: ['end-user'], authentication: 'basic', enabled: true} as any);
    expect(service.getUserToken().username).toBe('홍길동');
  });

  it('still reads a token stored earlier with plain btoa', () => {
    localStorage.setItem(service.USER_INFO_KEY,
      btoa(JSON.stringify({username: 'alice', roles: ['end-user'], authentication: 'basic', enabled: true})));
    expect(service.getUserToken().username).toBe('alice');
  });
});

describe('AuthService.nextParam', () => {
  let service: AuthService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [AuthService, provideHttpClient(), provideHttpClientTesting(), {provide: Router, useValue: {}}]
    });
    service = TestBed.inject(AuthService);
  });

  it('keeps a query string, even one that contains a restricted word by chance', () => {
    const url = '/settings/email_validation?q=abclogin%2Bpending%3D';
    expect(service.nextParam(url)).toBe(url);
  });

  it('still drops a restricted page', () => {
    expect(service.nextParam('/login?next=%2Frelease')).toBeUndefined();
    expect(service.nextParam('/pending')).toBeUndefined();
  });
});
