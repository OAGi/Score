import { Component, OnInit, ChangeDetectionStrategy } from '@angular/core';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'score-footer',
  styleUrl: './footer.component.css',
  templateUrl: './footer.component.html'
})
export class FooterComponent implements OnInit {

  constructor() {
  }

  ngOnInit() {
  }

  currentYear() {
    return new Date().getFullYear().toString(10).substring(2);
  }
}
