import {CountsByUsersAndStates, ccCountOfState, ccCountsByKinds, ccCountsByUsersAndStates, ccDestinations} from './cc-summary-counts';
import {ExtReleaseCount, extDestinations} from './ext-destinations';
import { Destination, DestinationsDirective } from '../../common/destinations/destinations';
import {HttpParams} from '@angular/common/http';
import { AfterViewInit, ChangeDetectorRef, Component, OnDestroy, OnInit, ViewChild, inject, ChangeDetectionStrategy } from '@angular/core';
import {MatPaginator} from '@angular/material/paginator';
import {MatSort, MatSortHeader} from '@angular/material/sort';
import {MatTableDataSource, MatTable, MatColumnDef, MatHeaderCellDef, MatHeaderCell, MatCellDef, MatCell, MatHeaderRowDef, MatHeaderRow, MatRowDef, MatRow} from '@angular/material/table';
import { Router, RouterLink } from '@angular/router';
import {BieListService} from '../../bie-management/bie-list/domain/bie-list.service';
import {BieListEntry} from '../../bie-management/bie-list/domain/bie-list';
import {CcListService} from '../../cc-management/cc-list/domain/cc-list.service';
import {UserExtensionGroup} from '../../cc-management/domain/core-component-node';
import {StateProgressBarItem} from '../../common/state-progress-bar/state-progress-bar';
import { UsersView, ViewToggleComponent } from '../../common/state-dashboard/view-toggle.component';
import { RankingState, UserStateRankingComponent } from '../../common/state-dashboard/user-state-ranking.component';
import {AuthService} from '../../authentication/auth.service';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import {forkJoin, Observable, of, ReplaySubject, Subject} from 'rxjs';
import {catchError, finalize, shareReplay, takeUntil} from 'rxjs/operators';
import {base64Encode, initFilter, loadLibrary, saveLibrary} from '../../common/utility';
import {CcListEntry} from '../../cc-management/cc-list/domain/cc-list';
import {ReleaseSummary} from '../../release-management/domain/release';
import {ReleaseService} from '../../release-management/domain/release.service';
import {WebPageInfoService} from '../basis.service';
import {LibrarySummary} from '../../library-management/domain/library';
import {CodeListService} from '../../code-list-management/domain/code-list.service';
import {AgencyIdListService} from '../../agency-id-list-management/domain/agency-id-list.service';
import {NamespaceService} from '../../namespace-management/domain/namespace.service';
import {LibraryService} from '../../library-management/domain/library.service';
import { WorkItemCard } from '../../common/state-dashboard/work-item-card.component';
import { WorkItemListComponent } from '../../common/state-dashboard/work-item-list.component';
import { TableSkeletonComponent } from '../../common/state-dashboard/table-skeleton.component';
import {UserToken} from '../../authentication/domain/auth';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import {MatTabGroup, MatTab, MatTabContent} from '@angular/material/tabs';
import { CarouselComponent } from '../../common/carousel/carousel.component';
import { StateSummaryComponent } from '../../common/state-dashboard/state-summary.component';
import {MatFormField, MatLabel} from '@angular/material/form-field';
import {MatSelect} from '@angular/material/select';
import {MatOption} from '@angular/material/autocomplete';
import {MatSelectSearchComponent} from 'ngx-mat-select-search';
import { AsyncPipe } from '@angular/common';
import {GithubIssuesComponent} from './github-issues/github-issues.component';

/** How many of the user's recent work each of the lists on top of the Home page shows. */
const MY_WORK_SIZE = 100;
/** One more than that is asked for, to know whether there is more than the lists show. */
const MY_WORK_FETCH_SIZE = MY_WORK_SIZE + 1;

export interface UserStatesItem {
  username: string;
  WIP: number;
  Draft: number;
  QA: number;
  Candidate: number;
  Production: number;
  ReleaseDraft: number;
  Published: number;
  total: number;
}

@Component({
    selector: 'score-homepage',
    templateUrl: './homepage.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./homepage.component.css'],
    imports: [TitleWithLibrarySelector, MatTabGroup, MatTab, MatTabContent, CarouselComponent, WorkItemListComponent, TableSkeletonComponent, StateSummaryComponent, ViewToggleComponent, MatFormField, MatLabel, MatSelect, FormsModule, MatOption, MatSelectSearchComponent, ReactiveFormsModule, UserStateRankingComponent, MatTable, MatSort, MatColumnDef, MatHeaderCellDef, MatHeaderCell, MatSortHeader, MatCellDef, MatCell, DestinationsDirective, MatHeaderRowDef, MatHeaderRow, MatRowDef, MatRow, MatPaginator, RouterLink, AsyncPipe, GithubIssuesComponent]
})
export class HomepageComponent implements OnInit, AfterViewInit, OnDestroy {
  private readonly destroy$ = new Subject<void>();
  private readonly loadCancel$ = new Subject<void>();

