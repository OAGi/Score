import { DatePipe, DecimalPipe, NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, Input, OnChanges, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSortModule, Sort } from '@angular/material/sort';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatOption } from '@angular/material/core';
import { MatSelect, MatSelectTrigger } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { faList, faUser } from '@fortawesome/free-solid-svg-icons';
import { Observable, of, ReplaySubject, Subject } from 'rxjs';
import { catchError, map, switchMap } from 'rxjs/operators';
import {
  GithubIntegrationService, GithubStatus, LibraryIssue, LibraryIssuesRequest, LibraryMilestone
} from '../../../cc-management/domain/github-integration.service';
import { PageResponse } from '../../basis';
import {
  compactIssue, componentLink, defaultMilestone, issueLabel, searchMilestones, sortMilestones
} from './github-issues';
import { RecordCompactRowComponent } from '../../../common/record-compact-row/record-compact-row.component';
import { memoizeRow } from '../../../common/record-compact-row/memoize-row';
import { ScorePaginator } from '../../../common/score-paginator/score-paginator.component';
import {
  ScoreTableColumnResizeDirective
} from '../../../common/score-table-column-resize/score-table-column-resize.directive';

const SAVED_MILESTONE_KEY = 'score.homepage.githubIssues.milestone.';
/** The width (px) up to which a row is one block instead of the columns: that of the tables of the list pages. */
const COMPACT_BELOW = 1024;

/**
 * The GitHub Issues of the Home page: the issues linked to the library's components, by milestone. It is
 * shown while the integration is enabled, with or without linked issues; no user needs a GitHub
 * connection to see it. It reads the milestones of the library, and then only the page of issues that the
 * chosen milestone, state, scope, sort and paginator ask for.
 */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [RouterLink, MatButtonToggleModule, MatProgressSpinnerModule, MatSortModule, MatTableModule, MatTooltipModule, FaIconComponent,
    ScorePaginator, ScoreTableColumnResizeDirective, DatePipe, DecimalPipe, ReactiveFormsModule, MatSelect, MatSelectTrigger,
    MatOption, MatSelectSearchComponent, RecordCompactRowComponent, NgTemplateOutlet],
  selector: 'score-github-issues',
  // The toggle looks like the Chart/Table toggle of the Overview panels, so it shares that stylesheet.
  styleUrls: ['../../../common/state-dashboard/view-toggle.component.css', './github-issues.component.css'],
  templateUrl: './github-issues.component.html'
})
export class GithubIssuesComponent implements OnInit, OnChanges {
  private service = inject(GithubIntegrationService);
  private destroyRef = inject(DestroyRef);
  private host = inject<ElementRef<HTMLElement>>(ElementRef);

  @Input() libraryId!: number;
  @Input() username = '';
  @Input() stateStyle: (state: string) => { bg_color: string, text_color: string };

  enabled = false;
  loading = true;
  /** The issues could not be read, which is not the same as there being none. */
  failed = false;
  milestones: LibraryMilestone[] = [];
  selected?: LibraryMilestone;
  scope: 'all' | 'mine' = 'all';
  readonly pageSizeOptions = [10, 25, 50];
  pageSize = this.pageSizeOptions[0];
  pageIndex = 0;
  readonly columns = ['issue', 'assignees', 'components', 'linkedAt'];
  /** Which issues are listed: the open ones or the closed ones, as on GitHub. */
  state: 'open' | 'closed' = 'open';
  readonly states = [{ value: 'open', label: 'Open' }, { value: 'closed', label: 'Closed' }] as const;
  /** The sort of the table, as its header shows it: the latest link first until another is chosen. */
  sort: Sort = { active: 'linkedAt', direction: 'desc' };
  /** The issues of the current page. The last ones stay while the next are read, so the table is not rebuilt. */
  rows: LibraryIssue[] = [];
  /** The count of the issues over all the pages. */
  length = 0;
  pageLoading = false;
  pageFailed = false;

  componentLink = componentLink;
  issueLabel = issueLabel;
  readonly compactRecord = memoizeRow(compactIssue);
  /** The width of the component, which the table fills; 0 until it is measured. */
  readonly width = signal(0);
  readonly compact = computed(() => this.width() > 0 && this.width() <= COMPACT_BELOW);
  readonly milestoneSearch = new FormControl('', { nonNullable: true });
  readonly mineIcon = faUser;
  readonly allIcon = faList;

  private libraryIds = new ReplaySubject<number>(1);
  /** What to read for the table; `null` drops a read that is under way. */
  private pageRequests = new Subject<LibraryIssuesRequest | null>();

  /** Whether the milestones or a page of issues are being read. */
  get busy(): boolean {
    return this.loading || this.pageLoading;
  }

  /** The columns of the table: in a narrow one, one column holds the whole row. */
  get displayedColumns(): readonly string[] {
    return this.compact() ? ['compact'] : this.columns;
  }

