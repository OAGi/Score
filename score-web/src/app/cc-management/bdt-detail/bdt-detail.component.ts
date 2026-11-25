import {CcSearchService, ccServerSearchOf} from '../domain/cc-server-search';
import { Component, ElementRef, HostListener, OnDestroy, OnInit, ViewChild, inject, ChangeDetectionStrategy } from '@angular/core';
import {MatChipInputEvent} from '@angular/material/chips';
import {MatSidenav} from '@angular/material/sidenav';
import {SidenavPageComponent} from '../../common/sidenav-page/sidenav-page.component';
import {MatTableDataSource} from '@angular/material/table';
import {catchError, finalize, switchMap, take} from 'rxjs/operators';
import {ActivatedRoute, ParamMap, Router} from '@angular/router';
import {AgencyIdListSummary} from '../../agency-id-list-management/domain/agency-id-list';
import {AgencyIdListService} from '../../agency-id-list-management/domain/agency-id-list.service';
import {CodeListSummary} from '../../code-list-management/domain/code-list';
import {CodeListService} from '../../code-list-management/domain/code-list.service';
import {NamespaceSummary} from '../../namespace-management/domain/namespace';
import {NamespaceService} from '../../namespace-management/domain/namespace.service';
import {ReleaseService} from '../../release-management/domain/release.service';
import {MatDialog} from '@angular/material/dialog';
import {MatSnackBar} from '@angular/material/snack-bar';
import {
  CcFlatNode,
  CcFlatNodeDatabase,
  CcFlatNodeDataSource,
  CcFlatNodeDataSourceSearcher,
  DtFlatNode,
  DtScFlatNode
} from '../domain/cc-flat-tree';
import {CcTreeViewportComponent} from '../cc-tree-viewport/cc-tree-viewport.component';
import {CcTreeValidation, CcTreeValidationHost} from '../domain/cc-tree-validation';
import {ValidationService} from '../../validation/validation.service';
import {TreeViewportNodeKey} from '../../common/tree-viewport/tree-viewport.component';
import {CcNodeService} from '../domain/core-component-node.service';
import {GithubIntegrationService, GithubStatus} from '../domain/github-integration.service';
import {
  StateChangeDialogComponent,
  StateChangeDialogResult,
  usesStateChangeDialog
} from '../state-change-dialog/state-change-dialog.component';
import {
  CANCEL_REVISION_TO_STATE,
  cancelRevisionContent,
  cancelRevisionHeader
} from '../state-change-dialog/cancel-revision-dialog';
import {
  CcAccNodeInfo,
  CcAsccpNodeInfo,
  CcBccpNodeInfo,
  CcBdtPriRestri,
  CcDtNodeInfo,
  CcDtScNodeInfo,
  CcNodeInfo,
  Comment,
  DtAwdPriDetails,
  DtDetails,
  DtPrimitiveAware,
  DtScAwdPriDetails,
  EntityType,
  EntityTypes,
  OagisComponentType,
  OagisComponentTypes
} from '../domain/core-component-node';
import {AuthService} from '../../authentication/auth.service';
import {CommentControl} from '../domain/comment-component';
import {forkJoin, of, ReplaySubject, Subscription} from 'rxjs';
import {Location} from '@angular/common';
import {ConfirmDialogService} from '../../common/confirm-dialog/confirm-dialog.service';
import {SearchOptionsService} from '../search-options-dialog/domain/search-options-service';
import {SearchOptionsDialogComponent} from '../search-options-dialog/search-options-dialog.component';
import {Clipboard} from '@angular/cdk/clipboard';
import {initFilter, loadBooleanProperty, saveBooleanProperty, trim} from '../../common/utility';
import {RxStompService} from '../../common/score-rx-stomp';
import {Message} from '@stomp/stompjs';
import {ShortTag, Tag} from '../../tag-management/domain/tag';
import {TagService} from '../../tag-management/domain/tag.service';
import {EditTagsDialogComponent} from '../../tag-management/edit-tags-dialog/edit-tags-dialog.component';
import { FormControl, FormsModule } from '@angular/forms';
import {FindUsagesDialogComponent} from '../find-usages-dialog/find-usages-dialog.component';
import {PreferencesInfo} from '../../settings-management/settings-preferences/domain/preferences';
import {SettingsPreferencesService} from '../../settings-management/settings-preferences/domain/settings-preferences.service';
import {Title} from '@angular/platform-browser';
import {setAppTitleIfPresent} from '../../common/app-title.strategy';
import {CardinalityDecorator} from '../../common/tree-viewport/cardinality-decorator';
import {TreeNodeDecorator} from '../../common/tree-viewport/tree-decorator';
import {ccNodeUrl} from '../domain/cc-node-url';
import { TreeDetailComponent } from '../../common/tree-detail/tree-detail.component';
import { TreeSettingsButtonComponent } from '../../common/tree-settings-button/tree-settings-button.component';
import {MatButton} from '@angular/material/button';
import {MatMenu, MatMenuItem, MatMenuTrigger} from '@angular/material/menu';
import {MatCheckbox} from '@angular/material/checkbox';
import {MatDivider} from '@angular/material/list';
import {MatIcon} from '@angular/material/icon';
import { BdtPanelComponent } from '../detail-panels/bdt-panel.component';
import { ValueDomainComponent } from '../detail-panels/value-domain.component';
import { BdtScPanelComponent } from '../detail-panels/bdt-sc-panel.component';
import { ValidationPanelComponent } from '../../common/validation-panel/validation-panel.component';

@Component({
    selector: 'score-bccp-detail',
    templateUrl: './bdt-detail.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./bdt-detail.component.css'],
    imports: [SidenavPageComponent, TreeDetailComponent, TreeSettingsButtonComponent, MatButton, MatMenu, MatMenuItem, MatCheckbox, FormsModule, CcTreeViewportComponent, MatDivider, MatMenuTrigger, MatIcon, BdtPanelComponent, ValueDomainComponent, BdtScPanelComponent, ValidationPanelComponent]
})
export class BdtDetailComponent implements OnInit, OnDestroy, DtPrimitiveAware, CcTreeValidationHost {

