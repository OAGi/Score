import { afterNextRender, ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core';
import { canReceiveOwnership, transferDialogRoles } from '../../common/ownership-transfer';
import { SelectionModel } from '@angular/cdk/collections';
import { HttpParams } from '@angular/common/http';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSlideToggleChange, MatSlideToggle } from '@angular/material/slide-toggle';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { faFlask } from '@fortawesome/free-solid-svg-icons';
import { forkJoin, of } from 'rxjs';
import { catchError, finalize, take, tap } from 'rxjs/operators';
import { CreateBodDialogComponent } from './create-bod-dialog/create-bod-dialog.component';
import { CcListService } from './domain/cc-list.service';
import { CcListEntry } from './domain/cc-list';
import { ReleaseService } from '../../release-management/domain/release.service';
import { AuthService } from '../../authentication/auth.service';
import { MailService } from '../../common/score-mail.service';
import { TransferOwnershipDialogComponent } from '../../common/transfer-ownership-dialog/transfer-ownership-dialog.component';
import { AccountList } from '../../account-management/domain/accounts';
import { CcNodeService } from '../domain/core-component-node.service';
import { GithubIntegrationService, GithubStatus } from '../domain/github-integration.service';
import {
  StateChangeDialogComponent,
  StateChangeDialogResult,
  usesStateChangeDialog
} from '../state-change-dialog/state-change-dialog.component';
import { CreateAsccpDialogComponent } from './create-asccp-dialog/create-asccp-dialog.component';
import { CreateBccpDialogComponent } from './create-bccp-dialog/create-bccp-dialog.component';
import { saveAsBlobResponse, HighlightSearch, SeparatePipe } from '../../common/utility';
import { ReleaseSummary, WorkingRelease } from '../../release-management/domain/release';
import { ReleaseChoice } from '../../release-management/domain/release-choice';
import { OagisComponentTypes } from '../domain/core-component-node';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { CreateVerbDialogComponent } from './create-verb-dialog/create-verb-dialog.component';
import { AboutService } from '../../basis/about/domain/about.service';
import { TagService } from '../../tag-management/domain/tag.service';
import { NamespaceSummary } from '../../namespace-management/domain/namespace';
import { NamespaceService } from '../../namespace-management/domain/namespace.service';
import { WebPageInfoService } from '../../basis/basis.service';
import { SettingsPreferencesService } from '../../settings-management/settings-preferences/domain/settings-preferences.service';
import { PreferencesInfo } from '../../settings-management/settings-preferences/domain/preferences';
import { CcFilterType, ccFilterTypesOfUrl, defaultCcFilterTypes, loadCcFilterTypes, saveCcFilterTypes } from '../domain/cc-filter-types';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryChoice } from '../../library-management/domain/library-choice';
import { LibraryService } from '../../library-management/domain/library.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../common/score-table';
import { ccStateList, ccStateOptions } from '../domain/cc-dialog.table';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { MatIconButton } from '@angular/material/button';
import { MatTooltip } from '@angular/material/tooltip';
import { MatMenuTrigger, MatMenu, MatMenuItem } from '@angular/material/menu';
import { MatIcon } from '@angular/material/icon';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { BranchSelectorComponent } from '../../common/branch-selector/branch-selector.component';
import { MatDivider } from '@angular/material/list';
import { FormsModule } from '@angular/forms';
import { MatLabel } from '@angular/material/form-field';
import { ColumnSelectorComponent } from '../../common/column-selector/column-selector.component';
import { NgStyle, NgTemplateOutlet, DatePipe } from '@angular/common';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { MatChipSet, MatChip } from '@angular/material/chips';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { CcCompactRowComponent } from '../cc-compact-row/cc-compact-row.component';
import { ScoreDetailDefDirective } from '../../common/score-table/score-detail-def.directive';
import { MatCard, MatCardHeader, MatCardSubtitle, MatCardContent } from '@angular/material/card';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';

const TRUE_FALSE = [{ value: 'true', label: 'True' }, { value: 'false', label: 'False' }];

