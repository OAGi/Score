import { CdkDragDrop } from '@angular/cdk/drag-drop';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output, ViewChild } from '@angular/core';
import { MatMenuPanel } from '@angular/material/menu';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { TreeNodeDecorationsComponent } from '../../common/tree-viewport/tree-node-decorations.component';
import { TreeNodeDecorator } from '../../common/tree-viewport/tree-decorator';
import { TreeViewportComponent, TreeViewportNodeKey } from '../../common/tree-viewport/tree-viewport.component';
import { CcFlatNode, CcFlatNodeDataSource, CcFlatNodeDataSourceSearcher } from '../domain/cc-flat-tree';

import { HighlightSearch } from '../../common/utility';

/** The node tree of the core component screens (ACC, ASCCP, BCCP, BDT, extension): name, cardinality and tags per row. */
@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [TreeViewportComponent, HighlightSearch, MatIconModule, MatTooltipModule, TreeViewportComponent, TreeNodeDecorationsComponent],
  selector: 'score-cc-tree-viewport',
  templateUrl: './cc-tree-viewport.component.html'
})
export class CcTreeViewportComponent {

  @Input({ required: true }) dataSource: CcFlatNodeDataSource<CcFlatNode>;
  @Input({ required: true }) searcher: CcFlatNodeDataSourceSearcher<CcFlatNode>;
  @Input() cursorNode: CcFlatNode | undefined;
  @Input() height: number;
  @Input() contextMenu: MatMenuPanel;
  @Input() isDraggable: (node: CcFlatNode) => boolean = () => false;
  @Input() showDragHandle: (node: CcFlatNode) => boolean = () => false;
  @Input() canDrop: () => boolean = () => true;
  /** Whether a node is flagged with the invalid state icon (a BDT whose base BDT is deleted). */
  @Input() isInvalidState: (node: CcFlatNode) => boolean = () => false;
  /** What features (a validation, ...) show on the rows; the tree draws them where the row has its place for them. */
  @Input() decorators: TreeNodeDecorator<CcFlatNode>[] = [];

  @Output() cursorNodeChange = new EventEmitter<CcFlatNode>();
  @Output() nodeClick = new EventEmitter<CcFlatNode>();
  @Output() nodeKey = new EventEmitter<TreeViewportNodeKey<CcFlatNode>>();
  @Output() copyLink = new EventEmitter<CcFlatNode>();
  @Output() contextMenuOpen = new EventEmitter<CcFlatNode>();
  @Output() dropped = new EventEmitter<CdkDragDrop<any>>();

  @ViewChild(TreeViewportComponent, { static: true }) tree: TreeViewportComponent<CcFlatNode>;

  scrollToIndex(index: number, options?: { delay?: number, smooth?: boolean }) {
    this.tree.scrollToIndex(index, options);
  }

  scrollToNode(node: CcFlatNode, delay?: number) {
    this.tree.scrollToNode(node, delay);
  }
}
