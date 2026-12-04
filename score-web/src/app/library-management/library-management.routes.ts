import { Routes } from '@angular/router';
import { AuthService } from '../authentication/auth.service';
import { canActivateUser, ONLY_ADMINISTRATORS } from '../authentication/can-activate-user';

import { LibraryListComponent } from './library-list/library-list.component';
import { LibraryCreateComponent } from './library-create/library-create.component';
import { LibraryDetailComponent } from './library-detail/library-detail.component';

/** A user who may not create a library goes to the library list. */
const administrator = canActivateUser(ONLY_ADMINISTRATORS, '/library');

export const LIBRARY_MANAGEMENT_ROUTES: Routes = [
  {
    path: 'library',
    children: [
      {
        path: '',
        component: LibraryListComponent,
        canActivate: [AuthService],
        title: 'Library'
      },
      {
        path: 'create',
        component: LibraryCreateComponent,
        canActivate: [AuthService, administrator],
        title: 'Create Library'
      },
      {
        path: ':id',
        component: LibraryDetailComponent,
        canActivate: [AuthService],
        title: 'Library'
      }
    ]
  }
];
