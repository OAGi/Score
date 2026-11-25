import {CcSearchService, ccServerSearchOf} from '../domain/cc-server-search';
import { Component, ElementRef, HostListener, OnDestroy, OnInit, ViewChild, inject, ChangeDetectionStrategy } from '@angular/core';
import {MatSidenav} from '@angular/material/sidenav';
import {SidenavPageComponent} from '../../common/sidenav-page/sidenav-page.component';
import {catchError, finalize, switchMap, take} from 'rxjs/operators';
import {ActivatedRoute, ParamMap, Router} from '@angular/router';
import {NamespaceSummary} from '../../namespace-management/domain/namespace';
import {NamespaceService} from '../../namespace-management/domain/namespace.service';
import {ReleaseService} from '../../release-management/domain/release.service';
import {MatDialog} from '@angular/material/dialog';
import {MatSnackBar} from '@angular/material/snack-bar';
import {BccpFlatNode, CcFlatNode, CcFlatNodeDatabase, CcFlatNodeDataSource, CcFlatNodeDataSourceSearcher} from '../domain/cc-flat-tree';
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
  BccpDetails,
  CcAccNodeInfo,
  CcAsccpNodeInfo,
  CcBccpNodeInfo,
  CcDtScNodeInfo,
  CcNodeInfo,
  Comment,
  EntityType,
  EntityTypes,
  OagisComponentType,
  OagisComponentTypes
} from '../domain/core-component-node';
import {CreateBccpDialogComponent} from '../cc-list/create-bccp-dialog/create-bccp-dialog.component';
import {AuthService} from '../../authentication/auth.service';
import {CommentControl} from '../domain/comment-component';
import {forkJoin, of, ReplaySubject, Subscription} from 'rxjs';
import {Location} from '@angular/common';
import {ConfirmDialogService} from '../../common/confirm-dialog/confirm-dialog.service';
import {SearchOptionsService} from '../search-options-dialog/domain/search-options-service';
import {SearchOptionsDialogComponent} from '../search-options-dialog/search-options-dialog.component';
import {FindUsagesDialogComponent} from '../find-usages-dialog/find-usages-dialog.component';
import {Clipboard} from '@angular/cdk/clipboard';
import {initFilter, trim} from '../../common/utility';
import {RxStompService} from '../../common/score-rx-stomp';
import {Message} from '@stomp/stompjs';
import {ShortTag, Tag} from '../../tag-management/domain/tag';
import {TagService} from '../../tag-management/domain/tag.service';
import {EditTagsDialogComponent} from '../../tag-management/edit-tags-dialog/edit-tags-dialog.component';
import { FormControl, FormsModule } from '@angular/forms';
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
import {MatTooltip} from '@angular/material/tooltip';
import {MatIcon} from '@angular/material/icon';
import { BccPanelComponent } from '../detail-panels/bcc-panel.component';
import { BccpPanelComponent } from '../detail-panels/bccp-panel.component';
import { DtPanelComponent } from '../detail-panels/dt-panel.component';
import { DtScPanelComponent } from '../detail-panels/dt-sc-panel.component';
import { ValidationPanelComponent } from '../../common/validation-panel/validation-panel.component';

@Component({
    selector: 'score-bccp-detail',
    templateUrl: './bccp-detail.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./bccp-detail.component.css'],
    imports: [SidenavPageComponent, TreeDetailComponent, TreeSettingsButtonComponent, MatButton, MatMenu, MatMenuItem, MatCheckbox, FormsModule, CcTreeViewportComponent, MatDivider, MatTooltip, MatMenuTrigger, MatIcon, BccPanelComponent, BccpPanelComponent, DtPanelComponent, DtScPanelComponent, ValidationPanelComponent]
})
export class BccpDetailComponent implements OnInit, OnDestroy, CcTreeValidationHost {

  private ccSearchService = inject(CcSearchService);
  private service = inject(CcNodeService);
  protected githubService = inject(GithubIntegrationService);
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
  type = 'BCCP';
  isUpdating: boolean;
  componentTypes: OagisComponentType[] = OagisComponentTypes;
  entityTypes: EntityType[] = EntityTypes;

  rootNode: BccpFlatNode;
  dataSource: CcFlatNodeDataSource<CcFlatNode>;
  searcher: CcFlatNodeDataSourceSearcher<CcFlatNode>;

  prevBccpDetails: BccpDetails;
  selectedNode: CcFlatNode;
  cursorNode: CcFlatNode;

  workingRelease = false;
  namespaces: NamespaceSummary[] = [];
  tags: Tag[] = [];
  commentControl: CommentControl;