  private ccSearchService = inject(CcSearchService);
  private service = inject(CcNodeService);
  protected githubService = inject(GithubIntegrationService);
  private codeListService = inject(CodeListService);
  private agencyIdListservice = inject(AgencyIdListService);
  private searchOptionsService = inject(SearchOptionsService);
  private releaseService = inject(ReleaseService);
  private snackBar = inject(MatSnackBar);
  private validationService = inject(ValidationService);
  private host = inject(ElementRef<HTMLElement>);
  private namespaceService = inject(NamespaceService);
  private dialog = inject(MatDialog);
  private confirmDialogService = inject(ConfirmDialogService);
  private preferencesService = inject(SettingsPreferencesService);
  private tagService = inject(TagService);
  private titleService = inject(Title);
  private location = inject(Location);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private auth = inject(AuthService);
  private stompService = inject(RxStompService);
  private clipboard = inject(Clipboard);

  protected readonly trim = trim;

  title: string;
  manifestId: number;
  type = 'DT';
  isUpdating: boolean;
  componentTypes: OagisComponentType[] = OagisComponentTypes;
  entityTypes: EntityType[] = EntityTypes;

  rootNode: DtFlatNode;
  dataSource: CcFlatNodeDataSource<CcFlatNode>;
  searcher: CcFlatNodeDataSourceSearcher<CcFlatNode>;

  prevDtDetails: DtDetails;
  selectedNode: CcFlatNode;
  cursorNode: CcFlatNode;

  workingRelease = false;
  namespaces: NamespaceSummary[] = [];
  tags: Tag[] = [];
  commentControl: CommentControl;

  namespaceListFilterCtrl: FormControl = new FormControl();
  filteredNamespaceList: ReplaySubject<NamespaceSummary[]> = new ReplaySubject<NamespaceSummary[]>(1);

  initialExpandDepth = 10;

  primitiveTypeList = ['Primitive', 'Code List', 'Agency ID List'];

  selectedValueDomain: any;

  codeLists: CodeListSummary[] = [];
  agencyIdLists: AgencyIdListSummary[] = [];

  restrictionDataSource = new MatTableDataSource<any>();

  contextMenuItem: CcFlatNode;
  /** What this page knows about its last validation; it is not saved anywhere. */
  validation = new CcTreeValidation(this, this.validationService, this.snackBar);

  scrollToNode(node: CcFlatNode, offset: number) {
    this.treeViewport.scrollToNode(node, offset);
  }

  get element(): HTMLElement {
    return this.host.nativeElement;
  }

  @ViewChild(SidenavPageComponent, {static: true}) sidenavPage: SidenavPageComponent;

  get sidenav(): MatSidenav {
    return this.sidenavPage.sidenav;
  }
  @ViewChild(CcTreeViewportComponent, {static: true}) treeViewport: CcTreeViewportComponent;

  preferencesInfo: PreferencesInfo;
  HIDE_PROHIBITED_PROPERTY_KEY = 'CC-Settings-Hide-Prohibited';

  /** Shows the cardinality of the nodes, unless the user hides it. */
  readonly cardinality = new CardinalityDecorator<CcFlatNode>(
    {userToken: () => this.auth.getUserToken(), key: 'CC-Settings-Hide-Cardinality'});

  /** What the tree shows besides the names of the nodes, in this order. */
  readonly decorators: TreeNodeDecorator<CcFlatNode>[] = [...this.validation.decorators, this.cardinality];

  get hideProhibited(): boolean {
    return this.dataSource.hideProhibited;
  }

  set hideProhibited(hideProhibited: boolean) {
    this.dataSource.hideProhibited = hideProhibited;
    saveBooleanProperty(this.auth.getUserToken(), this.HIDE_PROHIBITED_PROPERTY_KEY, hideProhibited);
  }

  private redirectToDataTypeList() {
    this.isUpdating = false;
    this.snackBar.open('The requested DT is unavailable.', '', {
      duration: 3000,
    });
    this.router.navigateByUrl('/data_type');
  }

  /** The WebSocket topic of the component shown; replaced when another one is loaded and dropped when the page is left. */
  private eventSubscription: Subscription;

  ngOnDestroy() {
    this.eventSubscription?.unsubscribe();
  }

