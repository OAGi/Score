import { Component, ChangeDetectionStrategy } from '@angular/core';
import { AuthShellComponent } from '../auth-shell/auth-shell.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [AuthShellComponent],
  selector: 'score-not-found',
  templateUrl: './not-found.component.html'
})
export class NotFoundComponent {
}