const CC_TABLE = defineTable({
  storageKey: 'TableColumns-CoreComponentPage',
  columns: [
    { id: 'type', label: 'Type', width: 80, sortable: true },
    { id: 'state', label: 'State', width: 104, sortable: true },
    { id: 'den', label: 'DEN', width: 0, sortable: true },
    { id: 'revision', label: 'Revision', width: 80, sortable: true },
    { id: 'owner', label: 'Owner', width: 140, sortable: true },
    { id: 'module', label: 'Module', width: 400, sortable: true },
    { id: 'lastUpdateTimestamp', label: 'Updated On', header: 'Updated on', width: 160, sortable: true },
  ],
  defaultSort: { active: 'lastUpdateTimestamp', direction: 'desc' },
  search: { key: 'den', placeholder: 'Search by DEN' },
  filters: [
    { type: 'select', key: 'states', label: 'State' },
    { type: 'text', key: 'definition', label: 'Definition' },
    { type: 'text', key: 'module', label: 'CORE_COMPONENT_LIST.MODULE' },
    { type: 'select', key: 'deprecated', label: 'Deprecated', options: TRUE_FALSE, onlyWhenOne: true },
    {type: 'select', key: 'componentTypes', label: 'Component Type',
      options: OagisComponentTypes.map(e => ({ value: e.value, label: e.name }))},
    { type: 'select', key: 'newComponent', label: 'New', options: TRUE_FALSE, onlyWhenOne: true },
    { type: 'updater', key: 'ownerLoginIdList', label: 'Owner' },
    { type: 'updater', key: 'updaterLoginIdList', label: 'Updater' },
    { type: 'dateRange', key: 'updatedDate', label: 'Updated', httpStart: 'updateStart', httpEnd: 'updateEnd' },
    // The namespaces of the library: fetched, and many.
    { type: 'select', key: 'namespaces', label: 'Namespace', searchable: true },
    { type: 'select', key: 'tags', label: 'Tag' },
    // The branch is chosen beside the search box; it is part of the query.
    { type: 'text', key: 'releaseId', label: 'Branch', hidden: true },
    // The types that a link asks for; they stay in the query until the user chooses in the Types menu.
    { type: 'select', key: 'types', label: 'Types', hidden: true },
  ],
});

