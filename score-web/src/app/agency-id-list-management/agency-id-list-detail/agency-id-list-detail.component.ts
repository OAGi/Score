import {ChangeDetectionStrategy, Component, HostListener, inject, OnDestroy, OnInit, ViewChild, viewChild} from '@angular/core';
import { Location, AsyncPipe } from '@angular/common';
import {MatSidenav} from '@angular/material/sidenav';
import {SidenavPageComponent} from '../../common/sidenav-page/sidenav-page.component';
import {ActivatedRoute, ParamMap, Router} from '@angular/router';
import {AuthService} from '../../authentication/auth.service';
import {Comment} from '../../cc-management/domain/core-component-node';
import {AgencyIdListService} from '../domain/agency-id-list.service';
import {GithubIntegrationService, GithubStatus} from '../../cc-management/domain/github-integration.service';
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
import {AgencyIdListDetails, AgencyIdListValue, AgencyIdListValueDetails} from '../domain/agency-id-list';
import {MatDialog, MatDialogConfig} from '@angular/material/dialog';
import {MatSnackBar} from '@angular/material/snack-bar';
import {AgencyIdListValueDialogComponent} from '../agency-id-list-value-dialog/agency-id-list-value-dialog.component';
import {SelectionModel} from '@angular/cdk/collections';
import {AGENCY_ID_LIST_VALUE_SEARCH, AGENCY_ID_LIST_VALUE_TABLE} from '../domain/agency-id-list-value.table';
import {createTableColumns, ScoreTableViewComponent} from '../../common/score-table';
import {searchedInMemoryLoad, searchRows} from '../../common/list-search/searched-in-memory-load';
import {SpellingCorrectionService} from '../../common/list-search/spelling-correction';
import {catchError, finalize, switchMap, take} from 'rxjs/operators';
import {v4 as uuid} from 'uuid';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import {forkJoin, Observable, of, ReplaySubject, Subscription} from 'rxjs';
import {ConfirmDialogService} from '../../common/confirm-dialog/confirm-dialog.service';
import {WorkingRelease} from '../../release-management/domain/release';
import {NamespaceSummary} from '../../namespace-management/domain/namespace';
import {NamespaceService} from '../../namespace-management/domain/namespace.service';
import {AgencyIdListCommentControl} from './agency-id-list-comment-component';
import {RxStompService} from '../../common/score-rx-stomp';
import {Message} from '@stomp/stompjs';
import { hashCode, initFilter, HighlightSearch } from '../../common/utility';
import {Title} from '@angular/platform-browser';
import {setAppTitleIfPresent} from '../../common/app-title.strategy';
import {CompactRecord, memoizeRow} from '../../common/record-compact-row';
import {MatIconButton, MatButton} from '@angular/material/button';
import {MatIcon} from '@angular/material/icon';
import {MatCard, MatCardContent} from '@angular/material/card';
import {MatFormField, MatLabel} from '@angular/material/form-field';
import {MatTooltip} from '@angular/material/tooltip';
import {MatInput} from '@angular/material/input';
import {MatCheckbox} from '@angular/material/checkbox';
import { ScoreMatSelectComponent } from '../../common/score-mat-select/score-mat-select.component';
import {MatOption} from '@angular/material/autocomplete';
import {MatSelectSearchComponent} from 'ngx-mat-select-search';
import {MatSelect} from '@angular/material/select';
import { GithubIssueBoxComponent } from '../../cc-management/github-issue-box/github-issue-box.component';
import {MatToolbar} from '@angular/material/toolbar';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import {MatColumnDef, MatCellDef, MatCell} from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { AgencyIdListListComponent } from '../agency-id-list-list/agency-id-list-list.component';

@Component({
    selector: 'score-agency-id-list-detail',
    templateUrl: './agency-id-list-detail.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./agency-id-list-detail.component.css'],
    imports: [SidenavPageComponent, MatIconButton, MatIcon, MatButton, MatCard, MatCardContent, MatFormField, MatTooltip, MatLabel, MatInput, FormsModule, MatCheckbox, ScoreMatSelectComponent, MatOption, MatSelectSearchComponent, ReactiveFormsModule, MatSelect, GithubIssueBoxComponent, MatToolbar, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, ScoreCompactDefDirective, RecordCompactRowComponent, AsyncPipe, HighlightSearch]
})
export class AgencyIdListDetailComponent implements OnInit, OnDestroy {
  private service = inject(AgencyIdListService);
  protected githubService = inject(GithubIntegrationService);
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