  ngOnInit() {
    this.commentControl = new CommentControl(this.sidenav, this.service);

    this.isUpdating = true;
    this.route.paramMap.pipe(
      switchMap((params: ParamMap) => {
        this.manifestId = parseInt(params.get('manifestId'), 10);
        return forkJoin([
          this.service.getGraphNode(this.type, this.manifestId),
          this.service.getDtDetails(this.manifestId),
          this.tagService.getTags(),
          this.preferencesService.load(this.auth.getUserToken())
        ]);
      })).subscribe(([ccGraph, dtDetails, tags, preferencesInfo]) => {
      if (!dtDetails) {
        this.redirectToDataTypeList();
        return;
      }

      this.namespaceService.getNamespaceSummaries(dtDetails.library.libraryId).subscribe(namespaces => {
        this.namespaces = namespaces;
        initFilter(this.namespaceListFilterCtrl, this.filteredNamespaceList,
          this.getSelectableNamespaces(), (e) => e.uri);
      });

      if (dtDetails.log.revisionNum > 1) {
        this.service.getPrevDtDetails(this.manifestId)
            .subscribe(prevDtDetails => {
              this.prevDtDetails = prevDtDetails;
            }, err => {
              if (err.status === 404) {
                // ignore
              } else {
                throw err;
              }
            });
      }

      this.tags = tags;
      this.preferencesInfo = preferencesInfo;
      setAppTitleIfPresent(this.titleService, dtDetails.den, 'Data Type');

      // subscribe an event
      this.eventSubscription?.unsubscribe();
      this.eventSubscription = this.stompService.watch('/topic/dt/' + this.manifestId).subscribe((message: Message) => {
        const data = JSON.parse(message.body);
        if (data.properties.actor !== this.currentUser) {
          let noti;
          if (data.action === 'UpdateDetail') {
            noti = 'BDT is updated by ' + data.properties.actor;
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

      const database = new CcFlatNodeDatabase<CcFlatNode>(ccGraph, 'DT', this.manifestId);
      this.dataSource = new CcFlatNodeDataSource<CcFlatNode>(database, this.service);
      this.searcher = new CcFlatNodeDataSourceSearcher<CcFlatNode>(this.dataSource, database, ccServerSearchOf(this.ccSearchService));
      this.dataSource.init();
      this.cardinality.restore();
      this.dataSource.hideProhibited = loadBooleanProperty(this.auth.getUserToken(), this.HIDE_PROHIBITED_PROPERTY_KEY, true);

      this.workingRelease = dtDetails.release.workingRelease;

      this.rootNode = this.dataSource.data[0] as DtFlatNode;
      this.rootNode.access = dtDetails.access;
      this.rootNode.state = dtDetails.state;
      this.rootNode.reset();
      this.seedRootDetail(dtDetails);

      // The value-domain pickers only need these to list their options, so the panel does not wait for them.
      forkJoin([
        this.codeListService.getCodeListSummaries(dtDetails.release.releaseId),
        this.agencyIdListservice.getAgencyIdListSummaries(dtDetails.release.releaseId),
      ]).subscribe(([codeLists, agencyIdLists]) => {
        this.codeLists = codeLists;
        this.agencyIdLists = agencyIdLists;
      });

      // Issue #1254
      // Initial expanding by the query path
      const url = this.router.url;
      const manifestId = this.manifestId.toString();
      const queryPath = url.substring(url.indexOf(manifestId) + manifestId.length + 1);

      if (!!queryPath) {
        this.goToPath(queryPath);
      } else {
        this.onClick(this.dataSource.data[0]);
      }

      this.isUpdating = false;
    }, err => {
      this.isUpdating = false;
      if (err.status === 404) {
        this.redirectToDataTypeList();
        return;
      }
      const errorMessage = (err.status === 403) ?
        'You do not have access permission.' : 'Something\'s wrong.';
      this.snackBar.open(errorMessage, '', {
        duration: 3000
      });
      if (err.status === 403) {
        this.router.navigateByUrl('/data_type');
      }
    });
  }

  /* The root node is the DT itself, so its detail is built from the already fetched DT without another request. */
  private seedRootDetail(dtDetails: DtDetails) {
    this.rootNode.detail = new CcDtNodeInfo(this.rootNode as DtFlatNode, dtDetails);
  }

  goToPath(path: string) {
    let curNode = this.dataSource.data[0];
    let idx = 0;
    path.split('/')
      .map(e => decodeURI(e))
      .map(e => e.replace(new RegExp('\\s', 'g'), '')).forEach(nodeName => {
      for (const node of this.dataSource.data.slice(idx)) {
        if (node.name.replace(new RegExp('\\s', 'g'), '') === nodeName) {
          this.dataSource.expand(node);
          curNode = node;
          break;
        }
        idx++;
      }
    });

    this.onClick(curNode);
    this.treeViewport.scrollToNode(curNode, 500);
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

  isInvalidState(node: CcFlatNode): boolean {
    if (!node) {
      return false;
    }

    if (!(node instanceof DtFlatNode) || !node.detail) {
      return false;
    }

    const detail = node.detail as CcDtNodeInfo;
    return detail.basedBdtState === 'Deleted';
  }

  copyPath(node: CcFlatNode) {
    if (!node) {
      return;
    }

    const delimiter = this.preferencesInfo.viewSettingsInfo.treeSettings.delimiter;
    let queryPath = node.queryPath;
    queryPath = queryPath.replaceAll('/', delimiter);

    this.clipboard.copy(queryPath);
    this.snackBar.open('Copied to clipboard', '', {
      duration: 3000
    });
  }

  copyLink(node: CcFlatNode, $event?) {
    if ($event) {
      $event.preventDefault();
      $event.stopPropagation();
    }

    if (!node) {
      return;
    }

    const url = window.location.href;
    const manifestId = this.manifestId.toString();
    const idIdx = url.indexOf(manifestId);
    const queryPath = url.substring(0, idIdx + manifestId.length) + '/' + node.queryPath;

    this.clipboard.copy(queryPath);
    this.snackBar.open('Copied to clipboard', '', {
      duration: 3000
    });
  }

  reload(snackMsg?: string) {
    let selectedNodeManifestId;
    if (this.selectedNode) {
      selectedNodeManifestId = this.selectedNode.manifestId;
      this.selectedNode = undefined;
    }
    const expandedNodes = this.dataSource.data.filter(e => e.expanded);
    const hideProhibited = this.dataSource.hideProhibited;

    this.isUpdating = true;
    forkJoin([
      this.service.getDtDetails(this.manifestId),
      this.service.getGraphNode(this.rootNode.type, this.manifestId)
    ]).subscribe(([dtDetails, ccGraph]) => {
      this.validation.markStale();
      const database = new CcFlatNodeDatabase<CcFlatNode>(ccGraph, 'DT', this.manifestId);
      this.dataSource = new CcFlatNodeDataSource<CcFlatNode>(database, this.service);
      this.searcher = new CcFlatNodeDataSourceSearcher<CcFlatNode>(this.dataSource, database, ccServerSearchOf(this.ccSearchService));
      this.dataSource.init();
      this.dataSource.hideProhibited = hideProhibited;

      this.workingRelease = dtDetails.release.workingRelease;

      this.rootNode = this.dataSource.data[0] as DtFlatNode;
      this.rootNode.access = dtDetails.access;
      this.rootNode.state = dtDetails.state;
      this.rootNode.reset();
      this.seedRootDetail(dtDetails);

      this.onClick(this.dataSource.data[0]);

      // recover the tree expansion status
      for (const expandedNode of expandedNodes) {
        for (const datum of this.dataSource.data) {
          if (expandedNode.manifestId === datum.manifestId && !this.dataSource.isExpanded(datum)) {
            this.dataSource.toggle(datum);
            break;
          }
        }
      }
      // recover the selected node.
      if (!!selectedNodeManifestId) {
        for (const datum of this.dataSource.data) {
          if (datum.manifestId === selectedNodeManifestId) {
            this.onClick(datum);
            break;
          }
        }
      }

      // Recover the state of 'Hide Cardinality'; 'Hide Prohibited' was carried over above.
      this.cardinality.restore();

      if (snackMsg) {
        this.snackBar.open(snackMsg, '', {duration: 3000});
      }
      this.isUpdating = false;
    }, err => {
      this.isUpdating = false;
    });
  }

  getLevel = (node: CcFlatNode) => node.level;
  isExpandable = (node: CcFlatNode) => node.expandable;
  hasChild = (_: number, _nodeData: CcFlatNode) => _nodeData.expandable;

  get state(): string {
    return (!!this.rootNode) ? this.rootNode.state : '';
  }

  get access(): string {
    return (!!this.rootNode) ? this.rootNode.access : '';
  }

  hasRevision(): boolean {
    return !!this.prevDtDetails;
  }

  isEditable(): boolean {
    return this.state === 'WIP' && this.access === 'CanEdit';
  }

  onClick(node: CcFlatNode, $event?: MouseEvent) {
    if (!!$event) {
      $event.preventDefault();
      $event.stopPropagation();
    }

    this.commentControl.closeCommentSlide();
    this.dataSource.loadDetail(node, (detail: CcNodeInfo) => {
      if (detail instanceof DtFlatNode || detail instanceof DtScFlatNode) {
        detail = detail.detail;
      }
      if (detail instanceof CcDtNodeInfo) {
        (node.detail as CcDtNodeInfo).update(this);
        this.restrictionDataSource.data = (node.detail as CcDtNodeInfo).valueDomains;
      } else {
        (node.detail as CcDtScNodeInfo).update(this);
        this.restrictionDataSource.data = (node.detail as CcDtScNodeInfo).valueDomains;
      }

      this.selectedNode = node;
      this.cursorNode = node;
    });
  }

  sort(list: CcBdtPriRestri[], idColumn: string): CcBdtPriRestri[] {
    return list.sort((a, b) => {
      if (a.type === b.type) {
        let aId, bId;
        if (idColumn === 'bdtPriRestriId') {
          aId = a.bdtPriRestriId;
          bId = b.bdtPriRestriId;
        } else {
          aId = a.bdtScPriRestriId;
          bId = b.bdtScPriRestriId;
        }
        if (aId === bId) {
          return 0;
        }
        if (aId === undefined) {
          return 1;
        }
        if (bId === undefined) {
          return -1;
        }
        return (aId - bId) < 0 ? -1 : 1;
      } else {
        const pA = ('Primitive' === a.type) ? 0 : (('CodeList' === a.type) ? 1 : 2);
        const pB = ('Primitive' === b.type) ? 0 : (('CodeList' === b.type) ? 1 : 2);
        return pA - pB;
      }
    });
  }

  select(row: any) {
    this.selectedValueDomain = row;
  }

  toggleValueDomain(row: any) {
    if (this.isSelected(row)) {
      this.selectedValueDomain = undefined;
    } else {
      this.select(row);
    }
  }

  isSelected(row: any) {
    return this.selectedValueDomain === row;
  }

  /* For type casting of detail property */
  isAccDetail(node?: CcFlatNode): boolean {
    if (!node) {
      node = this.selectedNode;
    }
    return (node !== undefined) && (node.type.toUpperCase() === 'ACC');
  }

  asAccDetail(node?: CcFlatNode): CcAccNodeInfo {
    if (!node) {
      node = this.selectedNode;
    }
    return node.detail as CcAccNodeInfo;
  }

  isAsccpDetail(node?: CcFlatNode): boolean {
    if (!node) {
      node = this.selectedNode;
    }
    return (node !== undefined) && (node.type.toUpperCase() === 'ASCCP');
  }

  asAsccpDetail(node?: CcFlatNode): CcAsccpNodeInfo {
    if (!node) {
      node = this.selectedNode;
    }
    return node.detail as CcAsccpNodeInfo;
  }

  isBccpDetail(node?: CcFlatNode): boolean {
    if (!node) {
      node = this.selectedNode;
    }
    return (node !== undefined) && (node.type.toUpperCase() === 'BCCP');
  }

  asBccpDetail(node?: CcFlatNode): CcBccpNodeInfo {
    if (!node) {
      node = this.selectedNode;
    }
    return node.detail as CcBccpNodeInfo;
  }

  isBdtDetail(node?: CcFlatNode): boolean {
    if (!node) {
      node = this.selectedNode;
    }
    return (node !== undefined) && (node.type.toUpperCase() === 'DT');
  }

  asBdtDetail(node?: CcFlatNode): CcDtNodeInfo {
    if (!node) {
      node = this.selectedNode;
    }
    return node.detail as CcDtNodeInfo;
  }

  isDtScDetail(node?: CcFlatNode): boolean {
    if (!node) {
      node = this.selectedNode;
    }
    return (node !== undefined) && (node.type.toUpperCase() === 'DT_SC');
  }

  asDtScDetail(node?: CcFlatNode): CcDtScNodeInfo {
    if (!node) {
      node = this.selectedNode;
    }
    return node.detail as CcDtScNodeInfo;
  }

  get isChanged() {
    return !!this.dataSource && this.dataSource.getChanged().length > 0;
  }

  openInNewTab(url: string) {
    window.open(url, '_blank');
  }

  copyToDefinition(text: string) {
    this.asBdtDetail(this.rootNode).definition = text;
    this.snackBar.open('Copied to definition', '', {
      duration: 3000
    });
  }

  _updateDetails(details: CcFlatNode[]) {
    this.isUpdating = true;
    this.service.updateNodes(details)
      .pipe(finalize(() => {
        this.isUpdating = false;
      }))
      .subscribe(_ => {
        this.dataSource.resetChanged();

        this.snackBar.open('Updated', '', {
          duration: 3000,
        });
      }, err => {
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

      this.updateDetails();
    }
  }

  get updateDisabled(): boolean {
    return this.state !== 'WIP' || this.access !== 'CanEdit' || !this.isChanged || this.isUpdating;
  }

  updateDetails() {
    if (this.updateDisabled) {
      return;
    }

    const details = this.dataSource.getChanged();
    let emptyDefinition = false;
    let emptyNamespace = false;
    let emptyQualifier = false;
    let emptyPropertyTerm = false;
    let emptyValueDomain = false;
    for (const detail of details) {
      if (detail.type.toUpperCase() === 'DT') {
        if (this.hasUnselectedValueDomain(this.asBdtDetail(detail).dtAwdPriList)) {
          emptyValueDomain = true;
        }
        if (!this.asBdtDetail(detail).definition || this.asBdtDetail(detail).definition.length === 0) {
          emptyDefinition = true;
        }
        if (!this.asBdtDetail(detail).namespaceId) {
          emptyNamespace = true;
        }
        const hasBasedDTQualifier = this.asBdtDetail(detail).basedBdtDen.indexOf('_ ') !== -1;
        if (hasBasedDTQualifier && (!this.asBdtDetail(detail).qualifier || this.asBdtDetail(detail).qualifier.length === 0)) {
          emptyQualifier = true;
        }
      }
      if (detail.type.toUpperCase() === 'DT_SC') {
        if (this.hasUnselectedValueDomain(this.asDtScDetail(detail).dtScAwdPriList)) {
          emptyValueDomain = true;
        }
        if (!this.asDtScDetail(detail).definition || this.asDtScDetail(detail).definition.length === 0) {
          emptyDefinition = true;
        }
        if (!this.asDtScDetail(detail).propertyTerm || this.asDtScDetail(detail).propertyTerm.length === 0) {
          emptyPropertyTerm = true;
        }
      }
    }

    if (emptyQualifier) {
      this.snackBar.open('Qualifier is required', '', {
        duration: 3000,
      });
      return;
    }

    if (emptyPropertyTerm) {
      this.snackBar.open('Property Term is required', '', {
        duration: 3000,
      });
      return;
    }

    if (emptyNamespace) {
      this.snackBar.open('Namespace is required', '', {
        duration: 3000,
      });
      return;
    }

    if (emptyValueDomain) {
      this.snackBar.open('Select a Code List or Agency ID List for every Value Domain', '', {
        duration: 3000,
      });
      return;
    }

    if (emptyDefinition) {
      const dialogConfig = this.confirmDialogService.newConfig();
      dialogConfig.data.header = 'Update without definitions.';
      dialogConfig.data.content = ['Are you sure you want to update this without definitions?'];
      dialogConfig.data.action = 'Update anyway';

      this.confirmDialogService.open(dialogConfig).afterClosed()
        .subscribe(result => {
          if (result) {
            this._updateDetails(details);
          }
        });
    } else {
      this._updateDetails(details);
    }
  }

  /** Whether a value domain row has neither a primitive nor a picked code list or agency ID list. */
  private hasUnselectedValueDomain(awdPriList: (DtAwdPriDetails | DtScAwdPriDetails)[]): boolean {
    return (awdPriList || []).some(e =>
        !e.xbt && !e.codeList?.codeListManifestId && !e.agencyIdList?.agencyIdListManifestId);
  }

  openSearchOptions() {
    const dialogRef = this.dialog.open(SearchOptionsDialogComponent, {
      data: {},
      width: '600px',
      autoFocus: false
    });

    dialogRef.afterClosed().subscribe(_ => {
    });
  }

  appendSc(node: CcFlatNode) {
    this.service.appendDtSc(this.rootNode.manifestId).subscribe(_ => {
      this.reload('Appended');
    });
  }

  canDiscard(node: CcFlatNode): boolean {
    if (!(node instanceof DtScFlatNode)) {
      return false;
    }
    return (node as DtScFlatNode).removeAble;
  }

  discardSc(node: CcFlatNode) {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Remove supplementary component?';
    dialogConfig.data.content = ['Are you sure you want to remove this supplementary component?'];
    dialogConfig.data.action = 'Remove anyway';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (!result) {
          return;
        }
        this.service.discardDtSc(node.manifestId).subscribe(_ => {
          this.reload('Removed');
        });
      });
  }

  _updateState(state: string) {
    if (!state) {
      return;
    }

    const header = 'Update state to \'' + state + '\'?';
    const content = ['Are you sure you want to update the state to \'' + state + '\'?'];
    const action = 'Update';

    // When the GitHub integration is enabled and the transition is Draft -> Candidate or
    // Candidate -> WIP, a dedicated dialog shows the linked GitHub issues (and pre-fills
    // the GitHub status post for the user to edit); otherwise the generic confirm dialog runs unchanged
    // (issue #1533).
    this.githubService.getStatus()
        .pipe(take(1), catchError(() => of({enabled: false, connected: false} as GithubStatus)))
        .subscribe(status => {
          if (status.enabled && usesStateChangeDialog(this.rootNode.state, state)) {
            const target = {
              ccType: 'dt',
              manifestId: this.rootNode.manifestId,
              name: this.rootNode.name,
              state: this.rootNode.state
            };
            this.dialog.open(StateChangeDialogComponent, {
              data: {header, content, actionLabel: action, toState: state, targets: [target]},
              autoFocus: false
            }).afterClosed()
                .pipe(
                    finalize(() => {
                      this.isUpdating = false;
                    })
                )
                .subscribe((result: StateChangeDialogResult | undefined) => {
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
                .pipe(
                    finalize(() => {
                      this.isUpdating = false;
                    })
                )
                .subscribe(result => {
                  if (!result) {
                    return;
                  }
                  this._doUpdateState(state);
                });
          }
        });
  }

  private _doUpdateState(state: string, comment?: string, projectFieldOptionOverride?: string) {
    this.service.updateState(this.rootNode.type, this.rootNode.manifestId, state, comment, projectFieldOptionOverride).subscribe({
      next: () => {
        this.snackBar.open('Updated', '', {duration: 3000});

        this.service.getDtDetails(this.manifestId).subscribe({
          next: dtDetails => this.afterStateChanged(dtDetails.state, dtDetails.access),
          error: err => console.error(err),
          complete: () => (this.isUpdating = false),
        });
      },
      error: err => {
        this.isUpdating = false;
        throw err;
      },
    });
  }

  updateState(state: string) {
    if (!state) {
      return;
    }
    const rootNode = this.dataSource.data[0];

    if (state !== 'WIP') {
      this.dataSource.loadDetail(rootNode, (detail) => {
        if (!this.asBdtDetail(detail).namespaceId) {
          this.snackBar.open('Namespace is required', '', {
            duration: 3000,
          });
          this.onClick(rootNode);
          return;
        } else {
          return this._updateState(state);
        }
      });
    } else {
      return this._updateState(state);
    }
  }

  afterStateChanged(state: string, access: string) {
    this.rootNode.state = state;
    this.rootNode.access = access;
    const root = this.dataSource.data[0];
    (root.detail as CcDtNodeInfo).state = state;
  }

  makeNewRevision() {
    const isDeveloper = this.userRoles.includes('developer');
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = (isDeveloper) ? 'Revise this DT?' : 'Amend this DT?';
    dialogConfig.data.content = [(isDeveloper) ? 'Are you sure you want to revise this DT?' : 'Are you sure you want to amend this DT?'];
    dialogConfig.data.action = (isDeveloper) ? 'Revise' : 'Amend';

    this.confirmDialogService.open(dialogConfig).afterClosed()
        .subscribe(result => {
          if (!result) {
            return;
          }

          this.isUpdating = true;
          this.service.makeNewRevision(this.rootNode.type, this.rootNode.manifestId).subscribe(_ => {
            forkJoin([
              this.service.getDtDetails(this.manifestId),
              this.service.getPrevDtDetails(this.manifestId),
            ]).subscribe(([dtDetails, prevDtDetails]) => {
              this.manifestId = dtDetails.dtManifestId;
              this.afterStateChanged(dtDetails.state, dtDetails.access);
              this.prevDtDetails = prevDtDetails;
              this.snackBar.open((isDeveloper) ? 'Revised' : 'Amended', '', {
                duration: 3000,
              });
              this.reload();
            });
          }, err => {
            this.isUpdating = false;
            throw err;
          });
        });
  }

  get userRoles(): string[] {
    const userToken = this.auth.getUserToken();
    return userToken.roles;
  }

  get currentUser(): string {
    const userToken = this.auth.getUserToken();
    return (userToken) ? userToken.username : undefined;
  }

  isWorkingRelease(): boolean {
    return this.workingRelease;
  }

  markAsDeleteNode(): void {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Delete core component?';
    dialogConfig.data.content = ['Are you sure you want to delete this core component?'];
    dialogConfig.data.action = 'Delete anyway';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (!result) {
          return;
        }
        this.isUpdating = true;
        this.service.updateState(this.type, this.manifestId, 'Deleted').subscribe({
          next: () => {
            this.snackBar.open('Deleted', '', {duration: 3000});
            this.router.navigateByUrl('/data_type');
          },
          error: err => {
            this.isUpdating = false;
            throw err;
          },
        });
      });
  }

  purgeNode(): void {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Purge this core component?';
    dialogConfig.data.content = ['Are you sure you want to purge this core component?'];
    dialogConfig.data.action = 'Purge';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (!result) {
          return;
        }
        this.isUpdating = true;
        this.service.purge(this.type, this.manifestId).subscribe({
          next: () => {
            this.snackBar.open('Purged', '', {duration: 3000});
            this.router.navigateByUrl('/data_type');
          },
          error: err => {
            this.isUpdating = false;
            throw err;
          },
        });
      });
  }

  restoreNode(): void {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Restore this core component?';
    dialogConfig.data.content = ['Are you sure you want to restore this core component?'];
    dialogConfig.data.action = 'Restore';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (!result) {
          return;
        }
        this.isUpdating = true;
        this.service.updateState(this.rootNode.type, this.rootNode.manifestId, 'WIP').subscribe({
          next: () => {
            this.snackBar.open('Restored', '', {duration: 3000});

            this.service.getDtDetails(this.manifestId).subscribe({
              next: dtDetails => this.afterStateChanged(dtDetails.state, dtDetails.access),
              error: err => console.error(err),
              complete: () => (this.isUpdating = false),
            });
          },
          error: err => {
            this.isUpdating = false;
            throw err;
          },
        });
      });
  }

