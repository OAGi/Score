import { Component, OnInit, ViewChild, inject, ChangeDetectionStrategy } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { FindUsagesDialogService } from './domain/find-usages-dialog.service';
import { AsccpFlatNode, BccpFlatNode, CcFlatNode, CcFlatNodeDatabase, CcFlatNodeDataSource, DtFlatNode } from '../domain/cc-flat-tree';
import { getKey, next } from '../../common/flat-tree';
import { CcNodeService } from '../domain/core-component-node.service';
import { forkJoin } from 'rxjs';
import { finalize } from 'rxjs/operators';
import { CcGraph, CcGraphNode } from '../domain/core-component-node';
import { CdkVirtualScrollViewport } from '@angular/cdk/scrolling';
import { PreferencesInfo } from '../../settings-management/settings-preferences/domain/preferences';
import { SettingsPreferencesService } from '../../settings-management/settings-preferences/domain/settings-preferences.service';
import { AuthService } from '../../authentication/auth.service';
import { DialogPageComponent } from '../../common/dialog-page/dialog-page.component';
import { MatProgressSpinner } from '@angular/material/progress-spinner';
import { MatCard, MatCardContent } from '@angular/material/card';
import { ɵɵCdkVirtualScrollViewport, ɵɵCdkFixedSizeVirtualScroll, ɵɵCdkVirtualForOf } from '@angular/cdk/overlay';
import { MatTooltip } from '@angular/material/tooltip';
import { MatIconButton } from '@angular/material/button';
import { MatIcon } from '@angular/material/icon';

export class FindUsagesCcFlatNodeDatabase<T extends CcFlatNode> extends CcFlatNodeDatabase<T> {
  toAsccpNode(asccpNode: CcGraphNode, parent: CcFlatNode) {
    const node = new AsccpFlatNode(asccpNode);
    node.state = asccpNode.state;
    node.deprecated = asccpNode.deprecated;
    node.level = parent.level + 1;
    node.parent = parent;
    node.isCycle = this.detectCycle(node);
    return node;
  }

  toBccpNode(bccpNode: CcGraphNode, parent: CcFlatNode, bdtNode?: CcGraphNode) {
    if (!bdtNode) {
      bdtNode = next(this._ccGraph, bccpNode);
    }
    const node = new BccpFlatNode(bccpNode, bdtNode);
    node.expandable = false;
    node.deprecated = bccpNode.deprecated || bdtNode.deprecated;
    node.state = bccpNode.state;
    node.level = parent.level + 1;
    node.parent = parent;
    return node;
  }

  getChildren(node?: T): T[] {
    if (!node) {
      return [];
    }

    const nodes = this._ccGraph.graph.nodes;
    const edges = this._ccGraph.graph.edges;

    if (node instanceof BccpFlatNode) {
      if ((node as BccpFlatNode).bccNode && (node as BccpFlatNode).bccNode.entityType === 'Attribute') {
        return [];
      }
    }

    const edge = edges[getKey(node)];
    const targets = (!!edge) ? edge.targets : [];
    if (!targets || targets.length === 0) {
      return [];
    }

    const children = [];
    targets.forEach(target => {
      if (target.startsWith('ACC-')) {
        if (nodes[target]) {
          children.push(this.toAccNode(nodes[target], node));
        }
      } else if (target.startsWith('ASCCP-')) {
        const asccpNode = this.toAsccpNode(nodes[target], node);
        if (asccpNode.isUserExtensionGroup) {
          children.push(...this.getUserExtensionGroupChildren(asccpNode, node));
        } else {
          children.push(asccpNode);
        }
      } else if (target.startsWith('BCCP-')) {
        if (node instanceof DtFlatNode) {
          children.push(this.toBccpNode(nodes[target], node, nodes[getKey(node)]));
        } else {
          children.push(this.toBccpNode(nodes[target], node));
        }
      } else if (target.startsWith('DT-')) {
        const bccpEdges = edges[target];
        if (bccpEdges) {
          bccpEdges.targets.map(e => nodes[e]).filter(e => !!e).forEach(e => {
            children.push(this.toBccpNode(e, node));
          });
        }
      }
    });
    return children;
  }
}

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DialogPageComponent, MatProgressSpinner, MatCard, MatCardContent, ɵɵCdkVirtualScrollViewport, ɵɵCdkFixedSizeVirtualScroll, ɵɵCdkVirtualForOf, MatTooltip, MatIconButton, MatIcon],
  selector: 'score-find-usages-dialog',
  styleUrl: './find-usages-dialog.component.css',
  templateUrl: './find-usages-dialog.component.html'
})
export class FindUsagesDialogComponent implements OnInit {
  private dialogRef = inject<MatDialogRef<FindUsagesDialogComponent>>(MatDialogRef);
  private service = inject(FindUsagesDialogService);
  private ccNodeService = inject(CcNodeService);
  private auth = inject(AuthService);
  private preferencesService = inject(SettingsPreferencesService);
  data = inject(MAT_DIALOG_DATA);

