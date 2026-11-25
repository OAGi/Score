import {Routes} from '@angular/router';

import {AuthService} from '../../authentication/auth.service';

export const BCCP_DETAIL_ROUTES: Routes = [
  {
    path: 'core_component/bccp/:manifestId',
    children: [
      {
        path: '**',
        loadComponent: () => import('./bccp-detail.component').then(m => m.BccpDetailComponent),
        canActivate: [AuthService],
        title: 'Core Component'
      }
    ]
  }
];
