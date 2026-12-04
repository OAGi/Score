import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router, convertToParamMap } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { GithubCallbackComponent, resolveSafeReturnUrl } from './github-callback.component';
import { GithubIntegrationService } from '../../cc-management/domain/github-integration.service';

describe('resolveSafeReturnUrl', () => {
  const origin = 'https://score.example.org';

  it('accepts root-relative paths', () => {
    expect(resolveSafeReturnUrl('/core_component/acc/42?tab=issues#top', origin))
      .toBe('/core_component/acc/42?tab=issues#top');
    expect(resolveSafeReturnUrl('/', origin)).toBe('/');
  });

  it('converts same-origin absolute URLs to relative paths', () => {
    expect(resolveSafeReturnUrl('https://score.example.org/bie/express?id=7#s', origin))
      .toBe('/bie/express?id=7#s');
    expect(resolveSafeReturnUrl('https://score.example.org', origin)).toBe('/');
  });

  it('rejects empty, cross-origin, protocol-relative, backslash, control-char, and non-http URLs', () => {
    for (const unsafe of [
      null,
      undefined,
      '',
      '   ',
      '//evil.example/login',
      '/\\evil.example',
      '/\t/evil.example',
      'https://evil.example/login',
      'http://score.example.org/bie',
      'https://score.example.org:8443/bie',
      'javascript:alert(1)',
      'bie/express',
    ]) {
      expect(resolveSafeReturnUrl(unsafe, origin)).toBe('/');
    }
  });
});

describe('GithubCallbackComponent', () => {
  function setup(handoff: string | null, completeResult: ReturnType<GithubIntegrationService['completeConnect']>) {
    const navigateByUrl = vi.fn().mockResolvedValue(true);
    const open = vi.fn();
    const completeConnect = vi.fn().mockReturnValue(completeResult);

    TestBed.configureTestingModule({
      imports: [GithubCallbackComponent],
      providers: [
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: convertToParamMap(handoff === null ? {} : { handoff }) } }
        },
        { provide: Router, useValue: { navigateByUrl } },
        { provide: MatSnackBar, useValue: { open } },
        { provide: GithubIntegrationService, useValue: { completeConnect } },
      ]
    });

    const fixture = TestBed.createComponent(GithubCallbackComponent);
    fixture.detectChanges();
    return { navigateByUrl, open, completeConnect };
  }

  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('completes the handoff and navigates to the returned safe path', () => {
    const { completeConnect, navigateByUrl, open } = setup('handoff-abc', of({ returnUrl: '/core_component/acc/9' }));

    expect(completeConnect).toHaveBeenCalledWith('handoff-abc');
    expect(navigateByUrl).toHaveBeenCalledWith('/core_component/acc/9', { replaceUrl: true });
    expect(open).not.toHaveBeenCalled();
  });

  it('falls back to root when returnUrl is blank or off-site', () => {
    const { navigateByUrl } = setup('handoff-abc', of({ returnUrl: 'https://evil.example/phish' }));
    expect(navigateByUrl).toHaveBeenCalledWith('/', { replaceUrl: true });
  });

  it('shows a snackbar and navigates to root when handoff query param is missing', () => {
    const { completeConnect, navigateByUrl, open } = setup(null, of({}));

    expect(completeConnect).not.toHaveBeenCalled();
    expect(open).toHaveBeenCalled();
    expect(navigateByUrl).toHaveBeenCalledWith('/', { replaceUrl: true });
  });

  it('shows an error snackbar and navigates to root on 403 user mismatch', () => {
    const { navigateByUrl, open } = setup(
      'handoff-mismatch',
      throwError(() => new HttpErrorResponse({ status: 403 }))
    );

    expect(open).toHaveBeenCalledWith(
      'GitHub connection could not be completed for this account.',
      '',
      { duration: 5000 }
    );
    expect(navigateByUrl).toHaveBeenCalledWith('/', { replaceUrl: true });
  });

  it('shows an error snackbar and navigates to root on 400 expired handoff', () => {
    const { navigateByUrl, open } = setup(
      'handoff-expired',
      throwError(() => new HttpErrorResponse({ status: 400 }))
    );

    expect(open).toHaveBeenCalledWith(
      'GitHub connection failed or expired. Please try again.',
      '',
      { duration: 5000 }
    );
    expect(navigateByUrl).toHaveBeenCalledWith('/', { replaceUrl: true });
  });
});

describe('GithubIntegrationService.completeConnect', () => {
  afterEach(() => {
    TestBed.resetTestingModule();
  });

  it('POSTs to /api/integration/github/complete and clears cached status', () => {
    const get = vi.fn().mockReturnValue(of({ enabled: true, connected: false }));
    const post = vi.fn().mockReturnValue(of({ returnUrl: '/core_component/acc/1' }));

    TestBed.configureTestingModule({
      providers: [
        GithubIntegrationService,
        { provide: HttpClient, useValue: { get, post } },
      ]
    });

    const service = TestBed.inject(GithubIntegrationService);
    service.getStatus().subscribe();
    service.getStatus().subscribe();
    expect(get).toHaveBeenCalledTimes(1);

    let response: { returnUrl?: string } | undefined;
    service.completeConnect('tok-1').subscribe(r => response = r);
    expect(post).toHaveBeenCalledWith(
      '/api/integration/github/complete',
      { handoff: 'tok-1' },
      expect.objectContaining({ context: expect.anything() })
    );
    expect(response).toEqual({ returnUrl: '/core_component/acc/1' });

    // Status cache was invalidated, so the next getStatus() hits the backend again.
    service.getStatus().subscribe();
    expect(get).toHaveBeenCalledTimes(2);
  });
});