  ccLoading = true;
  ccListsLoading = true;
  bieLoading = true;
  extLoading = true;
  extCardsLoading = true;
  private bieService = inject(BieListService);
  private ccService = inject(CcListService);
  private auth = inject(AuthService);
  private releaseService = inject(ReleaseService);
  private namespaceService = inject(NamespaceService);
  private codeListService = inject(CodeListService);
  private agencyIdListService = inject(AgencyIdListService);
  private libraryService = inject(LibraryService);
  private router = inject(Router);
  private cdr = inject(ChangeDetectorRef);
  webPageInfo = inject(WebPageInfoService);

  stateColorList = [{state: 'WIP', color: '#D32F2F'},
    {state: 'Draft', color: '#7B1FA2'},
    {state: 'QA', color: '#7B1FA2'},
    {state: 'Candidate', color: '#303F9F'},
    {state: 'Production', color: '#303F9F'},
    {state: 'ReleaseDraft', color: '#689F38'},
    {state: 'Published', color: '#388E3C'},
    {state: 'Deleted', color: '#616161'}];

  library: LibrarySummary = new LibrarySummary();
  libraries: LibrarySummary[] = [];
  mappedLibraries: { library: LibrarySummary, selected: boolean }[] = [];

  /* CCs */
  numberOfTotalCCByStates: StateProgressBarItem[];
  /** What the Core Components summary counts, by kind: a number opens the list of each kind that it is of. */
  private ccExtReleaseCounts: ExtReleaseCount[] = [];
  private ccKindCounts: {[kind: string]: CountsByUsersAndStates} = {};
  numberOfMyCCByStates: StateProgressBarItem[];

  numberOfCCsByUsersAndStates = new MatTableDataSource<UserStatesItem>();
  // The sections are created and destroyed as the Overview is switched: each new paginator and sort is connected.
  @ViewChild('numberOfCCsByUsersAndStatesPaginator')
  set numberOfCCsByUsersAndStatesPaginator(paginator: MatPaginator | undefined) {
    if (paginator) {
      this.numberOfCCsByUsersAndStates.paginator = paginator;
    }
  }

  @ViewChild('numberOfCCsByUsersAndStatesSort')
  set numberOfCCsByUsersAndStatesSort(sort: MatSort | undefined) {
    if (sort) {
      this.numberOfCCsByUsersAndStates.sort = sort;
    }
  }

  numberOfCCsByUsers_usernameList: string[] = [];
  numberOfCCsByUsers_usernameListFilterCtrl: FormControl = new FormControl();
  numberOfCCsByUsers_usernameFilteredList: ReplaySubject<string[]> = new ReplaySubject<string[]>(1);
  numberOfCCsByUsers_usernameModel: string[] = [];

  myCcCards: WorkItemCard[] | undefined;
  /** Whether a list of My work has more than the MY_WORK_SIZE that it shows (by its key). */
  private myWorkHasMore = {cc: false, bie: false, ext: false};
  private myRecentCCEntries: CcListEntry[] = [];
  /** The Code Lists and Agency ID Lists that the user worked on lately: built into cards together with the Core Components. */
  private myRecentListEntries: { type: string; link: string; element: any }[] = [];
  private namespaceUris = new Map<number, string>();
  /* End of CCs */

  /* BIEs */
  numberOfTotalBieByStates: StateProgressBarItem[];
  numberOfMyBieByStates: StateProgressBarItem[];

  numberOfBiesByUsersAndStates = new MatTableDataSource<UserStatesItem>();
  @ViewChild('numberOfBiesByUsersAndStatesPaginator')
  set numberOfBiesByUsersAndStatesPaginator(paginator: MatPaginator | undefined) {
    if (paginator) {
      this.numberOfBiesByUsersAndStates.paginator = paginator;
    }
  }

  @ViewChild('numberOfBiesByUsersAndStatesSort')
  set numberOfBiesByUsersAndStatesSort(sort: MatSort | undefined) {
    if (sort) {
      this.numberOfBiesByUsersAndStates.sort = sort;
    }
  }