  ngOnInit(): void {
    if (typeof ResizeObserver !== 'undefined') {
      const observer = new ResizeObserver(() => this.width.set(this.host.nativeElement.clientWidth));
      observer.observe(this.host.nativeElement);
      this.destroyRef.onDestroy(() => observer.disconnect());
    }
    // Only the latest request is answered, so a slow one cannot overwrite a newer choice.
    this.pageRequests.pipe(
      switchMap(request => request ? this.readPage(request) : of(undefined)),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(page => {
      if (page === undefined) {
        return;
      }
      this.pageLoading = false;
      this.pageFailed = page === null;
      this.rows = page?.list || [];
      if (page) {
        this.length = page.length;
        // The page is gone when links were removed since the milestones were read.
        if (!this.rows.length && this.pageIndex > 0 && this.length > 0) {
          this.showPage(Math.ceil(this.length / this.pageSize) - 1);
        }
      }
    });
    this.service.getStatus().pipe(
      catchError(() => of<GithubStatus>({ enabled: false, connected: false })),
      switchMap(status => {
        this.enabled = !!status.enabled;
        if (!this.enabled) {
          return of<LibraryMilestone[]>([]);
        }
        // Only the latest library is answered, so a slow one cannot overwrite a newer choice.
        return this.libraryIds.pipe(switchMap(libraryId => this.service.getLibraryMilestones(libraryId).pipe(
          catchError(() => {
            this.failed = true;
            return of<LibraryMilestone[]>([]);
          }))));
      }),
      map(sortMilestones),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe(milestones => {
      this.loading = false;
      this.milestones = milestones;
      this.selected = defaultMilestone(milestones, localStorage.getItem(SAVED_MILESTONE_KEY + this.username));
      this.showPage(0);
    });
  }

  ngOnChanges(): void {
    if (this.libraryId) {
      this.loading = true;
      this.failed = false;
      this.milestones = [];
      this.selected = undefined;
      this.rows = [];
      this.length = 0;
      this.pageLoading = false;
      this.pageRequests.next(null);
      this.libraryIds.next(this.libraryId);
    }
  }

  /** The issues of the chosen scope in one state: what a state button counts. */
  countIn(state: 'open' | 'closed'): number {
    if (!this.selected) {
      return 0;
    }
    const { openCount, closedCount, myOpenCount, myClosedCount } = this.selected;
    if (this.scope === 'mine') {
      return state === 'open' ? myOpenCount : myClosedCount;
    }
    return state === 'open' ? openCount : closedCount;
  }

  get allCount(): number {
    return this.selected ? this.selected.openCount + this.selected.closedCount : 0;
  }

  get myCount(): number {
    return this.selected ? this.selected.myOpenCount + this.selected.myClosedCount : 0;
  }

  onPage(event: PageEvent): void {
    this.pageSize = event.pageSize;
    this.showPage(event.pageIndex);
  }

  onSortChange(sort: Sort): void {
    this.sort = sort;
    this.showPage(0);
  }

  onStateChange(state: 'open' | 'closed'): void {
    this.state = state;
    this.showPage(0);
  }

  onScopeChange(scope: 'all' | 'mine'): void {
    this.scope = scope;
    this.showPage(0);
  }

  /** The milestones that the search of the select leaves. */
  get foundMilestones(): LibraryMilestone[] {
    return searchMilestones(this.milestones, this.milestoneSearch.value);
  }

  /** A closed select has no search left. The search field of the library takes no name, so it gets one here. */
  onMilestoneSelectOpened(opened: boolean): void {
    if (!opened) {
      this.milestoneSearch.setValue('');
      return;
    }
    setTimeout(() => document.querySelectorAll('.github-issues-milestone-panel input')
      .forEach((input, index) => input.setAttribute('name', 'github-issues-milestone-search-' + index)));
  }

  onMilestoneChange(title: string): void {
    this.selected = this.milestones.find(m => m.title === title);
    this.showPage(0);
    if (this.selected) {
      localStorage.setItem(SAVED_MILESTONE_KEY + this.username, title);
    }
  }

  private showPage(pageIndex: number): void {
    this.pageIndex = pageIndex;
    this.length = this.countIn(this.state);
    this.pageFailed = false;
    // The counts of the milestone tell that there is nothing to read.
    this.pageLoading = this.length > 0;
    if (!this.pageLoading) {
      this.rows = [];
      this.pageRequests.next(null);
      return;
    }
    this.pageRequests.next({
      libraryId: this.libraryId, milestone: this.selected.title, state: this.state, mine: this.scope === 'mine',
      sortActive: this.sort.active, sortDirection: this.sort.direction, pageIndex, pageSize: this.pageSize
    });
  }

  /** A page that could not be read is `null`. */
  private readPage(request: LibraryIssuesRequest): Observable<PageResponse<LibraryIssue> | null> {
    return this.service.getLibraryIssues(request).pipe(catchError(() => of(null)));
  }
}