  title: string;
  _innerHeight: number = window.innerHeight;
  paddingPixel = 12;
  isUpdating = true;

  dataSource: CcFlatNodeDataSource<CcFlatNode>;

  selectedNode: CcFlatNode;
  cursorNode: CcFlatNode;

  preferencesInfo: PreferencesInfo;

  hasBasedAcc: boolean;

  @ViewChild('virtualScroll', { static: true }) public virtualScroll: CdkVirtualScrollViewport;
  virtualScrollItemSize = 33;

  get minBufferPx(): number {
    return 10000 * this.virtualScrollItemSize;
  }

  get maxBufferPx(): number {
    return 1000000 * this.virtualScrollItemSize;
  }

  get browserMode(): boolean {
    if (!this.preferencesInfo) {
      return false;
    }

    return this.preferencesInfo.viewSettingsInfo.pageSettings.browserViewMode;
  }

  ngOnInit(): void {
    forkJoin([
      this.service.findUsages(this.data.type, this.data.manifestId),
      this.preferencesService.load(this.auth.getUserToken())
    ]).pipe(finalize(() => this.isUpdating = false)).subscribe(([findUsagesResp, preferencesInfo]) => {
      this.preferencesInfo = preferencesInfo;

      const edge = findUsagesResp.graph.edges[findUsagesResp.rootNodeKey];
      const sizeOfNodes: number = (!!edge) ? edge.targets.length : 0;
      if (!sizeOfNodes) {
        this.title = 'Nothing found';
      } else {
        this.title = 'Where Used: ' + sizeOfNodes + ' result' + ((sizeOfNodes === 1) ? '' : 's');
      }

      const ccGraph = new CcGraph();
      ccGraph.graph = findUsagesResp.graph;

      const delimiter = findUsagesResp.rootNodeKey.indexOf('-');
      const keys = [findUsagesResp.rootNodeKey.substring(0, delimiter),
        findUsagesResp.rootNodeKey.substring(delimiter + 1)];

      const database = new FindUsagesCcFlatNodeDatabase<CcFlatNode>(ccGraph, keys[0], Number(keys[1]));
      this.dataSource = new CcFlatNodeDataSource<CcFlatNode>(database, this.ccNodeService);
      this.dataSource.data = database.rootNode.children as CcFlatNode[];
    });
  }

  onResize(event) {
    this._innerHeight = window.innerHeight;
  }

  get innerHeight(): number {
    return this._innerHeight - 280;
  }

  onClick(node: CcFlatNode, $event?: MouseEvent) {
    this.cursorNode = node;
    if (!!$event) {
      $event.preventDefault();
      $event.stopPropagation();
    }
  }

  toggle(node: CcFlatNode, $event?: MouseEvent) {
    if (!!$event) {
      $event.preventDefault();
      $event.stopPropagation();
    }

    this.dataSource.toggle(node);
  }

  /**
   * Right expands the row and Left collapses it. The other keys, such as Tab and Escape, are left to the browser and the
   * dialog, and the keys of the expand button are left to the button.
   */
  keyNavigation($event: KeyboardEvent, node: CcFlatNode) {
    if ($event.target !== $event.currentTarget) {
      return;
    }
    if ($event.key === 'ArrowRight' || $event.key === 'ArrowLeft') {
      const expand = $event.key === 'ArrowRight';
      if (this.dataSource.isExpandable(node) && this.dataSource.isExpanded(node) !== expand) {
        this.dataSource.toggle(node);
      }
    } else if ($event.key === 'Enter') {
      this.onClick(node);
    } else {
      return;
    }
    $event.preventDefault();
    $event.stopPropagation();
  }

  openCoreComponent(node: CcFlatNode) {
    window.open('/core_component/' +
        ((node.type.toUpperCase() === 'ASCCP' && this.browserMode) ? 'browser/' : '') +
        node.type.toLowerCase() + '/' + node.manifestId, '_blank');
  }

  onNoClick(): void {
    this.dialogRef.close();
  }

}