  numberOfBiesByUsers_usernameList: string[] = [];
  numberOfBiesByUsers_usernameListFilterCtrl: FormControl = new FormControl();
  numberOfBiesByUsers_usernameFilteredList: ReplaySubject<string[]> = new ReplaySubject<string[]>(1);
  numberOfBiesByUsers_usernameModel: string[] = [];
  selectedRelease: ReleaseSummary;
  workingRelease: ReleaseSummary;

  myBieCards: WorkItemCard[] | undefined;
  /* End of BIEs */

  /* User Extensions */
  numberOfTotalCcExtByStates: StateProgressBarItem[];
  /** The User Extensions that the user worked on lately, as cards. */
  myExtCards: WorkItemCard[] | undefined;

  numberOfCcExtsByUsersAndStates = new MatTableDataSource<UserStatesItem>();
  @ViewChild('numberOfCcExtsByUsersAndStatesPaginator')
  set numberOfCcExtsByUsersAndStatesPaginator(paginator: MatPaginator | undefined) {
    if (paginator) {
      this.numberOfCcExtsByUsersAndStates.paginator = paginator;
    }
  }

  @ViewChild('numberOfCcExtsByUsersAndStatesSort')
  set numberOfCcExtsByUsersAndStatesSort(sort: MatSort | undefined) {
    if (sort) {
      this.numberOfCcExtsByUsersAndStates.sort = sort;
    }
  }

  numberOfCcExtsByUsers_usernameList: string[] = [];
  numberOfCcExtsByUsers_usernameListFilterCtrl: FormControl = new FormControl();
  numberOfCcExtsByUsers_usernameFilteredList: ReplaySubject<string[]> = new ReplaySubject<string[]>(1);
  numberOfCcExtsByUsers_usernameModel: string[] = [];

  /* End of User Extensions */

  UEGValue = UserExtensionGroup.value;

  /** The sections of the cards, in the order of the cards. */
  get kpiSections(): ('cc' | 'bie' | 'ext')[] {
    return [...(this.isDeveloper ? ['cc' as const] : []), 'bie', ...(this.isTenantEnabled || this.isDeveloper ? [] : ['ext' as const])];
  }

  /** The number on a tab of My work: `100+` when the list has more than it shows. */
  workCount(cards: WorkItemCard[], list: 'cc' | 'bie' | 'ext'): string {
    return this.myWorkHasMore[list] ? `${cards.length}+` : String(cards.length);
  }

  workTabLabel(title: string, cards: WorkItemCard[] | undefined, list: 'cc' | 'bie' | 'ext'): string {
    return cards === undefined ? title : `${title} (${this.workCount(cards, list)})`;
  }

  /** The first MY_WORK_SIZE of the cards, noting whether there were more of them. */
  private capWork(cards: WorkItemCard[], list: 'cc' | 'bie' | 'ext'): WorkItemCard[] {
    this.myWorkHasMore[list] = cards.length > MY_WORK_SIZE;
    return cards.slice(0, MY_WORK_SIZE);
  }

  /** The section below the cards follows the card that the carousel shows. */
  onKpiIndex(index: number) {
    const section = this.kpiSections[index];
    if (section) {
      this.selectedSection = section;
    }
  }

  /** Each users panel shows its chart or its table. */
  ccUsersView: UsersView = 'chart';
  bieUsersView: UsersView = 'chart';
  ccExtUsersView: UsersView = 'chart';

  /** The section shown below the cards: the one of the card that was clicked. */
  selectedSection: 'cc' | 'bie' | 'ext' = this.userToken.roles.includes('developer') ? 'cc' : 'bie';

  /** The colours of a state, as the configuration has them now (a state that it does not name has the default of the home page). */
  stateStyle(state: string): {bg_color: string, text_color: string} {
    const colors = this.webPageInfo.getComponentStateColorSet(state);
    const fallback = this.stateColorList.find(e => e.state === state)?.color;
    return {bg_color: colors?.background || fallback, text_color: colors?.font || '#ffffff'};
  }

  /** {@link stateStyle}, to hand to a child component. */
  stateStyleOf = (state: string) => this.stateStyle(state);

  /** The states that the users rankings split their bars by, with their colors. */
  get rankingStates(): RankingState[] {
    return this.stateColorList.map(item => {
      const style = this.stateStyle(item.state);
      return {state: item.state, background: style.bg_color, font: style.text_color};
    });
  }

  /** What every link of the Core Components ranking carries: the Working release the Home page counts on. */
  get ccBaseParams(): {key: string, value: any}[] {
    return this.workingRelease ? [{key: 'releaseId', value: this.workingRelease.releaseId}] : [];
  }

