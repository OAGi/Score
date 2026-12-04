import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { AuthShellComponent } from '../auth-shell/auth-shell.component';

export type UnavailableReason = 'denied' | 'answered' | 'changed' | 'invalid';

function toReason(value: string | null): UnavailableReason {
  return value === 'denied' || value === 'answered' || value === 'changed' ? value : 'invalid';
}

/**
 * The screen of a link of an ownership transfer request that cannot be used. The {@code reason} of the address says why, and only the
 * texts of the four reasons here are ever shown, whatever the address says:
 * <ul>
 *   <li>{@code denied}: the server refuses the signed-in user (403);</li>
 *   <li>{@code answered} and {@code changed}: the request was accepted, or its subject has another owner now. The server tells only the
 *   owner it was sent to (and an administrator), so nobody else learns that a token was ever valid;</li>
 *   <li>anything else is {@code invalid}: the link was written or changed, or it has expired. The server cannot tell these apart.</li>
 * </ul>
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [AuthShellComponent],
  selector: 'score-request-unavailable',
  templateUrl: './request-unavailable.component.html'
})
export class RequestUnavailableComponent {
  private route = inject(ActivatedRoute);

  readonly reason: UnavailableReason = toReason(this.route.snapshot.queryParamMap.get('reason'));
}
