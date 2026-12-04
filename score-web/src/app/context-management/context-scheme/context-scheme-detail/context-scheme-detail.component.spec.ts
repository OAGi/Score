import { AuthService } from '../../../authentication/auth.service';
import { TestBed } from '@angular/core/testing';
import { ContextSchemeService } from '../domain/context-scheme.service';
import { ContextCategoryService } from '../../context-category/domain/context-category.service';
import { CodeListService } from '../../../code-list-management/domain/code-list.service';
import { BusinessContextService } from '../../business-context/domain/business-context.service';
import { Location } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatDialog } from '@angular/material/dialog';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { Title } from '@angular/platform-browser';
import { SpellingCorrectionService } from '../../../common/list-search/spelling-correction';
import { vi } from 'vitest';
import { of } from 'rxjs';
import { SelectionModel } from '@angular/cdk/collections';
import { hashCode } from '../../../common/utility';
import { ContextSchemeDetailComponent } from './context-scheme-detail.component';

describe('ContextSchemeDetailComponent', () => {
  it('should be defined', () => {
    expect(ContextSchemeDetailComponent).toBeTruthy();
  });

  it('passes the current context scheme id to the uniqueness check when updating', () => {
    const callback = vi.fn();
    const service = {
      checkUniqueness: vi.fn().mockReturnValue(of(false))
    };
    const ctx: any = {
      service,
      contextSchemeUpdateRequest: {
        contextSchemeId: 42,
        schemeId: 'scheme-id',
        schemeAgencyId: 'agency-id',
        schemeVersionId: '1.0'
      }
    };
    ctx.checkUniqueness = ContextSchemeDetailComponent.prototype.checkUniqueness;

    ctx.checkUniqueness(callback);

    expect(service.checkUniqueness).toHaveBeenCalledWith('scheme-id', 'agency-id', '1.0', 42);
    expect(callback).toHaveBeenCalled();
  });
});

/**
 * Whitespace-only Scheme ID, Agency ID and Version must keep the Update button disabled.
 */
describe('ContextSchemeDetailComponent.isDisabled', () => {
  function disabledFor(overrides: any): boolean {
    const ctx: any = { disabled: false, isUpdating: false };
    const scheme: any = {
      contextCategoryId: 1, schemeName: 'Name', schemeId: 'GEO', schemeAgencyId: 'OAGi', schemeVersionId: '1.0',
      ...overrides
    };
    return ContextSchemeDetailComponent.prototype.isDisabled.call(ctx, scheme);
  }

  it('is enabled when every required field has text', () => {
    expect(disabledFor({})).toBe(false);
  });

  it('is disabled when Scheme ID, Agency ID or Version is whitespace-only', () => {
    expect(disabledFor({ schemeId: '   ' })).toBe(true);
    expect(disabledFor({ schemeAgencyId: '   ' })).toBe(true);
    expect(disabledFor({ schemeVersionId: '   ' })).toBe(true);
  });
});

/** The header checkbox selects what `allRows` gives, so it must not give the values that the search hides. */
describe('ContextSchemeDetailComponent.allRows', () => {
  afterEach(() => TestBed.resetTestingModule());

  it('gives only the values that the shown search finds', () => {
    TestBed.configureTestingModule({
      providers: [AuthService, ContextSchemeService, ContextCategoryService, CodeListService, BusinessContextService, Location,
        ActivatedRoute, Router, MatSnackBar, MatDialog, ConfirmDialogService, Title, SpellingCorrectionService]
        .map(provide => ({ provide, useValue: { getUserToken: () => ({ username: 'spec' }) } }))
    });
    const component = TestBed.runInInjectionContext(() => new ContextSchemeDetailComponent()) as any;
    const maximum = { guid: '1', value: 'MAXIMUM', meaning: 'Maximum' };
    const minimum = { guid: '2', value: 'MINIMUM', meaning: 'Minimum' };
    component.values = [maximum, minimum];
    let term = 'maximum';
    Object.defineProperty(component, 'view', { value: () => ({ shownSearchTerm: () => term }) });

    expect(component.allRows()).toEqual([maximum]);
    term = '';
    expect(component.allRows()).toEqual([maximum, minimum]);
  });
});

describe('ContextSchemeDetailComponent.doUpdate', () => {
  it('takes the saved values with their IDs, so that the next update keeps them', () => {
    const saved = [{ contextSchemeValueId: 23, guid: 'x', value: 'X', used: false }];
    const component = Object.create(ContextSchemeDetailComponent.prototype) as any;
    component.service = {
      update: vi.fn(() => of(null)),
      getContextSchemeValues: vi.fn(() => of(saved))
    };
    component.snackBar = { open: vi.fn() };
    component.titleService = { setTitle: vi.fn() };
    component.selection = new SelectionModel<string>(true, []);
    component.view = () => ({ reload: vi.fn() });
    component.contextSchemeUpdateRequest = { contextSchemeId: 7, contextSchemeValueList: [{ guid: 'x', value: 'X' }] };

    component.doUpdate();

    expect(component.service.getContextSchemeValues).toHaveBeenCalledWith(7);
    expect(component.values).toBe(saved);
    expect(component.contextSchemeUpdateRequest.contextSchemeValueList).toBe(saved);
    expect(component.hashCode).toBe(hashCode(component.contextSchemeUpdateRequest));
    expect(component.isUpdating).toBe(false);
  });
});
