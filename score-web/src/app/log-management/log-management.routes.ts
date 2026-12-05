import { Routes } from '@angular/router';
import { AuthService } from '../authentication/auth.service';

import { LogListComponent } from './log-list/log-list.component';

export const LOG_MANAGEMENT_ROUTES: Routes = [
  {
    path: 'log',
    children: [
      {
        path: 'core-component',
        children: [
          {
            path: ':reference',
            component: LogListComponent,
            canActivate: [AuthService],
            title: 'Log'
          }
        ]
      }
    ]
  }
];