// Issue #1700: Browse Standards is a reduced view: Name-only search, no advanced search, fixed column widths.
const BROWSE_STANDARDS_TABLE = defineTable({
  storageKey: 'TableColumns-BrowseStandardsPage',
  columns: [
    { id: 'state', label: 'State', width: 104, sortable: true, resizable: false },
    { id: 'name', label: 'Name', width: 0, sortable: true, resizable: false },
    { id: 'lastUpdateTimestamp', label: 'Updated On', header: 'Updated on', width: 160, sortable: true, resizable: false },
  ],
  defaultSort: { active: 'lastUpdateTimestamp', direction: 'desc' },
  search: { key: 'name', placeholder: 'Search by Name' },
  filters: [
    { type: 'text', key: 'releaseId', label: 'Branch', hidden: true },
  ],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [
    ListPageComponent,
    TitleWithLibrarySelector,
    MatIconButton,
    MatTooltip,
    MatMenuTrigger,
    MatIcon,
    MatMenu,
    MatMenuItem,
    ScoreTableViewComponent_1,
    BranchSelectorComponent,
    MatDivider,
    MatSlideToggle,
    FormsModule,
    MatLabel,
    ColumnSelectorComponent,
    NgStyle,
    MatColumnDef,
    ScoreColumnDefDirective,
    MatCellDef,
    ScoreCellDefDirective,
    MatCell,
    ScoreCellDirective,
    NgTemplateOutlet,
    RouterLink,
    MatChipSet,
    MatChip,
    ScoreCompactDefDirective,
    CcCompactRowComponent,
    ScoreDetailDefDirective,
    MatCard,
    MatCardHeader,
    MatCardSubtitle,
    MatCardContent,
    FaIconComponent,
    DatePipe,
    HighlightSearch,
    SeparatePipe,
  ],
  selector: 'score-cc-list',
  styleUrl: './cc-list.component.css',
  templateUrl: './cc-list.component.html',
})
export class CcListComponent {
  private service = inject(CcListService);
  private mailService = inject(MailService);
  private nodeService = inject(CcNodeService);
  protected githubService = inject(GithubIntegrationService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private namespaceService = inject(NamespaceService);
  private aboutService = inject(AboutService);
  private auth = inject(AuthService);
  private tagService = inject(TagService);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private preferencesService = inject(SettingsPreferencesService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  webPageInfo = inject(WebPageInfoService);

  faFlask = faFlask;
  title = this.isBrowseStandardMode ? 'Standard' : 'Core Component';

  workingRelease = WorkingRelease;
  // Issue #1700: Browser mode limits type filters to the browseable property components.
  private readonly browserModeTypes = ['ASCCP', 'BCCP'];
  // Issue #1700: exclude Extension and DataArea ASCCPs in Browse Standards mode.
  private readonly browseStandardsAsccpTypes = ['!Extension', '!DataArea'];

  readonly libraryChoice = new LibraryChoice(this.auth);
  readonly releaseChoice = new ReleaseChoice(this.auth);

  readonly columns = createTableColumns(this.isBrowseStandardMode ? BROWSE_STANDARDS_TABLE : CC_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<CcListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<CcListEntry>(true, []);

  /** The list is of a library and a branch: it waits for them, and loads again when another one is chosen. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  readonly filterOptions = signal<Record<string, { value: string, label: string }[]>>({ states: [], namespaces: [], tags: [] });
  /** While an action is in progress. */
  readonly busy = signal(false);

  isElasticsearchOn = false;
  fuzzySearch = false;
  preferencesInfo: PreferencesInfo;

  readonly load = (params: HttpParams) => this.service.getCcListPage(params).pipe(tap(() => this.selection.clear()));
  readonly rowSelectable = (row: CcListEntry) => !this.isAssociation(row);

  get isBrowseStandardMode(): boolean {
    return this.auth.isBrowseStandardsMenuEnabled();
  }

  get canSelectTypesInBrowserMode(): boolean {
    return this.auth.isDeveloper() || this.auth.isAdmin();
  }

  /** The types of core components that the list shows, as the user chose them. */
  filterTypes: CcFilterType[] = loadCcFilterTypes(this.auth.getUserToken());

  get visibleFilterTypes() {
    if (!this.browserMode) {
      return this.filterTypes;
    }

    return this.filterTypes.filter(e => this.browserModeTypes.includes(e.name.toUpperCase()));
  }

  onFilterTypesChange(updatedColumns: { name: string; selected: boolean }[]) {
    // The user's choice takes the place of the types that a link asked for.
    this.view().setFilter('types', []);
    if (this.browserMode) {
      const selectedMap = new Map(
        updatedColumns.map(e => [e.name.toUpperCase(), e.selected] as [string, boolean])
      );
      this.filterTypes.forEach(column => {
        const upperName = column.name.toUpperCase();
        if (this.browserModeTypes.includes(upperName) && selectedMap.has(upperName)) {
          column.selected = selectedMap.get(upperName);
        }
      });
    } else {
      this.filterTypes = updatedColumns;
    }
    saveCcFilterTypes(this.auth.getUserToken(), this.filterTypes);

    this.searchAgain();
  }

  onFilterTypesReset() {
    if (this.browserMode) {
      this.onFilterTypesChange(
        defaultCcFilterTypes()
          .filter(e => this.browserModeTypes.includes(e.name.toUpperCase()))
      );
      return;
    }

    this.onFilterTypesChange(defaultCcFilterTypes());
  }

  get browserMode(): boolean {
    if (!this.preferencesInfo) {
      return false;
    }

    return this.preferencesInfo.viewSettingsInfo.pageSettings.browserViewMode;
  }

  onBrowserModeChange($event: MatSlideToggleChange) {
    if (this.isBrowseStandardMode) {
      return;
    }
    this.preferencesInfo.viewSettingsInfo.pageSettings.browserViewMode = $event.checked;
    this.preferencesService.updateViewSettingsInfo(this.auth.getUserToken(), this.preferencesInfo).subscribe(_ => {
    });
    this.searchAgain();
  }

  get currentUser(): string {
    const userToken = this.auth.getUserToken();
    return (userToken) ? userToken.username : undefined;
  }

  get showDiscardBtn(): boolean {
    return this.selection.selected.length > 0 ?
      this.selection.selected.filter(e => e.state === 'Deleted').length === 0 :
      false;
  }

  get showRestoreBtn(): boolean {
    return this.selection.selected.length > 0 ?
      this.selection.selected.filter(e => e.state === 'WIP').length === 0 :
      false;
  }

  constructor() {
    afterNextRender(() => this.start());
  }

  /** Once the table view has the query of the URL: the library and the branch that it asks for, and the choices of the filters. */
  private start() {
    const requestedReleaseId = Number(this.view().filterValue('releaseId') || 0);
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      const libraryId = this.libraryChoice.library?.libraryId;
      if (!libraryId) {
        return;
      }

      this.busy.set(true);
      forkJoin([
        this.releaseService.getReleaseSummaryList(libraryId, ['Draft', 'Published']),
        this.namespaceService.getNamespaceSummaries(libraryId),
        this.aboutService.getProductInfo(),
        this.tagService.getTags(),
        this.preferencesService.load(this.auth.getUserToken())
      ]).pipe(finalize(() => this.busy.set(false))).subscribe(([releases, namespaces, productInfos, tags, preferencesInfo]) => {
        for (const productInfo of productInfos) {
          if (productInfo.productName === 'Elasticsearch' && productInfo.productVersion !== '0.0.0.0') {
            this.isElasticsearchOn = true;
          }
        }
        this.fuzzySearch = this.isElasticsearchOn;

        this.releaseChoice.init(releases, requestedReleaseId);
        // The Types menu shows the types that the list is of; the saved choice of the user is left as it is.
        this.filterTypes = ccFilterTypesOfUrl(this.filterTypes, this.view().filterValue('types') as string[]);
        this.preferencesInfo = preferencesInfo;
        if (this.isBrowseStandardMode) {
          // Issue #1700: Browse Standards is browser-only.
          this.preferencesInfo.viewSettingsInfo.pageSettings.browserViewMode = true;
        }
        this.filterOptions.update(options => ({
          ...options,
          namespaces: namespaces.map(e => ({ value: '' + e.namespaceId, label: e.uri })),
          tags: tags.map(e => ({ value: e.name, label: e.name }))
        }));
        this.applyChoices();
        this.ready.set(true);
      });
    });
  }

  /** The library and the branch go to the query. Returns whether the query for the endpoint changed. */
  private applyChoices(): boolean {
    this.view().setFilter('releaseId', '' + (this.releaseChoice.release?.releaseId || 0));
    const offered = ccStateList(!!this.releaseChoice.release?.workingRelease);
    const states = ccStateOptions(offered);
    // A state that the branch does not offer does not stay in the query, where no field would show it.
    const selected = (this.view().filterValue('states') || []) as string[];
    this.view().setFilter('states', selected.filter(e => offered.includes(e)));
    this.filterOptions.update(options => ({ ...options, states }));
    return this.updateParams();
  }

  /** The parameters that the screen decides: the library and the types of components. Returns whether they changed. */
  private updateParams(): boolean {
    const params: Record<string, string> = { libraryId: '' + this.libraryChoice.library?.libraryId };
    const types = this.types;
    if (types.length > 0) {
      params['types'] = types.map(e => e.toLowerCase()).join(',');
    }
    // Issue #1700: Browse Standards excludes Extension and DataArea ASCCPs.
    if (this.isBrowseStandardMode) {
      params['asccpTypes'] = this.browseStandardsAsccpTypes.join(',');
    }
    if (JSON.stringify(params) === JSON.stringify(this.extraParams())) {
      return false;
    }
    this.extraParams.set(params);
    return true;
  }

  private get types(): string[] {
    if (this.isBrowseStandardMode) {
      return ['ASCCP'];
    } else if (this.browserMode) {
      if (!this.canSelectTypesInBrowserMode) {
        return ['ASCCP'];
      }
      const selectedBrowserTypes = this.visibleFilterTypes.filter(e => e.selected).map(e => e.name);
      return (selectedBrowserTypes.length > 0) ? selectedBrowserTypes : [...this.browserModeTypes];
    }
    return this.filterTypes.filter(e => e.selected).map(e => e.name);
  }

  /** The types or the view mode changed: search again (a change of the parameters does that by itself). */
  private searchAgain() {
    if (!this.updateParams()) {
      this.view().onSearch();
    }
  }

  onBranchChange(release: ReleaseSummary) {
    this.releaseChoice.choose(release);
    if (!this.applyChoices()) {
      this.view().onSearch();
    }
  }

  /** The namespaces of the library go to the filter; a namespace chosen for another library does not stay in the query. */
  private applyNamespaces(namespaces: NamespaceSummary[]) {
    this.view().setFilter('namespaces', []);
    this.filterOptions.update(options => ({ ...options, namespaces: namespaces.map(e => ({ value: '' + e.namespaceId, label: e.uri })) }));
  }

  onLibraryChange(library: LibrarySummary) {
    this.busy.set(true);
    this.libraryChoice.choose(library);
    forkJoin([
      this.releaseService.getReleaseSummaryList(library.libraryId, ['Draft', 'Published']),
      this.namespaceService.getNamespaceSummaries(library.libraryId)
    ]).pipe(
      finalize(() => this.busy.set(false))
    ).subscribe(([releases, namespaces]) => {
      this.releaseChoice.init(releases);
      this.applyNamespaces(namespaces);
      if (!this.applyChoices()) {
        this.view().onSearch();
      }
    });
  }

  onFuzzySearchChange(fuzzySearch: boolean) {
    this.fuzzySearch = fuzzySearch;
    if (fuzzySearch) {
      this.view().setSort('', '');
    } else {
      this.view().setSort('lastUpdateTimestamp', 'desc');
    }
  }

  getRouterLink(ccList: CcListEntry) {
    switch (ccList.type.toUpperCase()) {
      case 'ACC':
        if (ccList.oagisComponentType === 'UserExtensionGroup') {
          return '/core_component/extension/' + ccList.manifestId;
        } else {
          return '/core_component/acc/' + ccList.manifestId;
        }

      case 'ASCCP':
        if (this.browserMode) {
          return '/core_component/browser/asccp/' + ccList.manifestId;
        } else {
          return '/core_component/asccp/' + ccList.manifestId;
        }

      case 'BCCP':
        if (this.browserMode) {
          return '/core_component/browser/bccp/' + ccList.manifestId;
        } else {
          return '/core_component/bccp/' + ccList.manifestId;
        }

      case 'DT':
        return '/data_type/' + ccList.manifestId;

      default:
        return window.location.pathname;
    }
  }

  isEditable(element: CcListEntry) {
    return element.owner.loginId === this.currentUser && element.state === 'WIP';
  }

  /**
   * Asking needs Email-Based Workflows. The server refuses a request for a component that the user owns already and for one that is
   * not in the 'WIP' state, as only such a component can be transferred. The list offers it only for a component that the owner could
   * transfer to the user in the Transfer Ownership dialog (a developer's goes to developers, an end-user's to end-users).
   */
  isOwnershipTransferRequestable(element: CcListEntry): boolean {
    const userToken = this.auth.getUserToken();
    return !!element && !this.isAssociation(element) && !!userToken?.functionsRequiringEmailTransmission?.enabled
      && element.owner.loginId !== userToken.username && element.state === 'WIP'
      && canReceiveOwnership('roles-of-owner', element.owner, userToken);
  }

  requestOwnershipTransfer(item: CcListEntry, $event?) {
    if (!!$event) {
      $event.preventDefault();
      $event.stopPropagation();
    }

    this.busy.set(true);
    this.mailService.requestCcOwnershipTransfer(item.type, item.manifestId).subscribe(_ => {
      this.busy.set(false);
      this.snackBar.open('Request Sent', '', {
        duration: 3000,
      });
    }, error => {
      this.busy.set(false);
    });
  }

  isAssociation(element: CcListEntry) {
    return element.type.toUpperCase() === 'ASCC' || element.type.toUpperCase() === 'BCC';
  }

  openTransferDialog(item: CcListEntry, $event) {
    if (!this.isEditable(item)) {
      return;
    }

    if (!!$event) {
      $event.preventDefault();
      $event.stopPropagation();
    }

    const dialogConfig = new MatDialogConfig();
    dialogConfig.width = window.innerWidth + 'px';
    dialogConfig.data = { roles: transferDialogRoles('roles-of-owner', this.auth.getUserToken()) };
    const dialogRef = this.dialog.open(TransferOwnershipDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe((result: AccountList) => {
      if (result) {
        this.service.transferOwnership(item.type, item.manifestId, result.loginId).subscribe(_ => {
          this.snackBar.open('Transferred', '', {
            duration: 3000,
          });
          this.view().reload();
        });
      }
    });
  }

  openTransferDialogMultiple() {
    if (this.selection.selected.length === 0) {
      return;
    }

    const dialogConfig = new MatDialogConfig();
    dialogConfig.width = window.innerWidth + 'px';
    dialogConfig.data = { roles: transferDialogRoles('roles-of-owner', this.auth.getUserToken()) };
    const dialogRef = this.dialog.open(TransferOwnershipDialogComponent, dialogConfig);

    dialogRef.afterClosed().subscribe((result: AccountList) => {
      if (result) {
        this.service.transferOwnershipOnList(this.selection.selected, result.loginId).subscribe(_ => {
          this.snackBar.open('Transferred', '', {
            duration: 3000,
          });
          this.view().reload();
        });
      }
    });
  }

  multipleUpdate(action: string) {
    if (this.selection.selected.length === 0) {
      return;
    }
    const dialogConfig = this.confirmDialogService.newConfig();
    let notiMsg = 'Updated';
    let toState = action;
    let actionType = 'Update';

    switch (action) {
      case 'WIP':
      case 'Draft':
      case 'QA':
      case 'Candidate':
      case 'Production':
        dialogConfig.data.header = 'Update state to \'' + action + '\'?';
        dialogConfig.data.content = ['Are you sure you want to update the state to \'' + action + '\'?'];
        dialogConfig.data.action = 'Update';
        break;
      case 'Delete':
        toState = 'Deleted';
        notiMsg = 'Deleted';
        actionType = 'Delete';
        dialogConfig.data.header = action + ' Core ' + (this.selection.selected.length > 1 ? 'Components' : 'Component') + '?';
        dialogConfig.data.content = [
          'Are you sure you want to ' + action.toLowerCase() + ' selected Core ' + (this.selection.selected.length > 1 ? 'Components' : 'Component') + '?'
        ];
        dialogConfig.data.action = action;
        break;
      case 'Restore':
        toState = 'WIP';
        notiMsg = 'Restored';
        actionType = 'Restore';
        dialogConfig.data.header = action + ' Core ' + (this.selection.selected.length > 1 ? 'Components' : 'Component') + '?';
        dialogConfig.data.content = [
          'Are you sure you want to ' + action.toLowerCase() + ' selected Core ' + (this.selection.selected.length > 1 ? 'Components' : 'Component') + '?'
        ];
        dialogConfig.data.action = action;
        break;
      case 'Purge':
        toState = 'Purge';
        notiMsg = 'Purged';
        actionType = 'Purge';
        dialogConfig.data.header = action + ' Core ' + (this.selection.selected.length > 1 ? 'Components' : 'Component') + '?';
        dialogConfig.data.content = [
          'Are you sure you want to ' + action.toLowerCase() + ' selected Core ' + (this.selection.selected.length > 1 ? 'Components' : 'Component') + '?'
        ];
        dialogConfig.data.action = action;
        break;
      default:
        return false;
    }

    if (actionType === 'Update' && toState !== 'WIP' &&
      this.selection.selected.some(item => !item.namespaceId)) {
      this.snackBar.open('Namespace is required for all selected components before moving to Draft/QA.', '', {
        duration: 3000
      });
      return;
    }

    const executeAction = (comments?: { [key: string]: string }, projectFieldOptionOverrides?: { [key: string]: string }) => {
      this.busy.set(true);
      let call;
      switch (actionType) {
        case 'Update':
          call = this.service.updateState(this.selection.selected, toState, comments, projectFieldOptionOverrides);
          break;
        case 'Delete':
          call = this.service.delete(this.selection.selected);
          break;
        case 'Restore':
          call = this.service.restore(this.selection.selected);
          break;
        case 'Purge':
          call = this.service.purge(this.selection.selected);
          break;
      }
      call.subscribe(_ => {
        this.busy.set(false);
        this.snackBar.open(notiMsg, '', {
          duration: 3000
        });
        this.selection.clear();
        this.view().reload();
      }, err => {
        this.busy.set(false);
        throw err;
      });
    };

    const openConfirmDialog = () => {
      this.confirmDialogService.open(dialogConfig).afterClosed()
          .subscribe(result => {
            if (!result) {
              return;
            }

            executeAction();
          });
    };

    if (actionType === 'Update') {
      // When the GitHub integration is enabled and at least one selected component undergoes a
      // Draft -> Candidate or Candidate -> WIP transition, a dedicated dialog shows those
      // components' linked GitHub issues (and pre-fills per-component
      // GitHub status posts for the user to edit); otherwise the generic confirm dialog runs unchanged (issue #1533).
      // Either way, the confirm still updates ALL selected components.
      this.githubService.getStatus()
          .pipe(take(1), catchError(() => of({ enabled: false, connected: false } as GithubStatus)))
          .subscribe(status => {
            const eligibleRows = this.selection.selected.filter(item => usesStateChangeDialog(item.state, toState));
            if (status.enabled && eligibleRows.length > 0) {
              const targets = eligibleRows.map(item => ({
                ccType: item.type.toLowerCase(),
                manifestId: item.manifestId,
                name: item.den || item.name,
                state: item.state
              }));
              this.dialog.open(StateChangeDialogComponent, {
                data: {
                  header: dialogConfig.data.header,
                  content: dialogConfig.data.content,
                  actionLabel: dialogConfig.data.action,
                  toState,
                  targets
                },
                autoFocus: false
              }).afterClosed().subscribe((result: StateChangeDialogResult | undefined) => {
                if (!result || !result.confirmed) {
                  return;
                }
                executeAction(result.comments, result.fieldOptionOverrides);
              });
            } else {
              openConfirmDialog();
            }
          });
    } else {
      openConfirmDialog();
    }
  }

  exportStandaloneSchemas(expressionOption: 'XML' | 'JSON' = 'XML') {
    if (this.selection.selected.length === 0) {
      return;
    }

    this.busy.set(true);
    const expressionVersion = (expressionOption === 'JSON') ? '2020-12' : undefined;
    this.service.exportStandaloneSchemas(this.selection.selected, expressionOption, expressionVersion).subscribe(resp => {
      saveAsBlobResponse(resp);
      this.busy.set(false);
    }, err => {
      this.busy.set(false);
    });
  }

  hasCreatePermission(): boolean {
    const userToken = this.auth.getUserToken();
    if (this.releaseChoice.release?.state !== 'Published') {
      return false;
    }
    if (userToken.roles.includes('developer')) {
      if (!this.releaseChoice.release?.workingRelease) {
        return false;
      }
    } else {
      if (this.releaseChoice.release?.workingRelease) {
        return false;
      }
    }
    return true;
  }

  createAcc() {
    this.busy.set(true);
    this.nodeService.createAcc(this.releaseChoice.release?.releaseId).subscribe(resp => {
      this.busy.set(false);
      this.snackBar.open('Created', '', {
        duration: 3000,
      });

      return this.router.navigateByUrl('/core_component/acc/' + resp.manifestId);
    }, err => {
      this.busy.set(false);
      throw err;
    });
  }

  createAsccp() {
    this.busy.set(true);

    const dialogRef = this.dialog.open(CreateAsccpDialogComponent, {
      data: {
        libraryId: this.libraryChoice.library?.libraryId,
        releaseId: this.releaseChoice.release?.releaseId,
        action: 'create',
        workingRelease: !!this.releaseChoice.release?.workingRelease
      },
      width: '100%',
      maxWidth: '100%',
      height: '100%',
      maxHeight: '100%',
      autoFocus: false
    });

    dialogRef.afterClosed().subscribe(roleOfAcc => {
      if (!roleOfAcc || !roleOfAcc.manifestId || !roleOfAcc.objectClassTerm) {
        this.busy.set(false);
        return;
      }

      const initialPropertyTerm = roleOfAcc.objectClassTerm;
      this.nodeService.createAsccp(this.releaseChoice.release?.releaseId, roleOfAcc.manifestId, initialPropertyTerm)
          .subscribe(resp => {
            this.busy.set(false);
            this.snackBar.open('Created', '', {
              duration: 3000,
            });

            return this.router.navigateByUrl('/core_component/asccp/' + resp.manifestId);
          }, err => {
            this.busy.set(false);
            throw err;
          });
    });
  }

  createBccp() {
    this.busy.set(true);

    const dialogRef = this.dialog.open(CreateBccpDialogComponent, {
      data: {
        libraryId: this.libraryChoice.library?.libraryId,
        releaseId: this.releaseChoice.release?.releaseId,
        action: 'create',
        workingRelease: !!this.releaseChoice.release?.workingRelease
      },
      width: '100%',
      maxWidth: '100%',
      height: '100%',
      maxHeight: '100%',
      autoFocus: false
    });

    dialogRef.afterClosed().subscribe(bdtManifestId => {
      if (!bdtManifestId) {
        this.busy.set(false);
        return;
      }

      this.nodeService.createBccp(this.releaseChoice.release?.releaseId, bdtManifestId)
          .subscribe(resp => {
            this.busy.set(false);
            this.snackBar.open('Created', '', {
              duration: 3000,
            });

            return this.router.navigateByUrl('/core_component/bccp/' + resp.manifestId);
          }, err => {
            this.busy.set(false);
            throw err;
          });
    });
  }

  createBOD() {
    if (!this.releaseChoice.release?.workingRelease) {
      return;
    }
    this.busy.set(true);

    const dialogRef = this.dialog.open(CreateBodDialogComponent, {
      data: {
        libraryId: this.libraryChoice.library?.libraryId,
        releaseId: this.releaseChoice.release?.releaseId,
        workingRelease: true,
        action: 'create',
      },
      width: '100%',
      maxWidth: '100%',
      height: '100%',
      maxHeight: '100%',
      autoFocus: false
    });

    dialogRef.afterClosed().subscribe(pair => {
      if (!pair) {
        this.busy.set(false);
        return;
      }

      this.nodeService.createBOD(pair.verbManifestIdList, pair.nounManifestIdList)
          .subscribe(resp => {
            this.busy.set(false);
            if (resp.manifestIdList.length === 1) {
              this.snackBar.open('A new BOD created.', '', {
                duration: 3000,
              });
            } else {
              this.snackBar.open(resp.manifestIdList.length + ' new BODs created.', '', {
                duration: 3000,
              });
            }

            this.view().reload();
          }, err => {
            this.busy.set(false);
            throw err;
          });
    });
  }

  createVerb() {
    const dialogRef = this.dialog.open(CreateVerbDialogComponent, {
      data: {
        libraryId: this.libraryChoice.library?.libraryId,
        releaseId: this.releaseChoice.release?.releaseId,
        action: 'create',
        workingRelease: !!this.releaseChoice.release?.workingRelease
      },
      width: '100%',
      maxWidth: '100%',
      height: '100%',
      maxHeight: '100%',
      autoFocus: false
    });

    dialogRef.afterClosed().subscribe(roleOfAcc => {
      if (!roleOfAcc || !roleOfAcc.manifestId || !roleOfAcc.objectClassTerm) {
        this.busy.set(false);
        return;
      }

      this.busy.set(true);
      this.nodeService.createVerb(roleOfAcc.manifestId)
          .pipe(finalize(() => {
            this.busy.set(false);
          })).subscribe(resp => {
        return this.router.navigateByUrl('/core_component/asccp/' + resp.basedVerbAsccpManifestId);
      });
    });
  }

  isInitialRevision(ccList: CcListEntry): boolean {
    return !!ccList && ccList.log.revisionNum === 1;
  }

  canToolbarAction(action: string) {
    if (this.selection.selected.length === 0) {
      return false;
    }
    switch (action) {
      case 'WIP':
        return this.selection.selected.filter(e => {
          if (['Draft', 'QA', 'Candidate'].indexOf(e.state) > -1 && e.owner.loginId === this.currentUser) {
            return e;
          }
        }).length === this.selection.selected.length;
      case 'Draft':
        return this.selection.selected.filter(e => {
          if (e.state === 'WIP' && e.owner.loginId === this.currentUser && e.release.releaseNum === this.workingRelease.releaseNum) {
            return e;
          }
        }).length === this.selection.selected.length;
      case 'QA':
        return this.selection.selected.filter(e => {
          if (e.state === 'WIP' && e.owner.loginId === this.currentUser && e.release.releaseNum !== this.workingRelease.releaseNum) {
            return e;
          }
        }).length === this.selection.selected.length;
      case 'Transfer':
        return this.selection.selected.filter(e => {
          if (e.state === 'WIP' && e.owner.loginId === this.currentUser) {
            return e;
          }
        }).length === this.selection.selected.length;
      case 'Candidate':
        return this.selection.selected.filter(e => {
          if (e.state === 'Draft' && e.owner.loginId === this.currentUser && e.release.releaseNum === this.workingRelease.releaseNum) {
            return e;
          }
        }).length === this.selection.selected.length;
      case 'Production':
        return this.selection.selected.filter(e => {
          if (e.state === 'QA' && e.owner.loginId === this.currentUser && e.release.releaseNum !== this.workingRelease.releaseNum) {
            return e;
          }
        }).length === this.selection.selected.length;
      case 'Restore':
        return this.selection.selected.filter(e => {
          if (e.state === 'Deleted') {
            return e;
          }
        }).length === this.selection.selected.length;
      case 'Delete':
        return this.selection.selected.filter(e => {
          if (e.state === 'WIP' && e.owner.loginId === this.currentUser && this.isInitialRevision(e)) {
            return e;
          }
        }).length === this.selection.selected.length;
      case 'Purge':
        return this.selection.selected.filter(e => {
          if (e.state === 'Deleted') {
            return e;
          }
        }).length === this.selection.selected.length;
      case 'Export':
        return this.selection.selected.filter(e => {
          if (e.type === 'ASCCP') {
            return e;
          }
        }).length === this.selection.selected.length;
      default :
        return false;
    }
  }

  displayType(elem: CcListEntry): string {
    return (elem.type.toUpperCase() === 'DT') ? elem.dtType : elem.type;
  }
}
