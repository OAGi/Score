import {ChangeDetectionStrategy, Component, EventEmitter, Input, Output} from '@angular/core';
import {MatButton} from '@angular/material/button';
import {MatIcon} from '@angular/material/icon';
import {MatProgressSpinner} from '@angular/material/progress-spinner';
import {WorkItemCard, WorkItemCardComponent} from '../state-dashboard/work-item-card.component';

/** Why the signed-in user cannot accept, shown under the item. `id` is the data-id of the message. */
export interface RequestWarning {
  id: string;
  text: string;
}

/**
 * The page that the link of an ownership transfer request opens, for a BIE, a BIE Package and a core component. It is drawn like
 * the home page: a card with a header, the hand-over from the current owner to the new owner, the item as the card that the home page
 * shows for it, and the actions at the foot. The page that holds it finds the request and decides what the user can do; this only
 * shows it.
 */
@Component({
  selector: 'score-ownership-transfer-request',
  standalone: true,
  imports: [MatButton, MatIcon, MatProgressSpinner, WorkItemCardComponent],
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './ownership-transfer-request.component.html',
  styleUrl: './ownership-transfer-request.component.css'
})
export class OwnershipTransferRequestComponent {
  @Input() loading = false;
  /** Why the request cannot be shown, or undefined. */
  @Input() problem: string | undefined;
  /** The label of the button that leaves a page that has a problem, e.g. 'Back to BIE list'. */
  @Input() backLabel = 'Back';
  /** What is asked for, in a sentence: 'BIE', 'BIE Package', 'core component'. */
  @Input() subject = '';
  /** The item, as the card of the home page shows it; the item is drawn once there is one. */
  @Input() item: WorkItemCard | undefined;
  /** The login ID of the user who asks for the item: the new owner. */
  @Input() requester = '';
  /** The login ID of the current owner. */
  @Input() owner: string | undefined;
  @Input() warnings: RequestWarning[] = [];
  @Input() canAccept = false;
  /** Whether the transfer is being made. */
  @Input() busy = false;

  @Output() accept = new EventEmitter<void>();
  @Output() cancel = new EventEmitter<void>();

  /** The first letter of a login ID, for the round mark of the user. */
  initial(loginId: string | undefined): string {
    return (loginId ?? '?').trim().charAt(0).toUpperCase() || '?';
  }
}