  title = 'Edit Agency ID List';
  namespaces: NamespaceSummary[] = [];
  isUpdating: boolean;
  manifestId: number;

  agencyIdList: AgencyIdListDetails = new AgencyIdListDetails();
  prevAgencyIdList: AgencyIdListDetails;
  hashCode;
  workingRelease = WorkingRelease;

  namespaceListFilterCtrl: FormControl = new FormControl();
  filteredNamespaceList: ReplaySubject<NamespaceSummary[]> = new ReplaySubject<NamespaceSummary[]>(1);
  valueFilterCtrl: FormControl = new FormControl();
  valueFilteredList: ReplaySubject<AgencyIdListValueDetails[]> = new ReplaySubject<AgencyIdListValueDetails[]>(1);

  /** What the compact row shows of a value: made once for a row. Clicking it opens the value, as the row of the columns does. */
  readonly compactRecord = memoizeRow((value: AgencyIdListValueDetails): CompactRecord => ({
    badges: value.deprecated ? [{text: 'Deprecated', kind: 'state', cssClass: 'cl-state', state: 'Deprecated'}] : [],
    title: value.value,
    titleLabel: 'Value',
    subtitle: value.name,
    subtitleLabel: value.name ? 'Name' : undefined,
    meta: [
      ...(value.definition?.content ? [{label: 'Definition', value: value.definition.content, priority: 2 as const}] : []),
      ...(value.definition?.source ? [{label: 'Source', value: value.definition.source, priority: 4 as const}] : [])
    ]
  }));

