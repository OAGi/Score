import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { faChartColumn, faTable } from '@fortawesome/free-solid-svg-icons';
import { MatTooltipModule } from '@angular/material/tooltip';

export type UsersView = 'chart' | 'table';

/** Switches a panel between its chart and its table. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [MatButtonToggleModule, FaIconComponent, MatTooltipModule],
  selector: 'score-view-toggle',
  styleUrl: './view-toggle.component.css',
  templateUrl: './view-toggle.component.html'
})
export class ViewToggleComponent {
  readonly chartIcon = faChartColumn;
  readonly tableIcon = faTable;

  @Input() value: UsersView = 'chart';
  @Output() valueChange = new EventEmitter<UsersView>();
}
