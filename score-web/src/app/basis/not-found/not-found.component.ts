import {Component, ChangeDetectionStrategy} from '@angular/core';
import {AuthShellComponent} from '../auth-shell/auth-shell.component';

@Component({
    selector: 'score-not-found',
    templateUrl: './not-found.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    imports: [AuthShellComponent]
})
export class NotFoundComponent {
}
