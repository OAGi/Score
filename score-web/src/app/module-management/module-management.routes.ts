import { Routes } from '@angular/router';
import { MODULE_SET_LIST_ROUTES } from './module-set/module-set-list.routes';
import { MODULE_SET_RELEASE_ROUTES } from './module-set-release/module-set-release.routes';

export const MODULE_MANAGEMENT_ROUTES: Routes = [...MODULE_SET_LIST_ROUTES, ...MODULE_SET_RELEASE_ROUTES];