  /** What every link of the BIEs carries: the release, unless it is all of them. */
  get bieBaseParams(): {key: string, value: any}[] {
    return this.selectedRelease?.releaseId > 0 ? [{key: 'releaseIds', value: this.selectedRelease.releaseId}] : [];
  }

  /** `q` for the BIE list. */
  bieQ(set: any): string {
    return this.q([...set, ...this.bieBaseParams]);
  }

  /** The pages that a number of the Core Components summary opens (of a user, of a state, or of both). */
  ccDestinationsOf = (username?: string, state?: string): Destination[] =>
    ccDestinations(this.ccKindCounts, this.ccBaseParams, state, username);

  /** The pages that a number of the User Extensions summary opens: a list of each release that has some. */
  ccExtDestinationsOf = (username?: string, state?: string): Destination[] =>
    extDestinations(this.ccExtReleaseCounts, UserExtensionGroup.value, state, username);

  ngOnInit() {
    this.libraryService.getLibrarySummaryList().pipe(
      takeUntil(this.destroy$)
    ).subscribe({
      next: libraries => {
        this.initLibraries(libraries);

        if (this.library?.libraryId) {
          this.loadData();
        } else {
          this.clearLoading();
        }
      },
      error: () => this.clearLoading()
    });
  }

  ngOnDestroy() {
    this.loadCancel$.next();
    this.loadCancel$.complete();
    this.destroy$.next();
    this.destroy$.complete();
  }

  private clearLoading() {
    this.ccLoading = false;
    this.ccListsLoading = false;
    this.bieLoading = false;
    this.extLoading = false;
    this.extCardsLoading = false;
    this.numberOfTotalCCByStates ??= [];
    this.numberOfTotalBieByStates ??= [];
    this.numberOfTotalCcExtByStates ??= [];
    this.myCcCards ??= [];
    this.myBieCards ??= [];
    this.myExtCards ??= [];
    this.cdr.markForCheck();
  }

  get userToken(): UserToken {
    return this.auth.getUserToken();
  }

  get isDeveloper(): boolean {
    return this.userToken.roles.includes('developer');
  }

  get isTenantEnabled(): boolean {
    return this.userToken.tenant.enabled;
  }

  initLibraries(libraries: LibrarySummary[]) {
    this.libraries = libraries;
    if (this.libraries.length > 0) {
      const savedLibraryId = loadLibrary(this.auth.getUserToken());
      if (savedLibraryId) {
        this.library = this.libraries.filter(e => e.libraryId === savedLibraryId)[0];
      }
      if (!this.library || !this.library.libraryId) {
        this.library = this.libraries.find(e => e.isDefault) || this.libraries[0];
      }
      if (this.library) {
        saveLibrary(this.auth.getUserToken(), this.library.libraryId);
      }
      this.mappedLibraries = this.libraries.map(e => {
        return {library: e, selected: (this.library.libraryId === e.libraryId)};
      });
    }
  }

  loadData() {
    this.loadCancel$.next();
    if (!this.library?.libraryId) {
      this.workingRelease = undefined;
      this.selectedRelease = undefined;
      this.clearLoading();
      return;
    }

    const userToken = this.userToken;
    const libraryId = this.library.libraryId;
    this.workingRelease = undefined;
    // The BIEs are those of every release.
    this.selectedRelease = {state: '', releaseId: -1, releaseNum: 'All', workingRelease: false};
    this.namespaceUris = new Map();
    this.myRecentCCEntries = [];
    this.myRecentListEntries = [];
    this.numberOfTotalCCByStates = undefined;
    this.numberOfTotalBieByStates = undefined;
    this.numberOfTotalCcExtByStates = undefined;
    this.myCcCards = undefined;
    this.myBieCards = undefined;
    this.myExtCards = this.isDeveloper ? [] : undefined;
    this.ccLoading = true;
    this.ccListsLoading = true;
    this.bieLoading = true;
    this.extLoading = !this.isDeveloper;
    this.extCardsLoading = !this.isDeveloper;

    this.namespaceService.getNamespaceSummaries(libraryId).pipe(
      takeUntil(this.loadCancel$),
      catchError(() => of([]))
    ).subscribe(namespaces => {
      this.namespaceUris = new Map(namespaces.map(e => [e.namespaceId, e.uri] as [number, string]));
      this.rebuildCcCards();
    });

    const workingRelease$ = this.releaseService.getWorkingRelease(libraryId).pipe(
      takeUntil(this.loadCancel$),
      catchError(() => of(undefined)),
      shareReplay(1)
    );

    workingRelease$.subscribe(workingRelease => {
      this.workingRelease = workingRelease;
      if (workingRelease) {
        this.loadRecentLists(userToken, workingRelease);
      } else {
        this.ccListsLoading = false;
      }
    });

    this.initSummaryCCs(userToken, workingRelease$);
    this.initSummaryBIEs(userToken);
    // A developer does not make User Extensions.
    if (!this.isDeveloper) {
      this.initSummaryUserExtensions(userToken);
    }
  }