  readonly columns = createTableColumns(AGENCY_ID_LIST_VALUE_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<AgencyIdListValueDetails>>(ScoreTableViewComponent);
  /** The guids of the selected values. */
  selection = new SelectionModel<string>(true, []);

  /** The values that the table lists. */
  values: AgencyIdListValueDetails[] = [];
  readonly load = searchedInMemoryLoad(AGENCY_ID_LIST_VALUE_TABLE, (): AgencyIdListValueDetails[] => this.values, {
    definition: row => row.definition?.content,
    definitionSource: row => row.definition?.source
  },
    AGENCY_ID_LIST_VALUE_SEARCH, inject(SpellingCorrectionService));
  /** The values that the checkbox of the header selects: all that match the search. */
  readonly allRows = () => searchRows(this.view().shownSearchTerm(), this.values, AGENCY_ID_LIST_VALUE_SEARCH);
  readonly rowKey = (row: AgencyIdListValueDetails) => row.guid;
  readonly rowSelectable = (row: AgencyIdListValueDetails) => this.isAvailable(row) && !this.isRevisionValue(row as unknown as AgencyIdListValue);
  @ViewChild(SidenavPageComponent, {static: true}) sidenavPage: SidenavPageComponent;

  get sidenav(): MatSidenav {
    return this.sidenavPage.sidenav;
  }

  commentControl: AgencyIdListCommentControl;

  /** The WebSocket topic of the component shown; replaced when another one is loaded and dropped when the page is left. */
  private eventSubscription: Subscription;

  ngOnDestroy() {
    this.eventSubscription?.unsubscribe();
  }

  ngOnInit() {
    this.commentControl = new AgencyIdListCommentControl(this.sidenav, this.service);
    this.isUpdating = true;

    this.agencyIdList = new AgencyIdListDetails();

    // load an agency ID list by given manifest id
    this.route.paramMap.pipe(
        switchMap((params: ParamMap) => {
          this.manifestId = Number(params.get('manifestId'));
          this.subscribeEvent();
          return forkJoin([
            this.service.getAgencyIdListDetails(this.manifestId)
          ]);
        })
    ).subscribe(([agencyIdList]) => {
      this.namespaceService.getNamespaceSummaries(agencyIdList.library.libraryId).subscribe(namespaces => {
        this.namespaces = namespaces;
        initFilter(this.namespaceListFilterCtrl, this.filteredNamespaceList, this.getSelectableNamespaces(), (e) => e.uri);
      });

      this.init(agencyIdList);
    }, err => {
      this.isUpdating = false;
      let errorMessage;
      if (err.status === 403) {
        errorMessage = 'You do not have access permission.';
      } else if (err.status === 404) {
        errorMessage = 'The requested agency ID list is unavailable.';
      } else {
        errorMessage = 'Something\'s wrong.';
      }
      this.snackBar.open(errorMessage, '', {
        duration: 3000
      });
      this.router.navigateByUrl('/agency_id_list');
      return;
    });

  }

  receiveCommentEvent(evt) {
    const comment = new Comment();
    comment.commentId = evt.properties.commentId;
    comment.prevCommentId = evt.properties.prevCommentId;
    comment.text = evt.properties.text;
    comment.created.who.loginId = evt.properties.actor;
    comment.timestamp = evt.properties.timestamp;
    comment.isNew = true;

    if (comment.prevCommentId) {
      const idx = this.commentControl.comments.findIndex(e => e.commentId === comment.prevCommentId);
      const childrenCnt = this.commentControl.comments.filter(e => e.prevCommentId === comment.prevCommentId).length;
      this.commentControl.comments.splice(idx + childrenCnt + 1, 0, comment);
    } else {
      this.commentControl.comments.push(comment);
    }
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

  init(agencyIdList: AgencyIdListDetails) {
    if (!!agencyIdList && agencyIdList.log.revisionNum > 1) {
      this.service.getPrevAgencyIdListDetails(agencyIdList.agencyIdListManifestId).subscribe(prev => {
        this.prevAgencyIdList = prev;
        this._doInit(agencyIdList);
      }, err => {
        if (err.status === 404) {
          // ignore
        } else {
          throw err;
        }
        this._doInit(agencyIdList);
      });
    } else {
      this._doInit(agencyIdList);
    }
  }

  _doInit(agencyIdList: AgencyIdListDetails) {
    this.agencyIdList = agencyIdList;
    setAppTitleIfPresent(this.titleService, agencyIdList.name, 'Agency ID List');
    this.hashCode = hashCode(this.agencyIdList);

    this._updateDataSource(this.agencyIdList.valueList);
    this.valueFilteredList.next(agencyIdList.valueList.slice());
    this.valueFilterCtrl.valueChanges.subscribe(() => {
      this.filterValueList();
    });

    this.isUpdating = false;
  }

  /** A value that is no longer in the list cannot stay chosen as the Agency ID List Value. */
  private dropRemovedValueChoice() {
    const chosen = this.agencyIdList.agencyIdListValue;
    if (chosen?.agencyIdListValueManifestId &&
      !this.values.some(value => value.agencyIdListValueManifestId === chosen.agencyIdListValueManifestId)) {
      chosen.agencyIdListValueManifestId = null;
    }
  }

  filterValueList() {
    let search = this.valueFilterCtrl.value;
    if (!search) {
      this.valueFilteredList.next(this.agencyIdList.valueList.slice());
      return;
    } else {
      search = search.toLowerCase();
    }
    this.valueFilteredList.next(
        this.agencyIdList.valueList.filter(value => value.name.toLowerCase().indexOf(search) > -1)
    );
  }

  color(agencyIdListValue: AgencyIdListValue): string {
    return 'blue';
  }

  get isChanged(): boolean {
    return this.hashCode !== hashCode(this.agencyIdList);
  }

  isDisabled(agencyIdList: AgencyIdListDetails) {
    return (this.isUpdating) ||
        (agencyIdList.name === undefined || agencyIdList.name === '') ||
        (agencyIdList.listId === undefined || agencyIdList.listId === '') ||
        (agencyIdList.versionId === undefined || agencyIdList.versionId === '');
  }

  openDialog(agencyIdListValue?: AgencyIdListValue) {
    const dialogConfig = new MatDialogConfig();

    dialogConfig.data = {};
    dialogConfig.data.userRoles = this.userRoles;
    dialogConfig.data.agencyIdListValue = new AgencyIdListValue();
    dialogConfig.data.isEditable = this.isEditable();
    dialogConfig.data.agencyId = (!!this.agencyIdList.agencyIdListValue) ? this.agencyIdList.agencyIdListValue.agencyIdListValueManifestId : undefined;

    if (agencyIdListValue) { // deep copy
      const copiedValue = JSON.parse(JSON.stringify(agencyIdListValue));
      if (this.hasRevision) {
        const lastRevisionValue = this.prevAgencyIdList.valueList.find(
            e => e.guid === agencyIdListValue.guid);
        dialogConfig.data.lastRevisionValue = lastRevisionValue;
      }
      dialogConfig.data.agencyIdListValue = copiedValue;
    }

    const isAddAction: boolean = (agencyIdListValue === undefined);

    this.isUpdating = true;
    const dialogRef = this.dialog.open(AgencyIdListValueDialogComponent, dialogConfig);
    dialogRef.afterClosed().pipe(finalize(() => {
      this.isUpdating = false;
    })).subscribe((result: AgencyIdListValueDetails) => {
      if (!result) {
        return;
      }

      const data = this.values;
      const clearOtherDefaults = () => {
        if (result.developerDefault) {
          data.filter(e => e.guid !== result.guid).forEach(e => e.developerDefault = false);
        }
        if (result.userDefault) {
          data.filter(e => e.guid !== result.guid).forEach(e => e.userDefault = false);
        }
      };

      if (isAddAction) {
        for (const value of data) {
          if (value.value === result.value) {
            this.snackBar.open(result.value + ' already exist', '', {
              duration: 3000,
            });

            return;
          }
        }

        clearOtherDefaults();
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

        clearOtherDefaults();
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

  _updateDataSource(data: AgencyIdListValueDetails[]) {
    this.values = data;
    this.agencyIdList.valueList = data;
    this.dropRemovedValueChoice();
    this.filterValueList();
    this.view()?.reload();
  }

  isAvailable(agencyIdListValue: AgencyIdListValueDetails) {
    if (agencyIdListValue.used) {
      return false;
    }
    const agencyValueManifestId = this.agencyIdList.agencyIdListValue?.agencyIdListValueManifestId;
    if (agencyValueManifestId && agencyValueManifestId === agencyIdListValue.agencyIdListValueManifestId) {
      return false;
    }
    return this.agencyIdList.state === 'WIP';
  }

  removeAgencyIdListValues() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Remove Agency ID List Value?';
    dialogConfig.data.content = ['Are you sure you want to remove the agency ID list value?'];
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
    this.service.create(this.agencyIdList.release.releaseId, this.agencyIdList.agencyIdListManifestId)
        .pipe(finalize(() => {
          this.isUpdating = false;
        }))
        .subscribe(resp => {
          this.router.navigate(['/agency_id_list/' + resp.agencyIdListManifestId]);
        });
  }

  checkUniqueness(agencyIdList: AgencyIdListDetails): Observable<boolean> {
    return this.service.checkUniqueness(agencyIdList);
  }

  checkNameUniqueness(agencyIdList: AgencyIdListDetails): Observable<boolean> {
    return this.service.checkNameUniqueness(agencyIdList);
  }

  _update() {
    forkJoin([
      this.checkUniqueness(this.agencyIdList),
      this.checkNameUniqueness(this.agencyIdList)
    ]).subscribe(([isViolateUniqueness, isViolateNameUniqueness]) => {
      if (isViolateUniqueness) {
        this.alertInvalidParameters();
      } else if (isViolateNameUniqueness) {
        this.alertDuplicatedProperties();
      } else {
        this.doUpdate();
      }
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

    if (!this.agencyIdList.name) {
      this.snackBar.open('Name is required', '', {
        duration: 3000,
      });
      return;
    }
    if (!this.agencyIdList.listId) {
      this.snackBar.open('List Id is required', '', {
        duration: 3000,
      });
      return;
    }
    if (!this.agencyIdList.versionId?.trim()) {
      this.snackBar.open('Version is required', '', {
        duration: 3000,
      });
      return;
    }
    if (!this.agencyIdList.namespace?.namespaceId) {
      this.snackBar.open('Namespace is required', '', {
        duration: 3000,
      });
      return;
    }

    if (!this.agencyIdList.definition || !this.agencyIdList.definition.content) {
      const dialogConfig = this.confirmDialogService.newConfig();
      dialogConfig.data.header = 'Empty Definition';
      dialogConfig.data.content = [
        'Are you sure you want to update this without definitions?'
      ];
      dialogConfig.data.action = 'Update Anyway';

      this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(result => {
        if (!result) {
          return;
        }
        this._update();
      });
    } else {
      this._update();
    }
  }

  doUpdate() {
    this.isUpdating = true;

    this.service.update(this.agencyIdList).subscribe(_ => {
      this.service.getAgencyIdListDetails(this.agencyIdList.agencyIdListManifestId).subscribe(agencyIdList => {
        this.init(agencyIdList);
        this.isUpdating = false;
        this.snackBar.open('Updated', '', {
          duration: 3000,
        });
      });
    }, error => {
      this.isUpdating = false;
    });
  }

  alertInvalidParameters() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Invalid parameters';
    dialogConfig.data.content = [
      'Another agency ID list with the triplet (ListID, AgencyID, Version) already exist!'
    ];

    this.confirmDialogService.open(dialogConfig).afterClosed().subscribe(_ => {
    });
  }

  alertDuplicatedProperties() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Duplicated Properties';
    dialogConfig.data.content = [
      'Another agency ID list with the same name already exists.',
      'Are you sure you want to update the agency ID list?'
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

    if (!this.agencyIdList.name) {
      this.snackBar.open('Name is required', '', {
        duration: 3000,
      });
      return;
    }
    if (!this.agencyIdList.listId) {
      this.snackBar.open('List Id is required', '', {
        duration: 3000,
      });
      return;
    }
    if (!this.agencyIdList.versionId?.trim()) {
      this.snackBar.open('Version is required', '', {
        duration: 3000,
      });
      return;
    }
    const isDelete = state === 'Deleted';
    const isRestore = this.state === 'Deleted' && state === 'WIP';
    if (!isDelete && !isRestore && !this.agencyIdList.namespace?.namespaceId) {
      this.snackBar.open('Namespace is required', '', {
        duration: 3000,
      });
      return;
    }

    const header = 'Update state to \'' + state + '\'?';
    const content = ['Are you sure you want to update the state to \'' + state + '\'?'];
    if (state === 'Published' || state === 'Production') {
      content.push(...['Once in the ' + state + ' state it can no longer be changed or discarded.',]);
    }
    const action = (state === 'Published' || state === 'Production') ? 'Update anyway' : 'Update';

    // When the GitHub integration is enabled and the transition is Draft -> Candidate or
    // Candidate -> WIP, a dedicated dialog shows the linked GitHub issues (and pre-fills
    // the GitHub status post for the user to edit); otherwise the generic confirm dialog runs unchanged
    // (issue #1533).
    this.githubService.getStatus()
        .pipe(take(1), catchError(() => of({enabled: false, connected: false} as GithubStatus)))
        .subscribe(status => {
          if (status.enabled && usesStateChangeDialog(this.agencyIdList.state, state)) {
            const target = {
              ccType: 'agency_id_list',
              manifestId: this.agencyIdList.agencyIdListManifestId,
              name: this.agencyIdList.name,
              state: this.agencyIdList.state
            };
            this.dialog.open(StateChangeDialogComponent, {
              data: {header, content, actionLabel: action, toState: state, targets: [target]},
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

    this.service.updateState(this.agencyIdList, state, comment, projectFieldOptionOverride).subscribe(_ => {
      forkJoin([
        this.service.getAgencyIdListDetails(this.manifestId),
      ]).subscribe(([agencyIdList]) => {
        this.init(agencyIdList);

        this.isUpdating = false;
        this.snackBar.open('Updated', '', {
          duration: 3000,
        });
      });
    }, error => {
      this.isUpdating = false;
    });
  }

  makeNewRevision() {
    const isDeveloper = this.userRoles.includes('developer');
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = (isDeveloper) ? 'Revise this agency ID list?' : 'Amend this agency ID list?';
    dialogConfig.data.content = [(isDeveloper) ? 'Are you sure you want to revise this agency ID list?' : 'Are you sure you want to amend this agency ID list?'];
    dialogConfig.data.action = (isDeveloper) ? 'Revise' : 'Amend';

    this.confirmDialogService.open(dialogConfig).afterClosed()
        .subscribe(result => {
          if (result) {
            this.isUpdating = true;
            this.service.makeNewRevision(this.agencyIdList).subscribe(_ => {
              this.service.getAgencyIdListDetails(this.manifestId).subscribe(agencyIdList => {
                this.init(agencyIdList);
                this.isUpdating = false;
                this.snackBar.open((isDeveloper) ? 'Revised' : 'Amended', '', {
                  duration: 3000,
                });
              });
            }, error => {
              this.isUpdating = false;
            });
          }
        });
  }

  delete() {
    this.openDialogAgencyIdListDelete();
  }

  restore() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Restore this agency ID list?';
    dialogConfig.data.content = ['Are you sure you want to restore this agency ID list?'];
    dialogConfig.data.action = 'Restore';

    this.confirmDialogService.open(dialogConfig).afterClosed()
        .subscribe(result => {
          if (!result) {
            return;
          }
          this.isUpdating = true;
          const state = 'WIP';
          this.service.restore(this.agencyIdList.agencyIdListManifestId).subscribe(_ => {
            this.service.getAgencyIdListDetails(this.agencyIdList.agencyIdListManifestId).subscribe(resp => {
              this.init(resp);
              this.isUpdating = false;
              this.snackBar.open('Restored', '', {
                duration: 3000,
              });
            });
          }, error => {
            this.isUpdating = false;
          });
        });
  }

  openDialogAgencyIdListDelete() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Delete agency ID list?';
    dialogConfig.data.content = ['Are you sure you want to delete this agency ID list?'];
    dialogConfig.data.action = 'Delete anyway';

    this.confirmDialogService.open(dialogConfig).afterClosed()
        .subscribe(result => {
          if (result) {
            this.isUpdating = true;

            this.service.delete(this.agencyIdList.agencyIdListManifestId).subscribe(_ => {
              this.snackBar.open('Deleted', '', {
                duration: 3000,
              });
              this.isUpdating = false;

              this.router.navigateByUrl('/agency_id_list');
            }, error => {
              this.isUpdating = false;
            });
          }
        });
  }

  isWorkingRelease(): boolean {
    if (this.agencyIdList) {
      return this.agencyIdList.release.workingRelease;
    }
    return false;
  }

  get state(): string {
    if (this.agencyIdList) {
      return this.agencyIdList.state;
    }
    return '';
  }

  get access(): string {
    if (this.agencyIdList) {
      return this.agencyIdList.access;
    }
    return '';
  }

  get hasRevision(): boolean {
    return !!this.prevAgencyIdList;
  }

  get canDeprecate(): boolean {
    if (!this.hasRevision) {
      return false;
    } else {
      return !this.prevAgencyIdList.deprecated;
    }
  }

  get showDeprecateCheckbox(): boolean {
    if (!this.agencyIdList.lastUpdated || this.agencyIdList.lastUpdated.who.roles.includes('developer')) {
      return false;
    } else {
      return true;
    }
  }

  get canExtensible(): boolean {
    if (!this.userRoles.includes('developer')) {
      return false;
    }

    return true;
  }

  isRevisionValue(value: AgencyIdListValue): boolean {
    if (this.hasRevision) {
      return !!this.prevAgencyIdList.valueList.find(e => e.guid === value.guid);
    }
    return false;
  }

  isDerived(value: AgencyIdListValue): boolean {
    return !!value.basedAgencyIdListValueManifestId;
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
        .pipe(take(1), catchError(() => of({enabled: false, connected: false} as GithubStatus)))
        .subscribe(status => {
          if (status.enabled) {
            const target = {
              ccType: 'agency_id_list',
              manifestId: this.agencyIdList.agencyIdListManifestId,
              name: this.agencyIdList.name,
              state: this.agencyIdList.state
            };
            this.dialog.open(StateChangeDialogComponent, {
              data: {header, content, actionLabel: 'Okay', toState: CANCEL_REVISION_TO_STATE, targets: [target]},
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
        .subscribe(resp => {
          this.service.getAgencyIdListDetails(this.manifestId).subscribe(agencyIdList => {
            this.init(agencyIdList);
            this.isUpdating = false;
            this.snackBar.open('Canceled', '', {
              duration: 3000,
            });
          });
        }, err => {
          this.isUpdating = false;
        });
  }

  openComments() {
    this.commentControl.toggleCommentSlide(this.agencyIdList);
  }

  get currentUser(): string {
    const userToken = this.auth.getUserToken();
    return (userToken) ? userToken.username : undefined;
  }

  subscribeEvent() {
    this.eventSubscription?.unsubscribe();
    this.eventSubscription = this.stompService.watch('/topic/agency_id_list/' + this.manifestId).subscribe((message: Message) => {
      const data = JSON.parse(message.body);
      if (data.properties.actor !== this.currentUser) {
        let noti;
        if (data.action === 'UpdateDetail') {
          noti = 'Agency ID List updated by ' + data.properties.actor;
        } else if (data.action === 'ChangeState') {
          noti = 'State changed to \'' + data.properties.State + '\' by ' + data.properties.actor;
        } else if (data.action === 'AddComment' && this.sidenav.opened) {
          this.receiveCommentEvent(data);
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
