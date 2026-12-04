import { Component, Input, OnInit, ChangeDetectionStrategy } from '@angular/core';
import { StateProgressBarItem, stateProgressBarQuery } from './state-progress-bar';
import { MatTooltip } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [MatTooltip, RouterLink],
  selector: 'score-state-progress-bar',
  styleUrl: './state-progress-bar.component.css',
  templateUrl: './state-progress-bar.component.html'
})
export class StateProgressBarComponent implements OnInit {

  @Input()
  data: StateProgressBarItem[] = [];

  constructor() {
  }

  ngOnInit() {
  }

  getParams(item: StateProgressBarItem): string {
    return stateProgressBarQuery(item);
  }

  getWidth(item: StateProgressBarItem): number {
    if (item.value <= 0.0) {
      return 0.0;
    }
    return (item.value / this.sum) * 100.0;
  }

  get sum(): number {
    if (this.data) {
      return this.data.map(e => e.value).reduce((acc, cur) => acc + cur, 0);
    }
    return 0;
  }

}