  onLibraryChange(library: LibrarySummary) {
    this.library = library;
    saveLibrary(this.auth.getUserToken(), this.library.libraryId);
    this.loadData();
  }

  initSummaryCCs(userToken, workingRelease$: Observable<ReleaseSummary | undefined> = of(this.workingRelease)) {
    const styleOf = (state: string) => this.stateStyle(state);
    forkJoin({
      workingRelease: workingRelease$,
      summaryCcInfo: this.ccService.getSummaryCcList(this.library.libraryId)
    }).pipe(
      takeUntil(this.loadCancel$),
      finalize(() => {
        this.ccLoading = false;
        this.cdr.markForCheck();
      })
    ).subscribe({
      next: ({workingRelease, summaryCcInfo}) => {
        this.workingRelease = workingRelease;
        const releaseParams = workingRelease ?
          [{key: 'releaseId', value: workingRelease.releaseId}] :
          [];
        const ccByUsersAndStates = ccCountsByUsersAndStates(summaryCcInfo.ccByTypesUsersAndStates);
        this.ccKindCounts = ccCountsByKinds(summaryCcInfo.ccByTypesUsersAndStates);

        this.numberOfTotalCCByStates = [];
        this.numberOfMyCCByStates = [];
        for (const item of this.stateColorList) {
          this.numberOfTotalCCByStates.push({
            name: item.state,
            value: ccCountOfState(ccByUsersAndStates, item.state),
            href: ['/core_component', [{key: 'states', value: item.state}, ...releaseParams]],
            destinations: ccDestinations(this.ccKindCounts, releaseParams, item.state),
            disabled: false,
            // Read when it is drawn, not when the item is made: the colours are the configuration's, which may arrive or change later.
            get style() {
              return styleOf(item.state);
            }
          });
          this.numberOfMyCCByStates.push({
            name: item.state,
            value: ccCountOfState(ccByUsersAndStates, item.state, userToken.username),
            href: ['/core_component', [{key: 'states', value: item.state}, ...releaseParams, {key: 'ownerLoginIdList', value: userToken.username}]],
            disabled: false,
            // Read when it is drawn, not when the item is made: the colours are the configuration's, which may arrive or change later.
            get style() {
              return styleOf(item.state);
            }
          });
        }

        const numberOfCCsByUsersAndStatesData = [];
        this.numberOfCCsByUsers_usernameList = [];
        let data = {};
        let total = 0;
        for (const username of this.keys(ccByUsersAndStates)) {
          total = 0;
          data = {username};
          for (const item of this.stateColorList) {
            data[item.state] = ccByUsersAndStates[username][item.state] || 0;
            total += data[item.state];
          }
          data['total'] = total;
          numberOfCCsByUsersAndStatesData.push(data);
          this.numberOfCCsByUsers_usernameList.push(username);
        }
        this.numberOfCCsByUsersAndStates.data = numberOfCCsByUsersAndStatesData;
        this.numberOfCCsByUsers_usernameModel =
          this.keepListedUsers(this.numberOfCCsByUsersAndStates, this.numberOfCCsByUsers_usernameModel, this.numberOfCCsByUsers_usernameList);

        initFilter(
          this.numberOfCCsByUsers_usernameListFilterCtrl,
          this.numberOfCCsByUsers_usernameFilteredList,
          this.numberOfCCsByUsers_usernameList
        );

        this.myRecentCCEntries = summaryCcInfo.myRecentCCs;
        this.ccLoading = false;
        this.rebuildCcCards();
      },
      error: () => {
        this.numberOfTotalCCByStates ??= [];
        this.myCcCards ??= [];
      }
    });
  }

