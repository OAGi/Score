import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of } from 'rxjs';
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
import { GithubIntegrationService } from '../../cc-management/domain/github-integration.service';

describe('GitHub Issues on the Home page are for Developers', () => {
  async function render(roles: string[], enabled = true): Promise<HTMLElement> {
    const stateColor = { background: '#000', font: '#fff' };
    TestBed.configureTestingModule({
      imports: [HomepageComponent, NoopAnimationsModule],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { getUserToken: () => ({ username: 'alice', roles, tenant: { enabled: false } }) } },
        { provide: WebPageInfoService, useValue: { getComponentStateColorSet: () => stateColor, getReleaseStateColorSet: () => stateColor } },
        { provide: LibraryService, useValue: { getLibrarySummaryList: () => of([{ libraryId: 1, name: 'connectSpec', isDefault: true }]) } },
        { provide: CodeListService, useValue: { getCodeListListPage: () => of({ list: [] }) } },
        { provide: AgencyIdListService, useValue: { getAgencyIdListListPage: () => of({ list: [] }) } },
        { provide: NamespaceService, useValue: { getNamespaceSummaries: () => of([]) } },
        { provide: ReleaseService, useValue: { getWorkingRelease: () => of({ releaseId: 7, releaseNum: 'Working', workingRelease: true, state: 'Initialized' }) } },
        { provide: GithubIntegrationService, useValue: { getStatus: () => of({ enabled, connected: false }), getLibraryMilestones: () => of([]) } },
        {provide: CcListService, useValue: {
          getSummaryCcList: () => of({ numberOfTotalCcByStates: {}, numberOfMyCcByStates: {}, ccByUsersAndStates: {}, myRecentCCs: [], ccByTypesUsersAndStates: {} }),
          getSummaryCcExtList: () => of({ numberOfTotalCcExtByStates: {}, numberOfMyCcExtByStates: {}, ccExtByUsersAndStates: {}, myExtensionsUnusedInBIEs: [], ccExtCountsByReleases: [] })}},
        { provide: BieListService, useValue: { getSummaryBieList: () => of({ numberOfTotalBieByStates: {}, numberOfMyBieByStates: {}, bieByUsersAndStates: {}, myRecentBIEs: [] }) } },
      ],
    });
    const fixture = TestBed.createComponent(HomepageComponent);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the box to a Developer while the integration is on', async () => {
    expect((await render(['developer'])).querySelector('score-github-issues .github-issues')).toBeTruthy();
  });

  it('does not show the box to an End-User', async () => {
    expect((await render(['end-user'])).querySelector('score-github-issues')).toBeNull();
  });

  it('does not show the box to a Developer while the integration is off', async () => {
    expect((await render(['developer'], false)).querySelector('score-github-issues .github-issues')).toBeNull();
  });
});
