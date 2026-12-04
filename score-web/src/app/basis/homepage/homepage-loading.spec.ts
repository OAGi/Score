import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of, Subject } from 'rxjs';
import { vi } from 'vitest';
import { HomepageComponent } from './homepage.component';
import { AuthService } from '../../authentication/auth.service';
import { WebPageInfoService } from '../basis.service';
import { CcListService } from '../../cc-management/cc-list/domain/cc-list.service';
import { BieListService } from '../../bie-management/bie-list/domain/bie-list.service';
import { CodeListService } from '../../code-list-management/domain/code-list.service';
import { AgencyIdListService } from '../../agency-id-list-management/domain/agency-id-list.service';
import { NamespaceService } from '../../namespace-management/domain/namespace.service';
import { ReleaseService } from '../../release-management/domain/release.service';
import { LibraryService } from '../../library-management/domain/library.service';

@Component({ template: '' })
class EmptyRouteStub {}

describe('Homepage loading skeletons and parallel API calls', () => {
  let fixture: ComponentFixture<HomepageComponent>;
  let workingRelease$: Subject<any>;
  let ccSummary$: Subject<any>;
  let bieSummary$: Subject<any>;
  let getWorkingRelease: ReturnType<typeof vi.fn>;
  let getSummaryCcList: ReturnType<typeof vi.fn>;
  let getSummaryBieList: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    workingRelease$ = new Subject();
    ccSummary$ = new Subject();
    bieSummary$ = new Subject();
    getWorkingRelease = vi.fn(() => workingRelease$);
    getSummaryCcList = vi.fn(() => ccSummary$);
    getSummaryBieList = vi.fn(() => bieSummary$);

    const stateColor = { background: '#1976d2', font: '#fff' };
    TestBed.configureTestingModule({
      imports: [HomepageComponent, NoopAnimationsModule],
      providers: [
        provideRouter(['core_component', 'data_type', 'code_list', 'agency_id_list', 'profile_bie'].map(path => ({ path, component: EmptyRouteStub }))),
        { provide: AuthService, useValue: { getUserToken: () => ({ username: 'oagis', roles: ['developer'], tenant: { enabled: false } }) } },
        { provide: WebPageInfoService, useValue: { getComponentStateColorSet: () => stateColor, getReleaseStateColorSet: () => stateColor } },
        { provide: LibraryService, useValue: { getLibrarySummaryList: () => of([{ libraryId: 1, name: 'connectSpec', isDefault: true }]) } },
        { provide: CodeListService, useValue: { getCodeListListPage: () => of({ list: [] }) } },
        { provide: AgencyIdListService, useValue: { getAgencyIdListListPage: () => of({ list: [] }) } },
        { provide: NamespaceService, useValue: { getNamespaceSummaries: () => of([]) } },
        { provide: ReleaseService, useValue: { getWorkingRelease } },
        { provide: CcListService, useValue: { getSummaryCcList } },
        { provide: BieListService, useValue: { getSummaryBieList } },
      ],
    });

    fixture = TestBed.createComponent(HomepageComponent);
    fixture.detectChanges();
  });

  it('fetches CC and BIE summaries in parallel without waiting for working release', () => {
    expect(getWorkingRelease).toHaveBeenCalledTimes(1);
    expect(getSummaryCcList).toHaveBeenCalledTimes(1);
    expect(getSummaryBieList).toHaveBeenCalledTimes(1);
  });

  it('shows skeletons instead of 0 and empty messages while data is loading, then renders data on completion', () => {
    const el: HTMLElement = fixture.nativeElement;

    // While pending: skeletons are shown, no donut total "0", no empty ranking/work text, no "(0)" tab label.
    expect(el.querySelectorAll('score-state-donut .total-skeleton').length).toBeGreaterThan(0);
    expect(el.querySelectorAll('score-state-donut text.total').length).toBe(0);
    expect(el.querySelectorAll('score-state-summary .states-skeleton').length).toBeGreaterThan(0);
    expect(el.querySelector('score-user-state-ranking .ranking-skeleton')).toBeTruthy();
    expect(el.querySelector('score-user-state-ranking .empty')).toBeNull();
    expect(el.querySelector('.work-skeleton-grid')).toBeTruthy();
    expect(el.querySelector('.work-empty')).toBeNull();
    expect(el.textContent).not.toContain('Core Components (0)');
    expect(el.textContent).not.toContain('BIEs (0)');

    // Resolve working release and CC summary
    workingRelease$.next({ releaseId: 7, releaseNum: 'Working', workingRelease: true, state: 'Initialized' });
    workingRelease$.complete();
    ccSummary$.next({
      numberOfTotalCcByStates: {},
      numberOfMyCcByStates: {},
      ccByUsersAndStates: {},
      myRecentCCs: [],
      ccByTypesUsersAndStates: {
        ACC: { oagis: { WIP: 5 } },
      },
    });
    ccSummary$.complete();
    fixture.detectChanges();

    // CC section is loaded; BIE section is still loading
    const ccDonut = el.querySelectorAll('score-state-donut')[0];
    const bieDonut = el.querySelectorAll('score-state-donut')[1];
    expect(ccDonut.querySelector('text.total')?.textContent?.trim()).toBe('5');
    expect(bieDonut.querySelector('.total-skeleton')).toBeTruthy();
    expect(el.querySelector('score-user-state-ranking .ranking-skeleton')).toBeNull();
    expect(el.querySelector('.work-skeleton-grid')).toBeNull();
    expect(el.querySelector('.work-empty')?.textContent).toContain('No recent work on core components');

    // Resolve BIE summary
    bieSummary$.next({
      numberOfTotalBieByStates: { WIP: 3 },
      numberOfMyBieByStates: {},
      bieByUsersAndStates: { oagis: { WIP: 3 } },
      myRecentBIEs: [],
    });
    bieSummary$.complete();
    fixture.detectChanges();

    expect(bieDonut.querySelector('text.total')?.textContent?.trim()).toBe('3');
    expect(el.querySelectorAll('.total-skeleton').length).toBe(0);
  });
});