  /** The cards of the recent Core Components, Code Lists and Agency ID Lists: made again when the namespaces or the lists arrive. */
  private rebuildCcCards() {
    if (this.ccLoading) {
      return;
    }
    const uri = (namespaceId: number) => this.namespaceUris.get(namespaceId);
    const ccCards: WorkItemCard[] = this.myRecentCCEntries.map(element => ({
      type: element.type.endsWith('DT') ? 'Data Type' : element.type,
      title: element.den,
      link: this.ccLink(element),
      state: element.state,
      stateClass: 'cc-state' as const,
      meta: [{label: 'Rev.', value: element.log?.revisionNum}],
      details: [
        {label: 'Namespace', value: uri(element.namespaceId), placeholder: 'No namespace'},
        {label: 'Definition', value: element.definition?.content, placeholder: 'No definition'}
      ],
      updatedWhen: element.lastUpdated?.when
    }));
    const listCards: WorkItemCard[] = (this.myRecentListEntries || []).map(({type, link, element}) =>
      this.listCard(type, link, element)
    );
    const updated = (card: WorkItemCard) => card.updatedWhen ? new Date(card.updatedWhen).getTime() : 0;
    const allCards = [...ccCards, ...listCards].sort((a, b) => updated(b) - updated(a));
    if (allCards.length === 0 && this.ccListsLoading) {
      return;
    }
    // The latest of them all, as many as the Core Components alone were.
    this.myCcCards = this.capWork(allCards, 'cc');
  }

  /** The Code Lists and the Agency ID Lists that the user owns and is working on, the latest of each. */
  private loadRecentLists(userToken: UserToken, workingRelease: ReleaseSummary = this.workingRelease) {
    if (!workingRelease) {
      this.ccListsLoading = false;
      this.rebuildCcCards();
      return;
    }
    const params = new HttpParams()
      .set('libraryId', this.library.libraryId)
      .set('releaseId', workingRelease.releaseId)
      .set('states', 'WIP,Draft,Candidate')
      .set('ownerLoginIdList', userToken.username)
      .set('orderBy', '-lastUpdateTimestamp')
      .set('pageIndex', 0)
      .set('pageSize', MY_WORK_FETCH_SIZE);
    forkJoin([
      this.codeListService.getCodeListListPage(params).pipe(catchError(() => of({list: []}))),
      this.agencyIdListService.getAgencyIdListListPage(params).pipe(catchError(() => of({list: []})))
    ]).pipe(
      takeUntil(this.loadCancel$),
      finalize(() => {
        this.ccListsLoading = false;
        this.rebuildCcCards();
        this.cdr.markForCheck();
      })
    ).subscribe(([codeLists, agencyIdLists]) => {
      this.myRecentListEntries = [
        ...(codeLists.list as any[]).map(element => ({type: 'Code List', link: '/code_list/' + element.codeListManifestId, element})),
        ...(agencyIdLists.list as any[]).map(element => ({type: 'Agency ID List', link: '/agency_id_list/' + element.agencyIdListManifestId, element}))
      ];
      this.rebuildCcCards();
    });
  }

  private listCard(type: string, link: string, element: any): WorkItemCard {
    return {
      type, link,
      title: element.name,
      state: element.state,
      stateClass: 'cc-state',
      meta: [{label: 'Rev.', value: element.log?.revisionNum}],
      details: [
        {label: 'Namespace', value: this.namespaceUris.get(element.namespaceId), placeholder: 'No namespace'},
        {label: 'Definition', value: element.definition, placeholder: 'No definition'}
      ],
      updatedWhen: element.lastUpdated?.when
    };
  }

