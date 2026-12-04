import { ChangeDetectionStrategy, Component, HostListener, inject, OnDestroy, OnInit, ViewChild, viewChild } from '@angular/core';
import { Location, AsyncPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { MatSidenav } from '@angular/material/sidenav';
import { SidenavPageComponent } from '../../common/sidenav-page/sidenav-page.component';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { AuthService } from '../../authentication/auth.service';
import { CodeListService } from '../domain/code-list.service';
import { GithubIntegrationService, GithubStatus } from '../../cc-management/domain/github-integration.service';
import {
  StateChangeDialogComponent,
  StateChangeDialogResult,
  usesStateChangeDialog
} from '../../cc-management/state-change-dialog/state-change-dialog.component';
import {
  CANCEL_REVISION_TO_STATE,
  cancelRevisionContent,
  cancelRevisionHeader
} from '../../cc-management/state-change-dialog/cancel-revision-dialog';
import { CodeListDetails, CodeListValue, CodeListValueDetails } from '../domain/code-list';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { CodeListValueDialogComponent } from '../code-list-value-dialog/code-list-value-dialog.component';
import { SelectionModel } from '@angular/cdk/collections';
import { CODE_LIST_VALUE_SEARCH, CODE_LIST_VALUE_TABLE } from '../domain/code-list-value.table';
import { createTableColumns, ScoreTableViewComponent } from '../../common/score-table';
import { searchRows, searchedInMemoryLoad } from '../../common/list-search/searched-in-memory-load';
import { SpellingCorrectionService } from '../../common/list-search/spelling-correction';
import { catchError, finalize, switchMap, take } from 'rxjs/operators';
import { v4 as uuid } from 'uuid';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { forkJoin, Observable, of, ReplaySubject, Subscription } from 'rxjs';
import { hashCode, initFilter, saveBranch, HighlightSearch } from '../../common/utility';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { NamespaceSummary } from '../../namespace-management/domain/namespace';
import { NamespaceService } from '../../namespace-management/domain/namespace.service';
import { CodeListCommentControl } from './code-list-comment-component';
import { RxStompService } from '../../common/score-rx-stomp';
import { Message } from '@stomp/stompjs';
import { AgencyIdListService } from '../../agency-id-list-management/domain/agency-id-list.service';
import { AgencyIdListSummary, AgencyIdListValueSummary } from '../../agency-id-list-management/domain/agency-id-list';
import { Title } from '@angular/platform-browser';
import { setAppTitleIfPresent } from '../../common/app-title.strategy';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { MatIconButton, MatButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatTooltip } from '@angular/material/tooltip';
import { MatInput } from '@angular/material/input';
import { MatCheckbox } from '@angular/material/checkbox';
import { ScoreMatSelectComponent } from '../../common/score-mat-select/score-mat-select.component';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { MatSelect } from '@angular/material/select';
import { GithubIssueBoxComponent } from '../../cc-management/github-issue-box/github-issue-box.component';
import { MatToolbar } from '@angular/material/toolbar';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { CodeListListComponent } from '../code-list-list/code-list-list.component';
import { receiveCommentEvent } from '../../cc-management/domain/receive-comment-event';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [SidenavPageComponent, MatIconButton, MatIcon, MatButton, MatCard, MatCardContent, MatFormField, MatTooltip, MatLabel, MatInput, FormsModule, MatCheckbox, ScoreMatSelectComponent, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatSelect, GithubIssueBoxComponent, MatToolbar, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, ScoreCompactDefDirective, RecordCompactRowComponent, AsyncPipe, HighlightSearch],
  selector: 'score-code-list-detail',
  styleUrl: './code-list-detail.component.css',
  templateUrl: './code-list-detail.component.html'
})
export class CodeListDetailComponent implements OnInit, OnDestroy {
  private service = inject(CodeListService);
  protected githubService = inject(GithubIntegrationService);
  private agencyIdListService = inject(AgencyIdListService);
  private namespaceService = inject(NamespaceService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private auth = inject(AuthService);
  private confirmDialogService = inject(ConfirmDialogService);
  private stompService = inject(RxStompService);
  private titleService = inject(Title);

  title = 'Edit Code List';

  allAgencyIdListValues: AgencyIdListValueSummary[];

  agencyIdLists: AgencyIdListSummary[];
  agencyIdListValues: AgencyIdListValueSummary[];

  namespaces: NamespaceSummary[] = [];
  isUpdating: boolean;

  namespaceListFilterCtrl: FormControl = new FormControl();
  filteredNamespaceList: ReplaySubject<NamespaceSummary[]> = new ReplaySubject<NamespaceSummary[]>(1);

  agencyListFilterCtrl: FormControl = new FormControl();
  filteredAgencyLists: ReplaySubject<AgencyIdListSummary[]> = new ReplaySubject<AgencyIdListSummary[]>(1);

  agencyListValueFilterCtrl: FormControl = new FormControl();
  filteredAgencyListValues: ReplaySubject<AgencyIdListValueSummary[]> = new ReplaySubject<AgencyIdListValueSummary[]>(1);

  manifestId: number;

  codeList: CodeListDetails;
  agencyIdList: AgencyIdListSummary;
  prevCodeList: CodeListDetails;
  hashCode;

  /** What the compact row shows of a value: made once for a row. Clicking it opens the value, as the row of the columns does. */
  readonly compactRecord = memoizeRow((value: CodeListValueDetails): CompactRecord => ({
    badges: value.deprecated ? [{ text: 'Deprecated', kind: 'state', cssClass: 'cl-state', state: 'Deprecated' }] : [],
    title: value.value,
    titleLabel: 'Value',
    subtitle: value.meaning,
    subtitleLabel: value.meaning ? 'Meaning' : undefined,
    meta: [
      ...(value.definition?.content ? [{ label: 'Definition', value: value.definition.content, priority: 2 as const }] : []),
      ...(value.definition?.source ? [{ label: 'Source', value: value.definition.source, priority: 4 as const }] : [])
    ]
  }));

  readonly columns = createTableColumns(CODE_LIST_VALUE_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<CodeListValueDetails>>(ScoreTableViewComponent);
  /** The guids of the selected values. */
  selection = new SelectionModel<string>(true, []);

  /** The values that the table lists. */
  values: CodeListValueDetails[] = [];
  readonly load = searchedInMemoryLoad(CODE_LIST_VALUE_TABLE, (): CodeListValueDetails[] => this.values, {
    definition: row => row.definition?.content,
    definitionSource: row => row.definition?.source
  },
    CODE_LIST_VALUE_SEARCH, inject(SpellingCorrectionService));
  /** What the header checkbox selects: the values that the search finds, not the ones that it hides. */
  readonly allRows = () => searchRows(this.view().shownSearchTerm(), this.values, CODE_LIST_VALUE_SEARCH);
  readonly rowKey = (row: CodeListValueDetails) => row.guid;
  readonly rowSelectable = (row: CodeListValueDetails) => this.isAvailable(row) && !this.isRevisionValue(row as any);
  @ViewChild(SidenavPageComponent, { static: true }) sidenavPage: SidenavPageComponent;

  get sidenav(): MatSidenav {
    return this.sidenavPage.sidenav;
  }

  commentControl: CodeListCommentControl;

  /** The WebSocket topic of the component shown; replaced when another one is loaded and dropped when the page is left. */
  private eventSubscription: Subscription;

  ngOnDestroy() {
    this.eventSubscription?.unsubscribe();
  }

  ngOnInit() {
    this.commentControl = new CodeListCommentControl(this.sidenav, this.service);
    this.isUpdating = true;

    this.agencyListFilterCtrl.valueChanges
      .subscribe(() => {
        this.filterAgencyList();
      });
    this.agencyListValueFilterCtrl.valueChanges
      .subscribe(() => {
        this.filterAgencyListValue();
      });

    this.codeList = new CodeListDetails();

    // load a code list by given manifest id
    this.route.paramMap.pipe(
      switchMap((params: ParamMap) => {
        this.manifestId = Number(params.get('manifestId'));
        this.subscribeEvent();
        return forkJoin([
          this.service.getCodeListDetails(this.manifestId)
        ]);
      })).subscribe(([codeList]) => {
      /** Save again as Release info may have changed via Uplifting or other routes. */
      saveBranch(this.auth.getUserToken(), 'CC', codeList.release.releaseId);

      this.namespaceService.getNamespaceSummaries(codeList.library.libraryId).subscribe(namespaces => {
        this.namespaces = namespaces;
        initFilter(this.namespaceListFilterCtrl, this.filteredNamespaceList,
            this.getSelectableNamespaces(), (e) => e.uri);
      });

      this.agencyIdListService.getAgencyIdListSummaries(
        codeList.release.releaseId).subscribe(resp => {
        this.agencyIdLists = resp;
        this.allAgencyIdListValues = resp.flatMap(item => item.valueList);

        this.filteredAgencyLists.next(this.agencyIdLists.slice());

        this.init(codeList);
      }, _ => {
        this.isUpdating = false;
      });
    }, err => {
      this.isUpdating = false;
      let errorMessage;
      if (err.status === 403) {
        errorMessage = 'You do not have access permission.';
      } else if (err.status === 404) {
        errorMessage = 'The requested code list is unavailable.';
      } else {
        errorMessage = 'Something\'s wrong.';
      }
      this.snackBar.open(errorMessage, '', {
        duration: 3000
      });
      this.router.navigateByUrl('/code_list');
      return;
    });

  }

  getSelectableNamespaces(namespaceId?: number): NamespaceSummary[] {
    return this.namespaces.filter(e => {
      if (!!namespaceId && e.namespaceId === namespaceId) {
        return true;
      }
      return (this.userRoles.includes('developer')) ? e.standard : !e.standard;
    });
  }

  get userRoles(): string[] {
    const userToken = this.auth.getUserToken();
    return userToken.roles;
  }

  init(codeList: CodeListDetails) {
    if (!!codeList && codeList.log.revisionNum > 1) {
      this.service.getPrevCodeListDetails(codeList.codeListManifestId).subscribe(prev => {
        this.prevCodeList = prev;
        this._doInit(codeList);
      }, err => {
        if (err.status === 404) {
          // ignore
        } else {
          throw err;
        }
        this._doInit(codeList);
      });
    } else {
      this._doInit(codeList);
    }
  }

  _doInit(codeList: CodeListDetails) {
    this.hashCode = hashCode(codeList);
    this.agencyIdList = undefined;
    if (!!codeList.agencyIdListValue) {
      // Only the stored value itself identifies the Agency ID List. Value names are not unique across lists, so a
      // value that is not offered (its list is deleted) must not be matched with another list's value by its name.
      const matchedAgencyIdLists = this.allAgencyIdListValues.filter(e => e.agencyIdListValueManifestId === codeList.agencyIdListValue.agencyIdListValueManifestId);

      if (matchedAgencyIdLists.length > 0) {
        const matchedAgencyIdListManifestId = matchedAgencyIdLists[0].agencyIdListManifestId;
        this.agencyIdList = this.agencyIdLists.filter(e => e.agencyIdListManifestId === matchedAgencyIdListManifestId)[0];
      }
    }
    this.codeList = codeList;
    // Only what the user changes resets the Agency ID List Value. A value of an Agency ID List that is not selectable,
    // such as a deleted one, stays as it is, so that the page is not changed by being opened and a save does not drop it.
    this.filteredAgencyListValues.next(this.currentAgencyIdListValues.slice());
    setAppTitleIfPresent(this.titleService, codeList.name, 'Code List');

    this._updateDataSource(this.codeList.valueList);

    this.isUpdating = false;
  }

  get currentAgencyIdListValues(): AgencyIdListValueSummary[] {
    let agencyIdListValues;
    if (!!this.agencyIdList) {
      agencyIdListValues = this.allAgencyIdListValues.filter(
        e => e.agencyIdListManifestId === this.agencyIdList.agencyIdListManifestId);
    } else {
      agencyIdListValues = [];
    }
    return agencyIdListValues;
  }

  /**
   * The Code List refers to a value of an Agency ID List that the page cannot offer, because the list is deleted or is
   * not available in the release. The reference is kept and shown as it was stored, until the user chooses another
   * Agency ID List or clears it.
   */
  get hasUnavailableAgencyIdListValue(): boolean {
    return !this.agencyIdList && !!this.codeList?.agencyIdListValue?.agencyIdListValueManifestId;
  }

  clearUnavailableAgencyIdListValue() {
    this.codeList.agencyIdListValue = new AgencyIdListValueSummary();
  }

  onAgencyIdListChange() {
    const selectedValueId = this.codeList?.agencyIdListValue?.agencyIdListValueManifestId;
    const isValueInSelectedList = selectedValueId != null &&
      this.currentAgencyIdListValues.some(value => value.agencyIdListValueManifestId === selectedValueId);
    if (!isValueInSelectedList && this.codeList) {
      this.codeList.agencyIdListValue = new AgencyIdListValueSummary();
    }
    this.filteredAgencyListValues.next(this.currentAgencyIdListValues.slice());
  }

  filterAgencyList() {
    let search = this.agencyListFilterCtrl.value;
    if (!search) {
      this.filteredAgencyLists.next(this.agencyIdLists.slice());
      return;
    } else {
      search = search.toLowerCase();
    }
    this.filteredAgencyLists.next(
      this.agencyIdLists.filter(agencyList => agencyList.name.toLowerCase().indexOf(search) > -1)
    );
  }

  filterAgencyListValue() {
    let search = this.agencyListValueFilterCtrl.value;
    if (!search) {
      this.filteredAgencyListValues.next(this.currentAgencyIdListValues.slice());
      return;
    } else {
      search = search.toLowerCase();
    }
    this.filteredAgencyListValues.next(
      this.currentAgencyIdListValues.filter(agencyIdListValue =>
        (agencyIdListValue.name.toLowerCase() + ' (' + agencyIdListValue.value.toLowerCase() + ')').indexOf(search) > -1)
    );
  }

  color(codeListValue: CodeListValue): string {
    return 'blue';
  }

  get isChanged(): boolean {
    return this.hashCode !== hashCode(this.codeList);
  }

  isDisabled(codeList: CodeListDetails) {
    const selectedAgencyIdListValueId = codeList.agencyIdListValue?.agencyIdListValueManifestId;
    // Without a selected Agency ID List, a value that is still set is a stored reference that cannot be selected.
    const isAgencyIdListSelectionValid = this.agencyIdList ?
      !!selectedAgencyIdListValueId && this.currentAgencyIdListValues.some(
        value => value.agencyIdListValueManifestId === selectedAgencyIdListValueId) : true;
    return (this.isUpdating) ||
      !codeList.name?.trim() ||
      !codeList.listId?.trim() ||
      !isAgencyIdListSelectionValid ||
      !codeList.versionId?.trim();
  }

  openDialog(codeListValue?: CodeListValueDetails) {
    const dialogConfig = new MatDialogConfig();

    dialogConfig.data = {};
    dialogConfig.data.codeListValue = new CodeListValueDetails();
    // Default indicator values
    dialogConfig.data.codeListValue.used = true;
    dialogConfig.data.codeListValue.extension = true;
    dialogConfig.data.isEditable = this.isEditable();

    if (codeListValue) { // deep copy
      const copiedCLV = JSON.parse(JSON.stringify(codeListValue));
      if (this.hasRevision) {
        const lastRevisionValue = this.prevCodeList.valueList.find(
          e => e.guid === codeListValue.guid);
        dialogConfig.data.lastRevisionValue = lastRevisionValue;
      }
      dialogConfig.data.codeListValue = copiedCLV;
    }

    const isAddAction: boolean = (codeListValue === undefined);

    this.isUpdating = true;
    const dialogRef = this.dialog.open(CodeListValueDialogComponent, dialogConfig);
    dialogRef.afterClosed().pipe(finalize(() => {
      this.isUpdating = false;
    })).subscribe(result => {
      if (!result) {
        return;
      }

      // The backend saves the trimmed Code, so compare and keep the trimmed one.
      if (typeof result.value === 'string') {
        result.value = result.value.trim();
      }

      const data = this.values;
      if (isAddAction) {
        for (const value of data) {
          if (value.value === result.value) {
            this.snackBar.open(result.value + ' already exist', '', {
              duration: 3000,
            });

            return;
          }
        }

        result.guid = uuid();
        data.push(result);

        this._updateDataSource(data);
      } else {
        for (const value of data) {
          if (value.guid !== result.guid && value.value === result.value) {
            this.snackBar.open(result.value + ' already exist', '', {
              duration: 3000,
            });
            return;
          }
        }

        this._updateDataSource(data.map(row => {
          if (row.guid === result.guid) {
            return result;
          } else {
            return row;
          }
        }));
      }
    });
  }

  _updateDataSource(data: CodeListValueDetails[]) {
    this.values = data;
    this.codeList.valueList = data;
    this.view()?.reload();
  }

  isAvailable(codeListValue: CodeListValueDetails) {
    return this.codeList.state === 'WIP';
  }

  removeCodeListValues() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Remove Code List Value?';
    dialogConfig.data.content = ['Are you sure you want to remove the code list value?'];
    dialogConfig.data.action = 'Remove';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          const newData = [];
          this.values.forEach(row => {
            if (!this.selection.isSelected(row.guid)) {
              newData.push(row);
            }
          });
          this.selection.clear();

          this._updateDataSource(newData);
        }
      });
  }

  back() {
    this.location.back();
  }

  derive() {
    this.isUpdating = true;
    this.service.create(this.codeList.release.releaseId, this.codeList.codeListManifestId)
      .pipe(finalize(() => {this.isUpdating = false; }))
      .subscribe(resp => {
        this.router.navigate(['/code_list/' + resp.codeListManifestId]);
      });
  }

  checkUniqueness(codeList: CodeListDetails): Observable<boolean> {
    return this.service.checkUniqueness(codeList);
  }

  checkNameUniqueness(codeList: CodeListDetails): Observable<boolean> {
    return this.service.checkNameUniqueness(codeList);
  }

  _update() {
    this.isUpdating = true;
    forkJoin([
      this.checkUniqueness(this.codeList),
      this.checkNameUniqueness(this.codeList)
    ]).subscribe(([isViolateUniqueness, isViolateNameUniqueness]) => {
      if (isViolateUniqueness) {
        this.isUpdating = false;
        this.alertInvalidParameters();
      } else if (isViolateNameUniqueness) {
        this.isUpdating = false;
        this.alertDuplicatedProperties();
      } else {
        this.doUpdate();
      }
    }, _ => {
      this.isUpdating = false;
    });
  }

  @HostListener('document:keydown', ['$event'])
  handleKeyboardEvent($event: KeyboardEvent) {
    const charCode = $event.key?.toLowerCase();

    // Handle 'Ctrl/Command+S'
    const metaOrCtrlKeyPressed = $event.metaKey || $event.ctrlKey;
    if (metaOrCtrlKeyPressed && charCode === 's') {
      $event.preventDefault();
      $event.stopPropagation();

      this.update();
    }
  }

  get updateDisabled(): boolean {
    return (this.state !== 'WIP' || this.access !== 'CanEdit') || this.isUpdating || !this.isChanged;
  }

  update() {
    if (this.updateDisabled) {
      return;
    }

    if (!this.codeList.name?.trim()) {
      this.snackBar.open('Name is required', '', {
        duration: 3000,
      });
      return;
    }
    if (!this.codeList.listId?.trim()) {
      this.snackBar.open('List ID is required', '', {
        duration: 3000,
      });
      return;
    }
    const selectedAgencyIdListValueId = this.codeList.agencyIdListValue?.agencyIdListValueManifestId;
    if (this.agencyIdList && (!selectedAgencyIdListValueId ||
        !this.currentAgencyIdListValues.some(value => value.agencyIdListValueManifestId === selectedAgencyIdListValueId))) {
      this.snackBar.open('Select an Agency ID List Value from the selected Agency ID List', '', {
        duration: 3000,
      });
      return;
    }
    if (!this.codeList.versionId?.trim()) {
      this.snackBar.open('Version is required', '', {
        duration: 3000,
      });
      return;
    }
    if (!this.codeList.namespace || !this.codeList.namespace.namespaceId) {
      this.snackBar.open('Namespace is required', '', {
        duration: 3000,
      });
      return;
    }

    if (!this.codeList.definition || !this.codeList.definition.content) {
      const dialogConfig = this.confirmDialogService.newConfig();
      dialogConfig.data.header = 'Empty Definition';
      dialogConfig.data.content = [
        'Are you sure you want to update this without definitions?'
      ];
      dialogConfig.data.action = 'Update Anyway';

      this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(result => {
        if (result) {
          this._update();
        }
      });
    } else {
      this._update();
    }
  }

  doUpdate() {
    this.isUpdating = true;

    this.service.update(this.codeList).pipe(finalize(() => {
      this.isUpdating = false;
    })).subscribe(_ => {
      this.service.getCodeListDetails(this.codeList.codeListManifestId).subscribe(codeList => {
        this.init(codeList);
        this.snackBar.open('Updated', '', {
          duration: 3000,
        });
      });
    });
  }

  alertInvalidParameters() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Invalid parameters';
    dialogConfig.data.content = [
      'Another code list with the triplet (ListID, AgencyID, Version) already exist!'
    ];

    this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(_ => {});
  }

  alertDuplicatedProperties() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Duplicated Properties';
    dialogConfig.data.content = [
      'Another code list with the same name already exists.',
      'Are you sure you want to update the code list?'
    ];
    dialogConfig.data.action = 'Update anyway';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.doUpdate();
        }
      });
  }

  updateState(state: string) {
    if (!state) {
      return;
    }

    const isDelete = state === 'Deleted';
    const isRestore = this.state === 'Deleted' && state === 'WIP';
    if (!isDelete && !isRestore && !this.codeList.namespace?.namespaceId) {
      this.snackBar.open('Namespace is required', '', { duration: 3000 });
      return;
    }

    const header = 'Update state to \'' + state + '\'?';
    const content = ['Are you sure you want to update the state to \'' + state + '\'?'];
    if (state === 'Published' || state === 'Production') {
      content.push(...['Once in the ' + state + ' state it can no longer be changed or discarded.', ]);
    }
    const action = (state === 'Published' || state === 'Production') ? 'Update anyway' : 'Update';

    // When the GitHub integration is enabled and the transition is Draft -> Candidate or
    // Candidate -> WIP, a dedicated dialog shows the linked GitHub issues (and pre-fills
    // the GitHub status post for the user to edit); otherwise the generic confirm dialog runs unchanged
    // (issue #1533).
    this.githubService.getStatus()
      .pipe(take(1), catchError(() => of({ enabled: false, connected: false } as GithubStatus)))
      .subscribe(status => {
        if (status.enabled && usesStateChangeDialog(this.codeList.state, state)) {
          const target = {
            ccType: 'code_list',
            manifestId: this.codeList.codeListManifestId,
            name: this.codeList.name,
            state: this.codeList.state
          };
          this.dialog.open(StateChangeDialogComponent, {
            data: { header, content, actionLabel: action, toState: state, targets: [target] },
            autoFocus: false
          }).afterClosed().subscribe((result: StateChangeDialogResult | undefined) => {
            if (!result || !result.confirmed) {
              return;
            }
            this._doUpdateState(state, result.comments[target.ccType + ':' + target.manifestId], result.fieldOptionOverrides[target.ccType + ':' + target.manifestId]);
          });
        } else {
          const dialogConfig = this.confirmDialogService.newConfig();
          dialogConfig.data.header = header;
          dialogConfig.data.content = content;
          dialogConfig.data.action = action;

          this.confirmDialogService.open(dialogConfig).afterClosed()
            .subscribe(result => {
              if (result) {
                this._doUpdateState(state);
              }
            });
        }
      });
  }

  private _doUpdateState(state: string, comment?: string, projectFieldOptionOverride?: string) {
    this.isUpdating = true;

    this.service.updateState(this.codeList, state, comment, projectFieldOptionOverride).pipe(finalize(() => {
      this.isUpdating = false;
    })).subscribe(_ => {
      forkJoin([
        this.service.getCodeListDetails(this.manifestId)
      ]).subscribe(([codeList]) => {
        this.init(codeList);
        this.snackBar.open('Updated', '', {
          duration: 3000,
        });
      });
    }, error => {
      this.openStateUpdateErrorDialog(error);
    });
  }

  /**
   * Normalizes backend state-update errors into the confirm-dialog content
   * model so long validation messages are easier to read.
   */
  private openStateUpdateErrorDialog(error: HttpErrorResponse): void {
    const errorMessage = error?.headers?.get('x-error-message') || error?.message || 'Failed to update code list state';
    const lines = errorMessage.split('\n').map(line => line.trim()).filter(line => line.length > 0);
    let header = lines[0] || 'Failed to update code list state';
    let detailLines = lines.slice(1);

    if (detailLines.length === 0) {
      const flattenedMessage = errorMessage.replace(/\s+/g, ' ').trim();
      const flattenedHeader = 'Failed to update code list state';
      if (flattenedMessage.startsWith(flattenedHeader + ' ')) {
        header = flattenedHeader;
        detailLines = [flattenedMessage.substring(flattenedHeader.length + 1).trim()]
          .filter(line => line.length > 0);
      }
    }

    const parsedCodeListStateError = this.parseCodeListStateError(detailLines);
    if (parsedCodeListStateError) {
      detailLines = [
        ...parsedCodeListStateError.content,
        ...parsedCodeListStateError.list.map(item => `- ${item}`)
      ];
    } else {
      detailLines = detailLines.map(line => this.formatStateUpdateErrorLine(line));
    }

    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = header;
    dialogConfig.data.content = detailLines.filter(line => !line.startsWith('- '));
    dialogConfig.data.list = detailLines
      .filter(line => line.startsWith('- '))
      .map(line => line.substring(2));
    dialogConfig.data.action = undefined;
    this.confirmDialogService.open(dialogConfig);
  }

  /**
   * Reconstructs the special multi-line "related BIEs" validation message when
   * it arrives flattened through the HTTP error header.
   */
  private parseCodeListStateError(detailLines: string[]): { content: string[]; list: string[] } | undefined {
    const flattened = (detailLines || []).join(' ').replace(/\s+/g, ' ').trim();
    if (!flattened) {
      return undefined;
    }

    const summaryMatch = flattened.match(
      /^(.*?) cannot move to ([^ ]+) because (the following related BIEs.+?):\s*(.*)$/);
    if (!summaryMatch) {
      return undefined;
    }

    const listPart = (summaryMatch[4] || '').trim();
    const list = listPart.length > 0
      ? Array.from(
        listPart.matchAll(/-\s+(.+?(?:\([^)]+\))(?:\s+\([^)]+\))?)\s+-\s+([^ ]+)\s+state(?=\s+-\s+.+?(?:\([^)]+\))(?:\s+\([^)]+\))?\s+-\s+[^ ]+\s+state|$)/g),
        match => `${match[1].trim()} - ${match[2]} state`
      )
      : [];

    return {
      content: [
        `${summaryMatch[1]} cannot move to ${summaryMatch[2]} because ${summaryMatch[3]}:`
      ],
      list
    };
  }

  /**
   * Applies lighter-weight client-side rewrites to generic state-update error
   * lines that do not match the special related-BIE format.
   */
  private formatStateUpdateErrorLine(line: string): string {
    if (!line) {
      return line;
    }

    const incompatibleBieSummaryMatch = line.match(
      /^(.+?) cannot move to ([^ ]+) because (the following related BIEs.+):?$/);
    if (incompatibleBieSummaryMatch) {
      return `${incompatibleBieSummaryMatch[1]} cannot move to ${incompatibleBieSummaryMatch[2]} because ${incompatibleBieSummaryMatch[3]}.`;
    }

    const bieListItemMatch = line.match(/^-\s+(.+?)\s+\([^)]+\)\s+-\s+([^ ]+)\s+state$/);
    if (bieListItemMatch) {
      return `- ${bieListItemMatch[1]} (${bieListItemMatch[2]})`;
    }

    return line;
  }

  makeNewRevision() {
    const isDeveloper = this.userRoles.includes('developer');
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = (isDeveloper) ? 'Revise this code list?' : 'Amend this code list?';
    dialogConfig.data.content = [(isDeveloper) ? 'Are you sure you want to revise this code list?' : 'Are you sure you want to amend this code list?'];
    dialogConfig.data.action = (isDeveloper) ? 'Revise' : 'Amend';

    this.confirmDialogService.open(dialogConfig).afterClosed()

      .subscribe(result => {
        if (result) {
          this.isUpdating = true;
          this.service.makeNewRevision(this.codeList).pipe(finalize(() => {
            this.isUpdating = false;
          })).subscribe(_ => {
            forkJoin([
              this.service.getCodeListDetails(this.manifestId)
            ]).subscribe(([codeList]) => {
              this.init(codeList);
              this.snackBar.open((isDeveloper) ? 'Revised' : 'Amended', '', {
                duration: 3000,
              });
            });
          });
        }
      });
  }

  delete() {
    this.openDialogCodeListDelete();
  }

  restore() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Restore this code list?';
    dialogConfig.data.content = ['Are you sure you want to restore this code list?'];
    dialogConfig.data.action = 'Restore';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (!result) {
          return;
        }
        this.isUpdating = true;
        const state = 'WIP';
        this.service.restore(this.codeList.codeListManifestId).pipe(finalize(() => {
          this.isUpdating = false;
        })).subscribe(_ => {
          this.service.getCodeListDetails(this.codeList.codeListManifestId).subscribe(resp => {
            this.init(resp);
            this.snackBar.open('Restored', '', {
              duration: 3000,
            });
          });
        });
      });
  }

  openDialogCodeListDelete() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Delete code list?';
    dialogConfig.data.content = ['Are you sure you want to delete this code list?'];
    dialogConfig.data.action = 'Delete anyway';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.isUpdating = true;

          this.service.delete(this.codeList.codeListManifestId).subscribe(_ => {
            this.snackBar.open('Deleted', '', {
              duration: 3000,
            });
            this.isUpdating = false;

            this.router.navigateByUrl('/code_list');
          });
        }
      });
  }

  isWorkingRelease(): boolean {
    return !!this.codeList && this.codeList.release.workingRelease;
  }

  get state(): string {
    if (this.codeList) {
      return this.codeList.state;
    }
    return '';
  }

  get access(): string {
    if (this.codeList) {
      return this.codeList.access;
    }
    return '';
  }

  get hasRevision(): boolean {
    return !!this.codeList && this.codeList.log.revisionNum > 1;
  }

  get canDeprecate(): boolean {
    if (this.prevCodeList && this.prevCodeList.guid) {
      return !this.prevCodeList.deprecated;
    } else {
      return false;
    }
  }

  isRevisionValue(value: CodeListValue): boolean {
    if (this.prevCodeList && this.prevCodeList.valueList.length > 0) {
      return this.prevCodeList.valueList.find(e => e.guid === value.guid) !== undefined;
    }
    return false;
  }

  isEditable(): boolean {
    return this.state === 'WIP' && this.access === 'CanEdit';
  }

  cancelRevision(): void {
    const isDeveloper = this.userRoles.includes('developer');
    const header = cancelRevisionHeader(isDeveloper);
    const content = cancelRevisionContent(isDeveloper);

    // When the GitHub integration is enabled, cancel goes through the dedicated dialog that shows the
    // linked GitHub issues and pre-fills the status post to publish on cancel (issue #1533); otherwise
    // the generic confirm dialog runs. The data-loss warning travels in `content` on BOTH paths, so it
    // is shown regardless of GitHub status.
    this.githubService.getStatus()
      .pipe(take(1), catchError(() => of({ enabled: false, connected: false } as GithubStatus)))
      .subscribe(status => {
        if (status.enabled) {
          const target = {
            ccType: 'code_list',
            manifestId: this.codeList.codeListManifestId,
            name: this.codeList.name,
            state: this.codeList.state
          };
          this.dialog.open(StateChangeDialogComponent, {
            data: { header, content, actionLabel: 'Okay', toState: CANCEL_REVISION_TO_STATE, targets: [target] },
            autoFocus: false
          }).afterClosed().subscribe((result: StateChangeDialogResult | undefined) => {
            if (!result || !result.confirmed) {
              return;
            }
            this._doCancelRevision(result.comments[target.ccType + ':' + target.manifestId], result.fieldOptionOverrides[target.ccType + ':' + target.manifestId]);
          });
        } else {
          const dialogConfig = this.confirmDialogService.newConfig();
          dialogConfig.data.header = header;
          dialogConfig.data.content = content;
          dialogConfig.data.action = 'Okay';

          this.confirmDialogService.open(dialogConfig).afterClosed()
            .subscribe(result => {
              if (!result) {
                return;
              }
              this._doCancelRevision();
            });
        }
      });
  }

  private _doCancelRevision(comment?: string, projectFieldOptionOverride?: string): void {
    this.isUpdating = true;
    this.service.cancelRevision(this.manifestId, comment, projectFieldOptionOverride)
      .pipe(
        finalize(() => {
          this.isUpdating = false;
        })
      )
      .subscribe(resp => {
        forkJoin([
          this.service.getCodeListDetails(this.manifestId)
        ]).subscribe(([codeList]) => {
          this.init(codeList);
          this.snackBar.open('Canceled', '', {
            duration: 3000,
          });
        });
      }, err => {
      });
  }

  openComments() {
    this.commentControl.toggleCommentSlide(this.codeList);
  }

  openInNewTab(url: string) {
    window.open(url, '_blank');
  }

  get currentUser(): string {
    const userToken = this.auth.getUserToken();
    return (userToken) ? userToken.username : undefined;
  }

  subscribeEvent() {
    this.eventSubscription?.unsubscribe();
    this.eventSubscription = this.stompService.watch('/topic/code_list/' + this.manifestId).subscribe((message: Message) => {
      const data = JSON.parse(message.body);
      if (data.properties.actor !== this.currentUser) {
        let noti;
        if (data.action === 'UpdateDetail') {
          noti = 'Code List updated by ' + data.properties.actor;
        } else if (data.action === 'ChangeState') {
          noti = 'State changed to \'' + data.properties.State + '\' by ' + data.properties.actor;
        } else if (data.action === 'AddComment' && this.sidenav.opened) {
          receiveCommentEvent(this.commentControl, data);
        } else {
          return;
        }

        if (noti) {
          const snackBarRef = this.snackBar.open(noti, 'Reload');
          snackBarRef.onAction().subscribe(() => {
            this.ngOnInit();
          });
        }
      }
    });
  }
}
