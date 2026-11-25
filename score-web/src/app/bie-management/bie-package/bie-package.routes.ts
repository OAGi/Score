import {Routes} from '@angular/router';

import {AuthService} from '../../authentication/auth.service';

export const BIE_PACKAGE_ROUTES: Routes = [
  {
    path: 'bie_package',
    children: [
      {
        path: '',
        loadComponent: () => import('./bie-package-list/bie-package-list.component').then(m => m.BiePackageListComponent),
        canActivate: [AuthService],
        title: 'BIE Package'
      },
      {
        path: ':id',
        title: 'BIE Package',
        children: [
          {
            path: '**',
            loadComponent: () => import('./bie-package-detail/bie-package-detail.component').then(m => m.BiePackageDetailComponent),
            canActivate: [AuthService],
            title: 'BIE Package'
          }
        ]
      }
    ]
  }
];