  initSummaryBIEs(userToken) {
    const styleOf = (state: string) => this.stateStyle(state);
    const releaseParams = this.bieBaseParams;
    this.bieService.getSummaryBieList(this.library.libraryId, this.selectedRelease.releaseId).pipe(
      takeUntil(this.loadCancel$),
      finalize(() => {
        this.bieLoading = false;
        this.cdr.markForCheck();
      })
    ).subscribe({
      next: summaryBieInfo => {
        this.numberOfTotalBieByStates = [];
        this.numberOfMyBieByStates = [];
        for (const item of this.stateColorList) {
          this.numberOfTotalBieByStates.push({
            name: item.state,
            value: summaryBieInfo.numberOfTotalBieByStates[item.state] || 0,
            href: ['/profile_bie', [{key: 'states', value: item.state}, ...releaseParams]],
            disabled: false,
            // Read when it is drawn, not when the item is made: the colours are the configuration's, which may arrive or change later.
            get style() {
              return styleOf(item.state);
            }
          });
          this.numberOfMyBieByStates.push({
            name: item.state,
            value: summaryBieInfo.numberOfMyBieByStates[item.state] || 0,
            href: ['/profile_bie', [{key: 'states', value: item.state}, {key: 'ownerLoginIdList', value: userToken.username}, ...releaseParams]],
            disabled: false,
            // Read when it is drawn, not when the item is made: the colours are the configuration's, which may arrive or change later.
            get style() {
              return styleOf(item.state);
            }
          });
        }

        const numberOfBiesByUsersAndStatesData = [];
        this.numberOfBiesByUsers_usernameList = [];
        let data = {};
        let total = 0;
        for (const username of this.keys(summaryBieInfo.bieByUsersAndStates)) {
          total = 0;
          data = {username};
          for (const item of this.stateColorList) {
            data[item.state] = summaryBieInfo.bieByUsersAndStates[username][item.state] || 0;
            total += data[item.state];
          }
          data['total'] = total;
          numberOfBiesByUsersAndStatesData.push(data);
          this.numberOfBiesByUsers_usernameList.push(username);
        }
        this.numberOfBiesByUsersAndStates.data = numberOfBiesByUsersAndStatesData;
        this.numberOfBiesByUsers_usernameModel =
          this.keepListedUsers(this.numberOfBiesByUsersAndStates, this.numberOfBiesByUsers_usernameModel, this.numberOfBiesByUsers_usernameList);

        initFilter(
          this.numberOfBiesByUsers_usernameListFilterCtrl,
          this.numberOfBiesByUsers_usernameFilteredList,
          this.numberOfBiesByUsers_usernameList
        );

        this.myBieCards = this.capWork(summaryBieInfo.myRecentBIEs.map(element => ({
          type: 'BIE',
          title: element.den,
          link: '/profile_bie/' + element.topLevelAsbiepId,
          state: element.state,
          stateClass: 'bie-state' as const,
          meta: [{label: 'Branch', value: element.release?.releaseNum}],
          details: [
            {label: 'Business contexts', value: element.businessContextList?.map(e => e.name).join(', ')},
            {label: 'Definition', value: element.definition, placeholder: 'No definition'},
            {label: 'Version', value: element.version},
            {label: 'Remark', value: element.remark}
          ],
          updatedWhen: element.lastUpdated?.when
        })), 'bie');
      },
      error: () => {
        this.numberOfTotalBieByStates ??= [];
        this.myBieCards ??= [];
      }
    });
  }

  initSummaryUserExtensions(userToken) {
    const styleOf = (state: string) => this.stateStyle(state);
    this.ccService.getSummaryCcExtList(this.library.libraryId, this.selectedRelease.releaseId).pipe(
      takeUntil(this.loadCancel$),
      finalize(() => {
        this.extLoading = false;
        this.cdr.markForCheck();
      })
    ).subscribe({
      next: summaryCcExtInfo => {
        this.ccExtReleaseCounts = summaryCcExtInfo.ccExtCountsByReleases ?? [];
        const releaseParam = {key: 'releaseId', value: this.selectedRelease.releaseId};
        const typeParam = {key: 'types', value: 'ACC'};
        const componentTypeParam = {key: 'componentTypes', value: UserExtensionGroup.value};
        this.numberOfTotalCcExtByStates = [];
        for (const item of this.stateColorList) {
          this.numberOfTotalCcExtByStates.push({
            name: item.state,
            value: summaryCcExtInfo.numberOfTotalCcExtByStates[item.state] || 0,
            href: ['/core_component', [{key: 'states', value: item.state} , releaseParam, typeParam, componentTypeParam]],
            destinations: extDestinations(this.ccExtReleaseCounts, UserExtensionGroup.value, item.state),
            disabled: false,
            // Read when it is drawn, not when the item is made: the colours are the configuration's, which may arrive or change later.
            get style() {
              return styleOf(item.state);
            }
          });
        }

        this.loadMyExtCards(userToken);

        const numberOfCcExtsByUsersAndStatesData = [];
        this.numberOfCcExtsByUsers_usernameList = [];
        let data = {};
        let total = 0;
        for (const username of this.keys(summaryCcExtInfo.ccExtByUsersAndStates)) {
          total = 0;
          data = {username};
          for (const item of this.stateColorList) {
            data[item.state] = summaryCcExtInfo.ccExtByUsersAndStates[username][item.state] || 0;
            total += data[item.state];
          }
          data['total'] = total;
          numberOfCcExtsByUsersAndStatesData.push(data);
          this.numberOfCcExtsByUsers_usernameList.push(username);
        }

        this.numberOfCcExtsByUsersAndStates.data = numberOfCcExtsByUsersAndStatesData;
        this.numberOfCcExtsByUsers_usernameModel =
          this.keepListedUsers(this.numberOfCcExtsByUsersAndStates, this.numberOfCcExtsByUsers_usernameModel, this.numberOfCcExtsByUsers_usernameList);

        initFilter(
          this.numberOfCcExtsByUsers_usernameListFilterCtrl,
          this.numberOfCcExtsByUsers_usernameFilteredList,
          this.numberOfCcExtsByUsers_usernameList,
        );
      },
      error: () => {
        this.extCardsLoading = false;
        this.numberOfTotalCcExtByStates ??= [];
        this.myExtCards ??= [];
      }
    });
  }