  openCoreComponent(node: CcFlatNode) {
    const url = ccNodeUrl(node);
    if (url) {
      window.open(url, '_blank');
    }
  }

  openHistory(node: CcFlatNode) {
    window.open('/log/core-component/' + node.guid + '?type=' + node.type + '&manifestId=' + node.manifestId, '_blank');
  }

  contains(node: CcFlatNode, tag: Tag): boolean {
    if (!node || !node.tagList) {
      return false;
    }
    return node.tagList.filter(e => e.tagId === tag.tagId).length > 0;
  }

  toggleTag(node: CcFlatNode, tag: Tag) {
    if (!node || !tag) {
      return;
    }

    let call;
    if (!this.contains(node, tag)) {
      call = this.tagService.appendTag(node.type, node.manifestId, tag.tagId);
    } else {
      call = this.tagService.removeTag(node.type, node.manifestId, tag.tagId);
    }

    call.subscribe(_ => {
      if (this.contains(node, tag)) {
        node.tagList.splice(node.tagList.map(e => e.tagId).indexOf(tag.tagId), 1);
      } else {
        if (!node.tagList) {
          node.tagList = [];
        }
        const shortTag = new ShortTag();
        shortTag.tagId = tag.tagId;
        shortTag.name = tag.name;
        shortTag.textColor = tag.textColor;
        shortTag.backgroundColor = tag.backgroundColor;
        node.tagList.push(shortTag);
      }
    });
  }

