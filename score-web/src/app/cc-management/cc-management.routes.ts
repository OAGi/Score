import { Routes } from '@angular/router';
import { ACC_DETAIL_ROUTES } from './acc-detail/acc-detail.routes';
import { ASCCP_DETAIL_ROUTES } from './asccp-detail/asccp-detail.routes';
import { BCCP_DETAIL_ROUTES } from './bccp-detail/bccp-detail.routes';
import { BDT_DETAIL_ROUTES } from './bdt-detail/bdt-detail.routes';
import { CC_LIST_ROUTES } from './cc-list/cc-list.routes';
import { DT_LIST_ROUTES } from './dt-list/dt-list.routes';
import { EXTENSION_DETAIL_ROUTES } from './extension-detail/extension-detail.routes';
import { MODEL_BROWSER_ROUTES } from './model-browser/model-browser.routes';

export const CC_MANAGEMENT_ROUTES: Routes = [...CC_LIST_ROUTES, ...DT_LIST_ROUTES, ...ACC_DETAIL_ROUTES, ...ASCCP_DETAIL_ROUTES, ...BCCP_DETAIL_ROUTES, ...BDT_DETAIL_ROUTES, ...EXTENSION_DETAIL_ROUTES, ...MODEL_BROWSER_ROUTES];