  /** The latest User Extensions that the user owns, from each release that has some of them (the User Extensions are in the releases they were made for). */
  private loadMyExtCards(userToken: UserToken) {
    const releases = new Map<number, string>();
    for (const e of this.ccExtReleaseCounts) {
      if (e.ownerUsername === userToken.username) {
        releases.set(e.releaseId, e.releaseNum);
      }
    }
    if (!releases.size) {
      this.myExtCards = [];
      this.myWorkHasMore.ext = false;
      this.extCardsLoading = false;
      return;
    }
    forkJoin([...releases.keys()].map(releaseId => this.ccService.getCcListPage(new HttpParams()
      .set('libraryId', this.library.libraryId)
      .set('releaseId', releaseId)
      .set('types', 'acc')
      .set('componentTypes', UserExtensionGroup.value)
      .set('ownerLoginIdList', userToken.username)
      .set('orderBy', '-lastUpdateTimestamp')
      .set('pageIndex', 0)
      .set('pageSize', MY_WORK_FETCH_SIZE)).pipe(catchError(() => of({list: [] as CcListEntry[]}))))
    ).pipe(
      takeUntil(this.loadCancel$),
      finalize(() => {
        this.extCardsLoading = false;
        this.cdr.markForCheck();
      })
    ).subscribe(pages => {
      const updated = (card: WorkItemCard) => card.updatedWhen ? new Date(card.updatedWhen).getTime() : 0;
      this.myExtCards = this.capWork(pages.flatMap(page => page.list).map(element => ({
        type: 'User Extension',
        title: element.den,
        link: '/core_component/extension/' + element.manifestId,
        state: element.state,
        stateClass: 'cc-state' as const,
        meta: [{label: 'Release', value: element.release?.releaseNum ?? element.releaseNum}],
        details: [
          {label: 'Definition', value: element.definition?.content, placeholder: 'No definition'}
        ],
        updatedWhen: element.lastUpdated?.when
      })).sort((a, b) => updated(b) - updated(a)), 'ext');
    });
  }

  ngAfterViewInit() {
    this.numberOfCCsByUsersAndStates.filterPredicate = ((data: UserStatesItem, filter: string) => {
      return Array.from(filter.split(',')).includes(data.username);
    });

    this.numberOfBiesByUsersAndStates.filterPredicate = ((data: UserStatesItem, filter: string) => {
      return Array.from(filter.split(',')).includes(data.username);
    });

    this.numberOfCcExtsByUsersAndStates.filterPredicate = ((data: UserStatesItem, filter: string) => {
      return Array.from(filter.split(',')).includes(data.username);
    });

  }

  /** Takes the users that new rows do not have, e.g. those of another library, out of the user filter of a table. */
  private keepListedUsers(dataSource: MatTableDataSource<UserStatesItem>, model: string[], usernames: string[]): string[] {
    const listed = model.filter(username => usernames.includes(username));
    this.applyFilter(dataSource, listed);
    return listed;
  }

  applyFilter(dataSource: MatTableDataSource<UserStatesItem>, model: string[]) {
    dataSource.filter = model.join(',');
  }

  q(set: any): string {
    let params = new HttpParams();
    for (const param of set) {
      params = params.set(param.key, param.value);
    }
    return base64Encode(params.toString());
  }

  /** `q` for the Core Component list on the Working release, the release the Home page counts the CCs on. */
  ccQ(set: any): string {
    const releaseParams = this.workingRelease ?
      [{key: 'releaseId', value: this.workingRelease.releaseId}] :
      [];
    return this.q([...set, ...releaseParams]);
  }

  /** Where a recent Core Component (or Data Type) opens. */
  ccLink(element: CcListEntry): string {
    return (element.type.endsWith('DT') ? '/data_type' : '/core_component/' + element.type.toLowerCase()) + '/' + element.manifestId;
  }

  keys(obj) {
    return (obj) ? Object.keys(obj) : [];
  }
}