  openEditTags() {
    const dialogRef = this.dialog.open(EditTagsDialogComponent, {
      autoFocus: false
    });
    dialogRef.afterClosed().subscribe(_ => {
      this.tagService.getTags().subscribe(tags => {
        this.tags = tags;
      });
    });
  }

  visibleFindUsages(node: CcFlatNode): boolean {
    if (!node) {
      return false;
    }
    return node.type.toUpperCase() === 'DT';
  }

  findUsages(node: CcFlatNode) {
    const dialogRef = this.dialog.open(FindUsagesDialogComponent, {
      data: {
        type: node.type,
        manifestId: node.manifestId
      },
      width: '600px',
      autoFocus: false
    });

    dialogRef.afterClosed().subscribe(_ => {});
  }

  openComments(type: string, node?: CcFlatNode) {
    if (!node) {
      node = this.selectedNode;
    }
    if (!node.detail) {
      this.dataSource.loadDetail(node, (detail: CcNodeInfo) => {
        this.commentControl.toggleCommentSlide(type, detail);
      });
    } else {
      this.commentControl.toggleCommentSlide(type, node.detail);
    }
  }

  onTreeKey({node, event}: TreeViewportNodeKey<CcFlatNode>) {
    if (event.key === 'c' || event.key === 'C') {
      this.contextMenuItem = node;
      this.openComments(node.type, node);
      event.preventDefault();
      event.stopPropagation();
    }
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
            ccType: 'dt',
            manifestId: this.rootNode.manifestId,
            name: this.rootNode.name,
            state: this.rootNode.state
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
    this.service.cancelRevision(this.rootNode.type, this.rootNode.manifestId, comment, projectFieldOptionOverride)
      .subscribe(resp => {
        this.reload('Canceled');
      }, err => {
        this.isUpdating = false;
      });
  }