  namespaceListFilterCtrl: FormControl = new FormControl();
  filteredNamespaceList: ReplaySubject<NamespaceSummary[]> = new ReplaySubject<NamespaceSummary[]>(1);

  initialExpandDepth = 10;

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
  /** Shows the cardinality of the nodes, unless the user hides it. */
  readonly cardinality = new CardinalityDecorator<CcFlatNode>(
    {userToken: () => this.auth.getUserToken(), key: 'CC-Settings-Hide-Cardinality'});

  /** What the tree shows besides the names of the nodes, in this order. */
  readonly decorators: TreeNodeDecorator<CcFlatNode>[] = [...this.validation.decorators, this.cardinality];

  private redirectToCcList() {
    this.isUpdating = false;
    this.snackBar.open('The requested BCCP is unavailable.', '', {
      duration: 3000,
    });
    this.router.navigateByUrl('/core_component');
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
          this.service.getBccpDetails(this.manifestId),
          this.tagService.getTags(),
          this.preferencesService.load(this.auth.getUserToken())
        ]);
      })).subscribe(([ccGraph, bccpDetails, tags, preferencesInfo]) => {
      if (!bccpDetails) {
        this.redirectToCcList();
        return;
      }

      this.namespaceService.getNamespaceSummaries(bccpDetails.library.libraryId).subscribe(namespaces => {
        this.namespaces = namespaces;
        initFilter(this.namespaceListFilterCtrl, this.filteredNamespaceList,
          this.getSelectableNamespaces(), (e) => e.uri);
      });

      if (bccpDetails.log.revisionNum > 1) {
        this.service.getPrevBccpDetails(this.manifestId)
            .subscribe(prevBccpDetails => {
              this.prevBccpDetails = prevBccpDetails;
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
      setAppTitleIfPresent(this.titleService, bccpDetails.den, 'BCCP');

      // subscribe an event
      this.eventSubscription?.unsubscribe();
      this.eventSubscription = this.stompService.watch('/topic/bccp/' + this.manifestId).subscribe((message: Message) => {
        const data = JSON.parse(message.body);
        if (data.properties.actor !== this.currentUser) {
          let noti;
          if (data.action === 'UpdateDetail') {
            noti = 'Bccp updated by ' + data.properties.actor;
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

      const database = new CcFlatNodeDatabase<CcFlatNode>(ccGraph, 'BCCP', this.manifestId);
      this.dataSource = new CcFlatNodeDataSource<CcFlatNode>(database, this.service);
      this.searcher = new CcFlatNodeDataSourceSearcher<CcFlatNode>(this.dataSource, database, ccServerSearchOf(this.ccSearchService));
      this.dataSource.init();
      this.cardinality.restore();

      this.workingRelease = bccpDetails.release.workingRelease;

      this.rootNode = this.dataSource.data[0] as BccpFlatNode;
      this.rootNode.access = bccpDetails.access;
      this.rootNode.state = bccpDetails.state;
      this.rootNode.reset();
      this.rootNode.prefetchedBccpDetails = bccpDetails;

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
        this.redirectToCcList();
        return;
      }
      const errorMessage = (err.status === 403) ?
        'You do not have access permission.' : 'Something\'s wrong.';
      this.snackBar.open(errorMessage, '', {
        duration: 3000
      });
      if (err.status === 403) {
        this.router.navigateByUrl('/core_component');
      }
    });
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

    this.isUpdating = true;
    forkJoin([
      this.service.getBccpDetails(this.manifestId),
      this.service.getGraphNode(this.rootNode.type, this.manifestId)
    ]).subscribe(([bccpDetails, ccGraph]) => {
      this.validation.markStale();
      const database = new CcFlatNodeDatabase<CcFlatNode>(ccGraph, 'BCCP', this.manifestId);
      this.dataSource = new CcFlatNodeDataSource<CcFlatNode>(database, this.service);
      this.searcher = new CcFlatNodeDataSourceSearcher<CcFlatNode>(this.dataSource, database, ccServerSearchOf(this.ccSearchService));
      this.dataSource.init();

      this.workingRelease = bccpDetails.release.workingRelease;

      this.rootNode = this.dataSource.data[0] as BccpFlatNode;
      this.rootNode.access = bccpDetails.access;
      this.rootNode.state = bccpDetails.state;
      this.rootNode.reset();
      this.rootNode.prefetchedBccpDetails = bccpDetails;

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

      // Recover the state of 'Hide Cardinality' property.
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
    return (this.rootNode) ? this.rootNode.state : '';
  }

  get access(): string {
    return (this.rootNode) ? this.rootNode.access : '';
  }

  hasRevision(): boolean {
    return !!this.prevBccpDetails;
  }

  isEditable(): boolean {
    if (!this.isBccpDetail() || this.selectedNode.manifestId !== this.manifestId) {
      return false;
    }
    return this.state === 'WIP' && this.access === 'CanEdit';
  }

  onClick(node: CcFlatNode, $event?: MouseEvent) {
    if (!!$event) {
      $event.preventDefault();
      $event.stopPropagation();
    }

    this.commentControl.closeCommentSlide();
    this.dataSource.loadDetail(node, (detail: CcNodeInfo) => {
      this.selectedNode = node;
      this.cursorNode = node;
    });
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
    this.asBccpDetail(this.rootNode).bccp.definition = text;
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
        if (this.selectedNode) {
          this.onClick(this.selectedNode);
        }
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
    let emptyPropertyTerm = false;
    for (const detail of details) {
      if (detail.type.toUpperCase() === 'BCCP') {
        if (!this.asBccpDetail(detail).bccp.definition || this.asBccpDetail(detail).bccp.definition.length === 0) {
          emptyDefinition = true;
        }
        if (!this.asBccpDetail(detail).bccp.namespaceId) {
          emptyNamespace = true;
        }
        if (!this.asBccpDetail(detail).bccp.propertyTerm || this.asBccpDetail(detail).bccp.propertyTerm.length === 0) {
          emptyPropertyTerm = true;
        }
      }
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

  openSearchOptions() {
    const dialogRef = this.dialog.open(SearchOptionsDialogComponent, {
      data: {},
      width: '600px',
      autoFocus: false
    });

    dialogRef.afterClosed().subscribe(_ => {
    });
  }

  changeDt(node: CcFlatNode) {
    const dialogRef = this.dialog.open(CreateBccpDialogComponent, {
      data: {
        libraryId: this.rootNode.libraryId,
        releaseId: this.rootNode.releaseId,
        workingRelease: this.workingRelease,
        action: 'update',
        state: node.state,
        // @ts-ignore
        excludes: [this.rootNode.accId]
      },
      width: '100%',
      maxWidth: '100%',
      height: '100%',
      maxHeight: '100%',
      autoFocus: false
    });
    dialogRef.afterClosed().subscribe(bdtManifestId => {
      if (!bdtManifestId) {
        return;
      }
      this.service.updateBccpDt(this.rootNode.manifestId, bdtManifestId).subscribe(bccp => {
        this.reload('Updated');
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
              ccType: 'bccp',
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

        this.service.getBccpDetails(this.manifestId).subscribe({
          next: bccpDetails => this.afterStateChanged(bccpDetails.state, bccpDetails.access),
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
        if (!this.asBccpDetail(detail).bccp.namespaceId) {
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
    (root.detail as CcBccpNodeInfo).bccp.state = state;
  }

  makeNewRevision() {
    const isDeveloper = this.userRoles.includes('developer');
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = (isDeveloper) ? 'Revise this BCCP?' : 'Amend this BCCP?';
    dialogConfig.data.content = [(isDeveloper) ? 'Are you sure you want to revise this BCCP?' : 'Are you sure you want to amend this BCCP?'];
    dialogConfig.data.action = (isDeveloper) ? 'Revise' : 'Amend';

    this.confirmDialogService.open(dialogConfig).afterClosed()
        .subscribe(result => {
          if (!result) {
            return;
          }

          this.isUpdating = true;
          this.service.makeNewRevision(this.rootNode.type, this.rootNode.manifestId).subscribe(_ => {
            forkJoin([
              this.service.getBccpDetails(this.manifestId),
              this.service.getPrevBccpDetails(this.manifestId),
            ]).subscribe(([bccpDetails, prevBccpDetails]) => {
              this.manifestId = bccpDetails.bccpManifestId;
              this.afterStateChanged(bccpDetails.state, bccpDetails.access);
              this.prevBccpDetails = prevBccpDetails;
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
            this.router.navigateByUrl('/core_component');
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
            this.router.navigateByUrl('/core_component');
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

            this.service.getBccpDetails(this.manifestId).subscribe({
              next: bccpDetails => this.afterStateChanged(bccpDetails.state, bccpDetails.access),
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
    return node.type.toUpperCase() === 'ACC' || node.type.toUpperCase() === 'ASCCP' || node.type.toUpperCase() === 'BCCP';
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
            ccType: 'bccp',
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

}
