import { Component, OnInit, ChangeDetectionStrategy } from '@angular/core';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'score-join',
  styleUrl: './join.component.css',
  templateUrl: './join.component.html'
})
export class JoinComponent implements OnInit {

  constructor() {
  }

  ngOnInit() {
  }

}