  hasTokenPrimitive(detail: CcDtNodeInfo | CcDtScNodeInfo) {
    if (detail instanceof CcDtNodeInfo) {
      return (detail as CcDtNodeInfo).dtAwdPriList.filter(e => !!e.xbt && e.xbt.name === 'token').length > 0;
    } else {
      return (detail as CcDtScNodeInfo).dtScAwdPriList.filter(e => !!e.xbt && e.xbt.name === 'token').length > 0;
    }
  }

  addValueDomain(detail: CcNodeInfo) {
    if (detail instanceof CcDtNodeInfo) {
      const dtAwdPriDetails = new DtAwdPriDetails();
      dtAwdPriDetails.codeList = new CodeListSummary();
      dtAwdPriDetails.isDefault = false;
      (detail as CcDtNodeInfo).dtAwdPriList.push(dtAwdPriDetails);
      this.onChangeValueDomain(detail);
      this.restrictionDataSource.data = (detail as CcDtNodeInfo).valueDomains;
    } else {
      const dtScAwdPriDetails = new DtScAwdPriDetails();
      dtScAwdPriDetails.codeList = new CodeListSummary();
      dtScAwdPriDetails.isDefault = false;
      (detail as CcDtScNodeInfo).dtScAwdPriList.push(dtScAwdPriDetails);
      this.onChangeValueDomain(detail);
      this.restrictionDataSource.data = (detail as CcDtScNodeInfo).valueDomains;
    }
  }

