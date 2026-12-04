import { Routes } from '@angular/router';

import { AuthService } from '../../authentication/auth.service';

import { BieUpliftComponent } from './bie-uplift.component';
import { BieUpliftProfileBieComponent } from './bie-uplift-profile-bie.component';

/** Uplift of a BIE to another release: it is opened less than the other BIE screens, so it is loaded when it is first opened. */

export const BIE_UPLIFT_ROUTES: Routes = [
  {
    path: '',
    component: BieUpliftProfileBieComponent,
    canActivate: [AuthService],
    title: 'Uplift BIE'
  },
  {
    path: ':topLevelAsbiepId',
    component: BieUpliftComponent,
    canActivate: [AuthService],
    title: 'Uplift BIE'
  }
];
