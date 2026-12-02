import {ChangeDetectionStrategy, Component, OnInit, inject} from '@angular/core';
import {ActivatedRoute, Router} from '@angular/router';
import {MatSnackBar} from '@angular/material/snack-bar';
import {GithubIntegrationService} from '../../cc-management/domain/github-integration.service';

/**
 * Resolves a backend-returned {@code returnUrl} to a safe same-origin Angular Router URL.
 * Accepts root-relative paths (rejecting protocol-relative, backslash, and control/whitespace forms)
 * or absolute URLs matching {@code currentOrigin}; anything else falls back to {@code '/'}.
 */
export function resolveSafeReturnUrl(
  returnUrl?: string | null,
  currentOrigin: string = typeof window !== 'undefined' ? window.location.origin : ''
): string {
  if (!returnUrl || /[\s\u0000-\u001f\u007f]/.test(returnUrl)) {
    return '/';
  }
  if (returnUrl.startsWith('/')) {
    if (returnUrl.startsWith('//') || returnUrl.includes('\\')) {
      return '/';
    }
    return returnUrl;
  }
  if (!currentOrigin) {
    return '/';
  }
  try {
    const parsed = new URL(returnUrl);
    if (parsed.origin === currentOrigin) {
      return (parsed.pathname || '/') + parsed.search + parsed.hash;
    }
  } catch {
    // Malformed URL — fall back safely.
  }
  return '/';
}

/**
 * Authenticated SPA callback route ({@code /integration/github/callback}) for the two-step GitHub
 * OAuth handoff. Reads the short-lived {@code handoff} query parameter, completes the
 * connection via {@code POST /api/integration/github/complete}, and navigates to the validated
 * {@code returnUrl}.
 */
@Component({
  standalone: true,
  selector: 'score-github-callback',
  template: '<div class="p-4 text-muted">Completing GitHub connection…</div>',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GithubCallbackComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private githubService = inject(GithubIntegrationService);

  ngOnInit(): void {
    const handoff = this.route.snapshot.queryParamMap.get('handoff')?.trim();
    if (!handoff) {
      this.snackBar.open('GitHub connection failed. Please try again.', '', {duration: 5000});
      this.router.navigateByUrl('/', {replaceUrl: true});
      return;
    }

    this.githubService.completeConnect(handoff).subscribe({
      next: (res) => {
        const target = resolveSafeReturnUrl(res?.returnUrl);
        this.router.navigateByUrl(target, {replaceUrl: true});
      },
      error: (err) => {
        const message = err?.status === 403
          ? 'GitHub connection could not be completed for this account.'
          : 'GitHub connection failed or expired. Please try again.';
        this.snackBar.open(message, '', {duration: 5000});
        this.router.navigateByUrl('/', {replaceUrl: true});
      }
    });
  }
}