  deleteValueDomain(detail: CcNodeInfo) {
    if (!this.selectedValueDomain) {
      return;
    }

    if (detail instanceof CcDtNodeInfo) {
      const selectedDtAwdPri = this.selectedValueDomain.dtAwdPri;
      const selectedValueDomainName = (!!selectedDtAwdPri.xbt) ? selectedDtAwdPri.xbt.name :
          ((!!selectedDtAwdPri.codeList) ? selectedDtAwdPri.codeList.name :
              selectedDtAwdPri.agencyIdList.name);

      if (selectedValueDomainName === (detail as CcDtNodeInfo).defaultValueDomain.name) {
        this.snackBar.open('\'Default Value Domain\' cannot be discarded.', '', {duration: 3000});
        return;
      }

      const newDtAwdPriList = [];
      for (const dtAwdPri of (detail as CcDtNodeInfo).dtAwdPriList) {
        const selected = this.selectedValueDomain.dtAwdPri;

        if (selected.xbt) {
          if (!dtAwdPri.xbt || dtAwdPri.xbt.xbtManifestId !== selected.xbt.xbtManifestId) {
            newDtAwdPriList.push(dtAwdPri);
          }
        } else if (selected.codeList) {
          if (!dtAwdPri.codeList || dtAwdPri.codeList.codeListManifestId !== selected.codeList.codeListManifestId) {
            newDtAwdPriList.push(dtAwdPri);
          }
        } else if (selected.agencyIdList) {
          if (!dtAwdPri.agencyIdList || dtAwdPri.agencyIdList.agencyIdListManifestId !== selected.agencyIdList.agencyIdListManifestId) {
            newDtAwdPriList.push(dtAwdPri);
          }
        } else {
          // If none of the value domains are selected, include all
          newDtAwdPriList.push(dtAwdPri);
        }
      }

      if ((detail as CcDtNodeInfo).defaultValueDomain.name === selectedValueDomainName) {
        (detail as CcDtNodeInfo).defaultValueDomain = 'token';
      }

      (detail as CcDtNodeInfo).dtAwdPriList = newDtAwdPriList;
      this.onChangeValueDomain(detail);
      this.restrictionDataSource.data = (detail as CcDtNodeInfo).valueDomains;
    } else {
      const selectedDtScAwdPri = this.selectedValueDomain.dtScAwdPri;
      const selectedValueDomainName = (!!selectedDtScAwdPri.xbt) ? selectedDtScAwdPri.xbt.name :
          ((!!selectedDtScAwdPri.codeList) ? selectedDtScAwdPri.codeList.name :
              selectedDtScAwdPri.agencyIdList.name);

      if (selectedValueDomainName === (detail as CcDtScNodeInfo).defaultValueDomain.name) {
        this.snackBar.open('\'Default Value Domain\' cannot be discarded.', '', {duration: 3000});
        return;
      }

      const newDtScAwdPriList = [];
      for (const dtScAwdPri of (detail as CcDtScNodeInfo).dtScAwdPriList) {
        const selected = this.selectedValueDomain.dtScAwdPri;

        if (selected.xbt) {
          if (!dtScAwdPri.xbt || dtScAwdPri.xbt.xbtManifestId !== selected.xbt.xbtManifestId) {
            newDtScAwdPriList.push(dtScAwdPri);
          }
        } else if (selected.codeList) {
          if (!dtScAwdPri.codeList || dtScAwdPri.codeList.codeListManifestId !== selected.codeList.codeListManifestId) {
            newDtScAwdPriList.push(dtScAwdPri);
          }
        } else if (selected.agencyIdList) {
          if (!dtScAwdPri.agencyIdList || dtScAwdPri.agencyIdList.agencyIdListManifestId !== selected.agencyIdList.agencyIdListManifestId) {
            newDtScAwdPriList.push(dtScAwdPri);
          }
        } else {
          // If none of the value domains are selected, include all
          newDtScAwdPriList.push(dtScAwdPri);
        }
      }

      if ((detail as CcDtScNodeInfo).defaultValueDomain.name === selectedValueDomainName) {
        (detail as CcDtScNodeInfo).defaultValueDomain = 'token';
      }

      (detail as CcDtScNodeInfo).dtScAwdPriList = newDtScAwdPriList;
      this.onChangeValueDomain(detail);
      this.restrictionDataSource.data = (detail as CcDtScNodeInfo).valueDomains;
    }

    this.selectedValueDomain = null;
    this.onChangeValueDomain(detail);
  }

