import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { AuthService } from '../../authentication/auth.service';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  selector: 'score-logout',
  standalone: false,
  styleUrl: './logout.component.css',
  templateUrl: './logout.component.html'
})
export class LogoutComponent implements OnInit {
  auth = inject(AuthService);


  ngOnInit(): void {
    this.auth.logout();
  }
}
