import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialog, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { AuthService } from '../authentication/auth.service';
import { BusinessTermService } from '../business-term-management/domain/business-term.service';
import { ConfirmDialogService } from '../common/confirm-dialog/confirm-dialog.service';
import { BusinessContextService } from '../context-management/business-context/domain/business-context.service';
import { ReleaseChoice } from '../release-management/domain/release-choice';
import { ReleaseService } from '../release-management/domain/release.service';
import { BieCopyProfileBieComponent } from './bie-copy/bie-copy-profile-bie.component';
import { BieBusinessTermAssignDialogComponent } from './bie-edit/bie-business-term-assign-dialog/bie-business-term-assign-dialog.component';
import { BieExpressComponent } from './bie-express/bie-express.component';
import { BieListComponent } from './bie-list/bie-list.component';
import { BiePackageBieDialogComponent } from './bie-package/bie-package-add-bie-dialog/bie-package-bie-dialog.component';
import { OasDocAssignDialogComponent } from './openapi-doc/oas-doc-assign-dialog/oas-doc-assign-dialog.component';

/**
 * Which branches the screens that choose among existing BIEs offer: those that have any BIE in the list of the screen. Each
 * screen asks for the numbers with what its list always applies, and leaves out the branches that have none.
 */
const CAN_VIEW = { access: 'CanView' };

const branches = () => [
  { releaseId: 3, releaseNum: '10.13.3', state: 'Published', workingRelease: false, count: 2 },
  { releaseId: 9, releaseNum: 'Working', state: 'Published', workingRelease: true, count: 1 },
];

/** The parts of a screen that opening it and choosing a library use; the screen's own methods are the real ones. */
function screen(component: { prototype: object }, parts: Record<string, unknown> = {}): any {
  const auth = { getUserToken: () => undefined };
  const view = { setFilter: vi.fn(), filterValue: vi.fn(() => undefined), onSearch: vi.fn() };
  const self: any = Object.create(component.prototype);
  return Object.assign(self, {
    auth,
    view: () => view,
    ready: signal(false),
    extraParams: signal<Record<string, string>>({}),
    selection: { clear: vi.fn() },
    releaseChoice: new ReleaseChoice(auth as never, 'BIE'),
    libraryChoice: {
      library: undefined as unknown,
      init(libraries: unknown[]) {
        this.library = libraries[0];
      },
      choose(library: unknown) {
        this.library = library;
      }
    },
    libraryService: { getLibrarySummaryList: () => of([{ libraryId: 7 }]) },
    releaseService: { getReleaseSummaryListWithCount: vi.fn(() => of(branches())) },
  }, parts);
}

describe('Branches offered by the screens that choose among existing BIEs', () => {
  const copyParts = {
    route: { snapshot: { queryParamMap: { get: () => '1' } } },
    bizCtxService: { getBusinessContextsByBizCtxIds: () => of([{ businessContextId: 1, name: 'EU' }]) },
  };

  const screens: [string, { prototype: object }, Record<string, string> | undefined, Record<string, unknown>][] = [
    ['BIE list', BieListComponent, undefined, {}],
    ['Express BIE', BieExpressComponent, { ...CAN_VIEW, excludePropertyTerms: 'Meta Header,Pagination Response' }, {}],
    ['Copy BIE', BieCopyProfileBieComponent, CAN_VIEW, copyParts],
    ['Add BIE for OpenAPI Document', OasDocAssignDialogComponent, CAN_VIEW, {}],
  ];

  describe.each(screens)('%s', (_name, component, filter, parts) => {
    const options = filter ? { filter, dropEmpty: true } : { dropEmpty: true };

    it('asks with what its list always applies, and leaves out the branches that have none', () => {
      const self = screen(component, parts);
      self.start();

      expect(self.releaseService.getReleaseSummaryListWithCount.mock.calls).toEqual([['bies', 7, ['Published'], options]]);
      expect(self.extraParams()).toEqual({ libraryId: '7', ...(filter ?? {}) });
      // The Working branch has no BIE to choose.
      expect((self.releases ?? self.releaseChoice.releases).map((r: any) => r.releaseNum)).toEqual(['10.13.3']);
    });

    it('asks the same way for the library chosen next', () => {
      const self = screen(component, parts);
      self.onLibraryChange({ libraryId: 8 });

      expect(self.releaseService.getReleaseSummaryListWithCount.mock.calls).toEqual([['bies', 8, ['Published'], options]]);
      expect(self.extraParams()).toEqual({ libraryId: '8', ...(filter ?? {}) });
    });
  });

  describe('Add BIE to a BIE Package', () => {
    function open(data: object) {
      const self = screen(BiePackageBieDialogComponent, { data: { biePackage: { biePackageId: 1, libraryId: 7 }, ...data } });
      self.extraParams = self.extraParamsOf();
      self.start();
      return self;
    }

    it('counts every BIE of the library of the package: the state that the list starts with is a search', () => {
      const self = open({});

      expect(self.releaseService.getReleaseSummaryListWithCount.mock.calls)
        .toEqual([['bies', 7, undefined, { filter: { libraryId: '7' }, dropEmpty: true }]]);
      expect(self.view().setFilter).toHaveBeenCalledWith('states', ['Production']);
      expect(self.releaseChoice.releases.map((r: any) => r.releaseNum)).toEqual(['10.13.3']);
    });

    it('leaves the BIE being replaced out of the numbers, as out of the list', () => {
      const self = open({ den: 'Order. Order', excludeTopLevelAsbiepIds: [5] });

      expect(self.releaseService.getReleaseSummaryListWithCount.mock.calls)
        .toEqual([['bies', 7, undefined, { filter: { libraryId: '7', excludeTopLevelAsbiepIds: '5' }, dropEmpty: true }]]);
      expect(self.extraParams).toEqual({ libraryId: '7', excludeTopLevelAsbiepIds: '5' });
    });
  });

  describe('Assign Business Term', () => {
    afterEach(() => TestBed.resetTestingModule());

    it('offers the branches of the BIEs that have a business term, the newest first, by their number alone', () => {
      const getReleaseSummaryListWithCount = vi.fn(() => of([
        { releaseId: 1, releaseNum: '10.9', count: 4 }, { releaseId: 3, releaseNum: '10.13.3', count: 2 }]));
      TestBed.configureTestingModule({
        providers: [
          { provide: AuthService, useValue: { getUserToken: () => undefined } },
          { provide: ReleaseService, useValue: { getReleaseSummaryListWithCount } },
          { provide: BusinessContextService, useValue: { getBusinessContextSummaries: () => of([]) } },
          { provide: BusinessTermService, useValue: {} },
          { provide: ConfirmDialogService, useValue: {} },
          { provide: MatSnackBar, useValue: {} },
          { provide: MatDialog, useValue: {} },
          { provide: MatDialogRef, useValue: {} },
          { provide: MAT_DIALOG_DATA, useValue: { bieId: 1, bieType: 'BBIE', den: 'Order. Identifier', libraryId: 7 } },
        ]
      });

      const dialog = TestBed.runInInjectionContext(() => new BieBusinessTermAssignDialogComponent());

      expect(getReleaseSummaryListWithCount.mock.calls).toEqual([['business-terms', 7, undefined, { dropEmpty: true }]]);
      expect(dialog.filterOptions()['releaseIdList']).toEqual([{ value: '3', label: '10.13.3' }, { value: '1', label: '10.9' }]);
    });
  });
});