  /** An arrow function: the value domain calls it without the screen as `this`. */
  filteredCodeLists = (element: any): CodeListSummary[] => {
    let selfCodeListManifestId;
    if (!!element.dtAwdPri && !!element.dtAwdPri.codeList) {
      selfCodeListManifestId = element.dtAwdPri.codeList.codeListManifestId;
    } else if (!!element.dtScAwdPri && !!element.dtScAwdPri.codeList) {
      selfCodeListManifestId = element.dtScAwdPri.codeList.codeListManifestId;
    }

    const selectedCodeLists = this.restrictionDataSource.data
        .map(e => {
          if (!!e.dtAwdPri) {
            return e.dtAwdPri.codeList;
          }
          if (!!e.dtScAwdPri) {
            return e.dtScAwdPri.codeList;
          }
          return undefined;
        })
        .filter(e => !!e).map(e => e.codeListManifestId);

    return this.codeLists.filter(e => !selectedCodeLists.includes(e.codeListManifestId) || e.codeListManifestId === selfCodeListManifestId);
  };

  /** An arrow function: the value domain calls it without the screen as `this`. */
  filteredAgencyIdLists = (element: any): AgencyIdListSummary[] => {
    let selfAgencyIdListManifestId;
    if (!!element.dtAwdPri && !!element.dtAwdPri.agencyIdList) {
      selfAgencyIdListManifestId = element.dtAwdPri.agencyIdList.agencyIdListManifestId;
    } else if (!!element.dtScAwdPri && !!element.dtScAwdPri.agencyIdList) {
      selfAgencyIdListManifestId = element.dtScAwdPri.agencyIdList.agencyIdListManifestId;
    }

    const selectedAgencyIdLists = this.restrictionDataSource.data
        .map(e => {
          if (!!e.dtAwdPri) {
            return e.dtAwdPri.agencyIdList;
          }
          if (!!e.dtScAwdPri) {
            return e.dtScAwdPri.agencyIdList;
          }
          return undefined;
        })
        .filter(e => !!e).map(e => e.agencyIdListManifestId);

    return this.agencyIdLists.filter(e => !selectedAgencyIdLists.includes(e.agencyIdListManifestId) || e.agencyIdListManifestId === selfAgencyIdListManifestId);
  };

  onChangeValueDomain(detail: CcNodeInfo) {
    if (detail instanceof CcDtNodeInfo) {
      (detail as CcDtNodeInfo).updateValueDomainGroup();
      detail._node.fireChangeEvent('ValueDomain', (detail as CcDtNodeInfo).dtAwdPriList);
    } else {
      (detail as CcDtScNodeInfo).updateValueDomainGroup();
      detail._node.fireChangeEvent('ValueDomain', (detail as CcDtScNodeInfo).dtScAwdPriList);
    }
  }

  loadDefaultPrimitiveValues(detail: CcDtScNodeInfo) {
    if (!detail.representationTerm) {
      this.restrictionDataSource.data = detail.valueDomains;
      return;
    }

    // Test Assertion #38.6.1.b
    // When the Representation Term is changed the Value Constraint should be reset.
    detail.fixedOrDefault = 'none';
    detail.fixedValue = undefined;
    detail.defaultValue = undefined;

    this.service.getPrimitiveListByRepresentationTerm(detail.representationTerm, detail.manifestId)
      .subscribe(resp => {
        detail.dtScAwdPriList = resp;
        this.onChangeValueDomain(detail);
        this.restrictionDataSource.data = detail.valueDomains;
      });
  }

  addQualifier(event: MatChipInputEvent) {
    const value = (event.value || '').trim();

    if (value) {
      if (this.asBdtDetail().qualifier) {
        this.asBdtDetail().qualifier += '_ ' + value;
      } else {
        this.asBdtDetail().qualifier = value;
      }
    }
    event.input.value = '';
  }

  removeQualifier(qualifier: string) {
    const list: string[] = JSON.parse(JSON.stringify(this.asBdtDetail().qualifierList));
    list.splice(list.indexOf(qualifier), 1);
    if (list.length > 0) {
      this.asBdtDetail().qualifier = list.join('_ ');
    } else {
      this.asBdtDetail().qualifier = '';
    }
  }
}
