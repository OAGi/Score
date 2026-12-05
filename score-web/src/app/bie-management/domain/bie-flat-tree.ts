import { associationIdKey, cardinalityKey, componentSearchAttributes, NodeCardinality } from '../../common/tree-search/component-search-attributes';
import { AttrValue } from '../../common/tree-search/search-expression';
import { BIE_SEARCH_ATTRIBUTES, SearchAttribute } from '../../common/tree-search/search-suggest';
import { satisfiesServerPredicate, ServerPredicate } from '../../common/tree-search/server-predicate';
import { attributesOfRow, BIE_CC_FALLBACK_ATTRIBUTES, BIE_COMPONENT_TEXT_ATTRIBUTES, BIE_SUGGESTED_ATTRIBUTES, BIE_TEXT_ATTRIBUTES, BIE_VALUE_CONSTRAINT_ATTRIBUTES, BIE_VALUE_CONSTRAINT_ROW_PREDICATES, BIE_VALUE_DOMAIN_ATTRIBUTES, BIE_VALUE_DOMAIN_ROW_PREDICATE, BieServerMarks, BieServerSearch, BieServerValues } from './bie-server-search';
import { CcKey, CcPlace, CcServerMarks, CcServerSearch } from '../../cc-management/domain/cc-server-search';
import {
  AccSummary,
  AsccpSummary,
  AsccSummary,
  BccpSummary,
  BccSummary,
  CcGraph,
  CcGraphNode,
  DtDetails,
  DtScSummary
} from '../../cc-management/domain/core-component-node';
import { hashCode4Array, hashCode4String, sha256 } from '../../common/utility';
import { describeTree, TreeGraphAdapter } from '../../common/tree-search/graph-tree-search';
import { findRowIndex } from '../../common/tree-search/tree-node-identity';
import { SearchDag, SearchDagBuilder } from '../../common/tree-search/search-dag';
import { TreeNodeSearcher } from '../../common/tree-search/tree-node-searcher';
import { TreeFilterChange, TreeFilterSet } from '../../common/tree-viewport/tree-filter';
import { BieHideUnusedFilter, HIDE_UNUSED_FILTER } from './bie-tree-filters';
import { FlatNode, getKey } from '../../common/flat-tree';
import { BieDetailUpdateResponse, BieEditAbieNode, RefBie, UsedBie } from '../bie-edit/domain/bie-edit-node';
import { CollectionViewer, DataSource, SelectionChange } from '@angular/cdk/collections';
import { BehaviorSubject, forkJoin, Observable, Subject } from 'rxjs';
import { BieEditService } from '../bie-edit/domain/bie-edit.service';
import { ScoreUser } from '../../authentication/domain/auth';
import { Cardinality, Facet, PrimitiveRestriction, ValueConstraint, WhoAndWhen } from '../../basis/basis';
import { LibrarySummary } from '../../library-management/domain/library';
import { ReleaseSummary } from '../../release-management/domain/release';
import { CcNodeService } from '../../cc-management/domain/core-component-node.service';
import { applyViewOrder, asccViewOrderKey, bccViewOrderKey, BieViewOrderEntry } from '../../cc-management/model-browser/domain/bie-view-order';

export function isValidBasedTopLevelAsbiepId(id: number | undefined | null): id is number {
  return Number.isInteger(id) && id > 0;
}


export interface BieFlatNode extends FlatNode {

  self: BieFlatNode;
  bieId: number;
  bieType: string;
  displayName: string;
  topLevelAsbiepId: number;
  basedTopLevelAsbiepId?: number;
  deprecated: boolean;
  ccDeprecated: boolean;
  rootNode: BieEditAbieNode;
  /** Whether the ASBIE or BBIE itself is nillable (not the core component); undefined where the tree does not know it. */
  bieNillable?: boolean;
  inverseMode: boolean;

  used: boolean | undefined;
  required?: boolean;
  locked?: boolean;
  reused?: boolean; // Is Reused?
  inherited?: boolean; // If true, basedTopLevelAsbiepId must not be null.

  isGroup: boolean;
  isChanged: boolean;
  isCycle: boolean;
  isChoice: boolean;

  cardinalityMin: number;
  cardinalityMax: number;

  path: string;
  hashPath: string;

  detail: BieEditNodeDetail;

  parents: BieFlatNode[];

  showCopyLinkIcon: boolean;
  queryPath: string;

  addChangeListener(listener: ChangeListener<BieFlatNode>);
  removeChangeListener(listener: ChangeListener<BieFlatNode>);

  fireChangeEvent(propertyName: string, val: any);
  reset();

}

export interface ChangeListener<T> {
  onChange(entity: T, propertyName: string, val: any);
}

export abstract class BieFlatNodeImpl implements BieFlatNode {

  get self(): BieFlatNode {
    return this;
  }

  get bieId(): number {
    return this._bieId;
  }

  set bieId(bieId: number) {
    this._bieId = bieId;
  }

  get type(): string {
    return this.bieType;
  }

  set type(value: string) {
    this.bieType = value;
  }

  get isGroup(): boolean {
    return false;
  }

  get isChoice(): boolean {
    return false;
  }

  abstract get path(): string;
  abstract get hashPath(): string;

  abstract get cardinalityMin(): number;
  abstract get cardinalityMax(): number;

  abstract get ccDeprecated(): boolean;

  get parents(): BieFlatNode[] {
    let node: BieFlatNode = this;
    const result: BieFlatNode[] = [node];
    while (node.parent) {
      if (!(node.parent as BieFlatNode).isGroup) {
        result.push(node.parent as BieFlatNode);
      }
      node = node.parent as BieFlatNode;
    }
    return result.reverse();
  }

  set used(used: boolean) {
    if (this._used === used) {
      return;
    }

    this._used = used;
    if (this.$hashCode === undefined) {
      this.$hashCode = this.hashCode;
    }

    const children = this.children.map(e => e as BieFlatNode);
    if (used) {
      // this.parent.reused means it's reused
      if (!!this.parent && !this.parent.reused) {
        this.parent.used = used;

        this.parent.children.map(e => e as BieFlatNode).filter(e => !e.locked).forEach(e => {
          if (e.isGroup || e.required) {
            e.used = used;
          }
        });
      }

      children.filter(e => !e.locked).forEach(e => {
        if (e.isGroup || e.required) {
          e.used = used;
        }
      });
    } else {
      children.filter(e => !e.locked).forEach(e => {
        e.used = used;
      });

      if (children.filter(e => !e.required).filter(e => e.used).length === 0) {
        children.filter(e => e.required).forEach(e => e.used = used);
      }

      // this.parent.reused means it's reused
      if (!!this.parent && !this.parent.reused && this.parent.used === undefined) {
        if (this.parent.children.map(e => e as BieFlatNode)
          .filter(e => e.used === false).length === this.parent.children.length) {
          this.parent.used = false;
        } else {
          this.parent.used = true;
        }
      }
    }

    this.fireChangeEvent('used', this._used);
  }

  get used(): boolean | undefined {
    if (this.isGroup) {
      return (this.parent as BieFlatNode).used;
    }
    return this._used;
  }

  get expanded(): boolean {
    return this._expanded || false;
  }

  set expanded(expanded: boolean) {
    this._expanded = expanded;
    this.children.filter(e => (e as BieFlatNode).isGroup)
      .filter(e => e.expanded !== expanded)
      .forEach(child => {
        child.expanded = expanded;
      });
  }

  get reused(): boolean {
    return this._reused || false;
  }

  set reused(reused: boolean) {
    this._reused = reused;
  }

  get inherited(): boolean {
    return this._inherited || false;
  }

  set inherited(inherited: boolean) {
    if (inherited && !isValidBasedTopLevelAsbiepId(this.basedTopLevelAsbiepId)) {
      throw new Error('An inherited BIE node must have a valid basedTopLevelAsbiepId.');
    }
    this._inherited = inherited;
  }

  get hashCode() {
    let hashCode = 7;
    hashCode = 31 * hashCode + hashCode4String(this.hashPath);
    if (!!this.bieId) {
      hashCode = 31 * hashCode + this.bieId;
    }
    if (this._used === undefined) {
      hashCode = 31 * hashCode;
    } else {
      hashCode = 31 * hashCode + ((this._used) ? 1231 : 1237);
    }
    return hashCode;
  }

  get isChanged(): boolean {
    if (this.$hashCode === undefined) {
      return false;
    }
    if (this.locked) {
      return false;
    }
    return (this.$hashCode !== this.hashCode) || ((this._detail) ? this._detail.isChanged : false);
  }

  get detail(): BieEditNodeDetail {
    if (this._detail === undefined) {
      if (this.bieType === 'ABIE') {
        this._detail = new BieEditAbieNodeDetail(this);
      } else if (this.bieType === 'ASBIEP') {
        this._detail = new BieEditAsbiepNodeDetail(this);
      } else if (this.bieType === 'BBIEP') {
        this._detail = new BieEditBbiepNodeDetail(this);
      } else {
        this._detail = new BieEditBbieScNodeDetail(this);
      }
    }
    return this._detail;
  }

  changeListeners: ChangeListener<BieFlatNode>[] = [];
  $hashCode?: number;

  name: string;
  _displayName: string;

  get displayName(): string {
    return this._displayName;
  }

  set displayName(value: string) {
    this._displayName = value;
    this.fireChangeEvent('displayName', this._displayName);
  }

  level: number;
  bieType: string;
  topLevelAsbiepId: number;
  private _basedTopLevelAsbiepId?: number;

  get basedTopLevelAsbiepId(): number | undefined {
    return this._basedTopLevelAsbiepId;
  }

  set basedTopLevelAsbiepId(value: number | undefined) {
    if (this._inherited && !isValidBasedTopLevelAsbiepId(value)) {
      throw new Error('An inherited BIE node must have a valid basedTopLevelAsbiepId.');
    }
    this._basedTopLevelAsbiepId = value;
  }

  _bieId: number = undefined;
  _used: boolean = undefined;
  _expanded = false;
  _expandable: boolean = undefined;
  required?: boolean;
  locked?: boolean;
  _reused?: boolean;
  _inherited?: boolean;
  isCycle = false;

  parent?: BieFlatNode;
  _children: BieFlatNode[] = [];
  _detail: BieEditNodeDetail;
  _queryPath: string;

  deprecated: boolean;
  bieNillable?: boolean;
  rootNode: BieEditAbieNode;

  get inverseMode(): boolean {
    if (!this.rootNode) {
      return false;
    }
    return this.rootNode.inverseMode;
  }

  dataSource: BieFlatNodeDataSource<any>;

  showCopyLinkIcon = false;

  get queryPath(): string {
    if (!this._queryPath) {
      let parent = this.parent;
      while (!!parent && parent.isGroup) {
        parent = parent.parent as BieFlatNode;
      }

      if (!!parent) {
        this._queryPath = [parent.queryPath,
          this.name.replace(new RegExp(' ', 'g'), '')].join('/');
      } else {
        this._queryPath = this.name.replace(new RegExp(' ', 'g'), '');
      }
    }
    return this._queryPath;
  }

  reset() {
    this.$hashCode = this.hashCode;
    if (this._detail) {
      this._detail.reset();
    }
    this.fireChangeEvent('reset', this);
  }

  addChangeListener(listener: ChangeListener<BieFlatNode>) {
    if (listener && this.changeListeners.indexOf(listener) === -1) {
      this.changeListeners.push(listener);
    }
  }

  removeChangeListener(listener: ChangeListener<BieFlatNode>) {
    if (!!listener && this.changeListeners.indexOf(listener) > -1) {
      this.changeListeners.splice(this.changeListeners.indexOf(listener), 1);
    }
  }

  fireChangeEvent(propertyName: string, val: any) {
    this.changeListeners.forEach(listener => {
      listener.onChange(this, propertyName, val);
    });
  }

  getChildren(options?: { filtered?: boolean }): BieFlatNode[] {
    const filters = options?.filtered ? this.dataSource?.filters : undefined;
    return filters ? filters.visibleChildren(this._children) : this._children;
  }

  get children(): BieFlatNode[] {
    return this.getChildren({ filtered: true });
  }

  set children(children: BieFlatNode[]) {
    this._children = children;
  }

  get expandable(): boolean {
    if (this._expandable !== undefined) {
      return this._expandable;
    }
    if (this.bieType === 'BBIE_SC') {
      this._expandable = false;
      return false;
    }
    if (this._children.length === 0 && this.dataSource) {
      this.dataSource.database.loadChildren(this);
    }
    if (this._children.length > 0) {
      const filters = this.dataSource?.filters;
      if (filters?.active) {
        return this._children.some(e => filters.visible(e));
      }
      return true;
    }
    return false;
  }

  set expandable(expandable: boolean) {
    this._expandable = expandable;
  }
}

export class AbieFlatNode extends BieFlatNodeImpl {
  asbiepId: number;
  protected _asbiepPath: string;
  private _path: string;
  private _asbiepHashPath: string;
  private _hashPath: string;

  asccpNode: CcGraphNode;
  accNode: CcGraphNode;

  constructor() {
    super();
    this.bieType = 'ABIE';
  }

  get abieId(): number {
    return this.bieId;
  }

  set abieId(abieId: number) {
    this.bieId = abieId;
  }

  get asbiepPath(): string {
    if (!this._asbiepPath) {
      this._asbiepPath = 'ASCCP-' + this.asccpNode.manifestId;
    }
    return this._asbiepPath;
  }

  get asbiepHashPath(): string {
    if (!this._asbiepHashPath) {
      this._asbiepHashPath = sha256(this.asbiepPath);
    }
    return this._asbiepHashPath;
  }

  get abiePath(): string {
    return (this.isGroup) ? (this.parent as AbieFlatNode).abiePath : this.path;
  }

  get abieHashPath(): string {
    return (this.isGroup) ? (this.parent as AbieFlatNode).abieHashPath : this.hashPath;
  }

  get path(): string {
    if (!this._path) {
      this._path = [this.asbiepPath, 'ACC-' + this.accNode.manifestId].join('>');
    }
    return this._path;
  }

  get hashPath(): string {
    if (!this._hashPath) {
      this._hashPath = sha256(this.path);
    }
    return this._hashPath;
  }

  get cardinalityMin(): number {
    return 1;
  }

  get cardinalityMax(): number {
    return 1;
  }

  get ccDeprecated(): boolean {
    return this.asccpNode.deprecated || this.accNode.deprecated;
  }

  protected resetCachedPath() {
    this._asbiepPath = undefined;
    this._path = undefined;
    this._asbiepHashPath = undefined;
    this._hashPath = undefined;
  }
}

export class AsbiepFlatNode extends AbieFlatNode {
  private _asbiePath: string;
  private _asbieHashPath: string;

  intermediateAccNodes: CcGraphNode[];
  asccNode: CcGraphNode;

  private _cardinalityMin: number = undefined;
  private _cardinalityMax: number = undefined;

  constructor() {
    super();
    this.bieType = 'ASBIEP';
  }

  get asbieId(): number {
    return this.bieId;
  }

  set asbieId(asbieId: number) {
    this.bieId = asbieId;
  }

  get type(): string {
    if (this.name === 'Extension') {
      return this.bieType + '-EXTENSION';
    }
    return this.bieType;
  }

  get isGroup(): boolean {
    return this.accNode.componentType.endsWith('Group');
  }

  get isChoice(): boolean {
    return this.accNode.componentType.endsWith('Choice');
  }

  get asbiePath(): string {
    if (!this._asbiePath) {
      let arr;
      if (this.intermediateAccNodes && this.intermediateAccNodes.length > 0) {
        arr = [(this.parent as AsbiepFlatNode).asbiepPath, this.intermediateAccNodes.map(e => getKey(e)).join('>')];
      } else {
        arr = [(this.parent as BieFlatNode).path, ];
      }
      arr.push('ASCC-' + this.asccNode.manifestId);
      this._asbiePath = arr.join('>');
    }
    return this._asbiePath;
  }

  get asbieHashPath(): string {
    if (!this._asbieHashPath) {
      this._asbieHashPath = sha256(this.asbiePath);
    }
    return this._asbieHashPath;
  }

  get asbiepPath(): string {
    if (!this._asbiepPath) {
      if (this.reused) {
        this._asbiepPath = 'ASCCP-' + this.asccpNode.manifestId;
      } else {
        this._asbiepPath = [this.asbiePath, 'ASCCP-' + this.asccpNode.manifestId].join('>');
      }
    }
    return this._asbiepPath;
  }

  get reused(): boolean {
    return this._reused || false;
  }

  set reused(reused: boolean) {
    this._reused = reused;
    this._asbiePath = undefined;
    this._asbieHashPath = undefined;
    this.resetCachedPath();
  }

  get cardinalityMin(): number {
    if (!!this._detail && !!(this._detail as BieEditAsbiepNodeDetail).asbie.cardinalityMin) {
      return (this._detail as BieEditAsbiepNodeDetail).asbie.cardinalityMin;
    }
    if (this._cardinalityMin === undefined) {
      return this.asccNode.cardinalityMin;
    }
    return this._cardinalityMin;
  }

  set cardinalityMin(cardinalityMin: number) {
    this._cardinalityMin = cardinalityMin;
  }

  get cardinalityMax(): number {
    if (!!this._detail && !!(this._detail as BieEditAsbiepNodeDetail).asbie.cardinalityMax) {
      return (this._detail as BieEditAsbiepNodeDetail).asbie.cardinalityMax;
    }
    if (this._cardinalityMax === undefined) {
      return this.asccNode.cardinalityMax;
    }
    return this._cardinalityMax;
  }

  set cardinalityMax(cardinalityMax: number) {
    this._cardinalityMax = cardinalityMax;
  }

  get ccDeprecated(): boolean {
    return this.asccpNode.deprecated || this.accNode.deprecated || this.asccNode.deprecated;
  }

}

export class BbiepFlatNode extends BieFlatNodeImpl {
  bbiepId: number;
  private _bbiePath: string;
  private _bbiepPath: string;
  private _bdtPath: string;
  private _bbieHashPath: string;
  private _bbiepHashPath: string;
  private _bdtHashPath: string;

  intermediateAccNodes: CcGraphNode[];

  bccNode: CcGraphNode;
  bccpNode: CcGraphNode;
  bdtNode: CcGraphNode;

  private _cardinalityMin: number = undefined;
  private _cardinalityMax: number = undefined;

  constructor() {
    super();
    this.bieType = 'BBIEP';
  }

  get bbieId(): number {
    return this.bieId;
  }

  set bbieId(bbieId: number) {
    this.bieId = bbieId;
  }

  get type(): string {
    if (this.entityType === 'Attribute') {
      return this.bieType + '-ATTRIBUTE';
    }
    return this.bieType;
  }

  get entityType(): string {
    return this.bccNode.entityType;
  }

  get expandable(): boolean {
    // BBIE children are a bounded SC list, not another association subtree.
    // Resolve it before deciding whether the lazy node has anything to expand.
    return super.expandable && this.children.some(child => child.cardinalityMax > 0);
  }

  set expandable(expandable: boolean) {
    super.expandable = expandable;
  }

  get bbiePath(): string {
    if (!this._bbiePath) {
      let arr;
      if (this.intermediateAccNodes && this.intermediateAccNodes.length > 0) {
        arr = [(this.parent as AsbiepFlatNode).asbiepPath, this.intermediateAccNodes.map(e => getKey(e)).join('>')];
      } else {
        arr = [(this.parent as BieFlatNode).path, ];
      }
      arr.push('BCC-' + this.bccNode.manifestId);
      this._bbiePath = arr.join('>');
    }
    return this._bbiePath;
  }

  get bbieHashPath(): string {
    if (!this._bbieHashPath) {
      this._bbieHashPath = sha256(this.bbiePath);
    }
    return this._bbieHashPath;
  }

  get bbiepPath(): string {
    if (!this._bbiepPath) {
      this._bbiepPath = [this.bbiePath, 'BCCP-' + this.bccpNode.manifestId].join('>');
    }
    return this._bbiepPath;
  }

  get bbiepHashPath(): string {
    if (!this._bbiepHashPath) {
      this._bbiepHashPath = sha256(this.bbiepPath);
    }
    return this._bbiepHashPath;
  }

  get bdtPath(): string {
    if (!this._bdtPath) {
      this._bdtPath = [this.bbiepPath, 'DT-' + this.bdtNode.manifestId].join('>');
    }
    return this._bdtPath;
  }

  get bdtHashPath(): string {
    if (!this._bdtHashPath) {
      this._bdtHashPath = sha256(this.bdtPath);
    }
    return this._bdtHashPath;
  }

  get path(): string {
    return this.bdtPath;
  }

  get hashPath(): string {
    return this.bdtHashPath;
  }

  get cardinalityMin(): number {
    if (!!this._detail && !!(this._detail as BieEditBbiepNodeDetail).bbie.cardinalityMin) {
      return (this._detail as BieEditBbiepNodeDetail).bbie.cardinalityMin;
    }
    if (this._cardinalityMin === undefined) {
      return this.bccNode.cardinalityMin;
    }
    return this._cardinalityMin;
  }

  set cardinalityMin(cardinalityMin: number) {
    this._cardinalityMin = cardinalityMin;
  }

  get cardinalityMax(): number {
    if (!!this._detail && !!(this._detail as BieEditBbiepNodeDetail).bbie.cardinalityMax) {
      return (this._detail as BieEditBbiepNodeDetail).bbie.cardinalityMax;
    }
    if (this._cardinalityMax === undefined) {
      return this.bccNode.cardinalityMax;
    }
    return this._cardinalityMax;
  }

  set cardinalityMax(cardinalityMax: number) {
    this._cardinalityMax = cardinalityMax;
  }

  get ccDeprecated(): boolean {
    return this.bccpNode.deprecated || this.bdtNode.deprecated || this.bccNode.deprecated;
  }
}

export class BbieScFlatNode extends BieFlatNodeImpl {
  bbieId: number;
  private _bbieScPath: string;
  private _bbieScHashPath: string;

  bccNode: CcGraphNode;
  bdtScNode: CcGraphNode;
  bdtNode: CcGraphNode;

  private _cardinalityMin: number = undefined;
  private _cardinalityMax: number = undefined;

  constructor() {
    super();
    this.bieType = 'BBIE_SC';
  }

  get bbieScId(): number {
    return this.bieId;
  }

  set bbieScId(bbieScId: number) {
    this.bieId = bbieScId;
  }

  get bbieScPath(): string {
    if (!this._bbieScPath) {
      this._bbieScPath = [(this.parent as BieFlatNode).path, 'DT_SC-' + this.bdtScNode.manifestId].join('>');
    }
    return this._bbieScPath;
  }

  get bbieScHashPath(): string {
    if (!this._bbieScHashPath) {
      this._bbieScHashPath = sha256(this.bbieScPath);
    }
    return this._bbieScHashPath;
  }

  get path(): string {
    return this.bbieScPath;
  }

  get hashPath(): string {
    return this.bbieScHashPath;
  }

  get cardinalityMin(): number {
    if (!!this._detail && !!(this._detail as BieEditBbieScNodeDetail).bbieSc.cardinalityMin) {
      return (this._detail as BieEditBbieScNodeDetail).bbieSc.cardinalityMin;
    }
    if (this._cardinalityMin === undefined) {
      return this.bdtScNode.cardinalityMin;
    }
    return this._cardinalityMin;
  }

  set cardinalityMin(cardinalityMin: number) {
    this._cardinalityMin = cardinalityMin;
  }

  get cardinalityMax(): number {
    if (!!this._detail && !!(this._detail as BieEditBbieScNodeDetail).bbieSc.cardinalityMax) {
      return (this._detail as BieEditBbieScNodeDetail).bbieSc.cardinalityMax;
    }
    if (this._cardinalityMax === undefined) {
      return this.bdtScNode.cardinalityMax;
    }
    return this._cardinalityMax;
  }

  set cardinalityMax(cardinalityMax: number) {
    this._cardinalityMax = cardinalityMax;
  }

  get ccDeprecated(): boolean {
    return this.bdtScNode.deprecated;
  }
}

export class WrappedBieFlatNode implements BieFlatNode {
  _node: BieFlatNode;
  private _childrenOverride: FlatNode[];
  private _hasChildrenOverride = false;

  constructor(node: BieFlatNode) {
    this._node = node;
  }

  get self(): BieFlatNode {
    return this._node;
  }

  get bieId(): number {
    return this._node.bieId;
  }

  set bieId(bieId: number) {
    this._node.bieId = bieId;
  }

  get bieType(): string {
    return this._node.bieType;
  }

  get typeClass(): string {
    const type = this.type;
    if (!type) {
      return this._node?.bieType || '';
    }
    switch (type.toUpperCase()) {
      case 'ASBIEP':
        return (this._node as AsbiepFlatNode).type || this._node.bieType || '';
      case 'BBIEP':
        return (this._node as BbiepFlatNode).type || this._node.bieType || '';
      case 'BBIE_SC':
        return (this._node as BbieScFlatNode).type || this._node.bieType || '';
      default:
        return this._node?.bieType || '';
    }
  }

  get topLevelAsbiepId(): number {
    return this._node.topLevelAsbiepId;
  }

  get basedTopLevelAsbiepId(): number | undefined {
    return this._node.basedTopLevelAsbiepId;
  }

  get required(): boolean {
    return this._node.required;
  }

  get path(): string {
    return this._node.path;
  }

  get hashPath(): string {
    return this._node.hashPath;
  }

  get detail(): BieEditNodeDetail {
    return this._node.detail;
  }

  get name(): string {
    return this._node.name;
  }

  set name(name: string) {
    this._node.name = name;
  }

  get displayName(): string {
    return this._node.displayName;
  }

  set displayName(displayName: string) {
    this._node.displayName = displayName;
  }

  get level(): number {
    return this._node.level;
  }

  set level(level: number) {
    this._node.level = level;
  }

  get expanded(): boolean {
    return this._node.expanded;
  }

  set expanded(expanded: boolean) {
    this._node.expanded = expanded;
  }

  get expandable(): boolean {
    return this._node.expandable;
  }

  set expandable(expandable: boolean) {
    this._node.expandable = expandable;
  }

  get parent(): FlatNode {
    return this._node.parent;
  }

  set parent(parent: FlatNode) {
    this._node.parent = parent;
  }

  get type(): string {
    return this._node.type;
  }

  get isGroup(): boolean {
    return this._node.isGroup;
  }

  get isCycle(): boolean {
    return this._node.isCycle;
  }

  get isChanged(): boolean {
    return this._node.isChanged;
  }

  get isChoice(): boolean {
    return this._node.isChoice;
  }

  getChildren(options?: { filtered?: boolean }): FlatNode[] {
    const children = this._hasChildrenOverride ? this._childrenOverride :
      (this._node.getChildren ? this._node.getChildren() : this._node.children || []);
    const filters = options?.filtered ? (this._node as BieFlatNodeImpl).dataSource?.filters : undefined;
    return filters ? filters.visibleChildren(children as BieFlatNode[]) : children;
  }

  get children(): FlatNode[] {
    return this.getChildren({ filtered: true });
  }

  set children(children: FlatNode[]) {
    this._childrenOverride = children || [];
    this._hasChildrenOverride = true;
  }

  get parents(): WrappedBieFlatNode[] {
    let node: WrappedBieFlatNode = this;
    const result: WrappedBieFlatNode[] = [node];
    const visited = new Set<FlatNode>();
    visited.add(node);
    while (node.parent) {
      if (visited.has(node.parent)) {
        break;
      }
      visited.add(node.parent);
      if (!(node.parent as WrappedBieFlatNode).isGroup) {
        result.push(node.parent as WrappedBieFlatNode);
      }
      node = node.parent as WrappedBieFlatNode;
    }
    return result.reverse();
  }

  get used(): boolean {
    return this._node.used;
  }

  set used(used: boolean) {
    this._node.used = used;
  }

  get reused(): boolean {
    return this._node.reused;
  }

  get inherited(): boolean {
    return this._node.inherited;
  }

  get locked(): boolean {
    return this._node.locked;
  }

  reset() {
    this._node.reset();
  }

  addChangeListener(listener: ChangeListener<BieFlatNode>) {
    this._node.addChangeListener(listener);
  }

  removeChangeListener(listener: ChangeListener<BieFlatNode>) {
    this._node.removeChangeListener(listener);
  }

  fireChangeEvent(propertyName: string, val: any) {
    this._node.fireChangeEvent(propertyName, val);
  }

  get deprecated(): boolean {
    return this._node.deprecated;
  }

  get ccDeprecated(): boolean {
    return this._node.ccDeprecated;
  }

  get inverseMode(): boolean {
    return this._node.inverseMode;
  }

  get rootNode(): BieEditAbieNode {
    return this._node.rootNode;
  }

  get cardinalityMin(): number {
    return this._node.cardinalityMin;
  }

  get cardinalityMax(): number {
    return this._node.cardinalityMax;
  }

  get showCopyLinkIcon(): boolean {
    return this._node.showCopyLinkIcon;
  }

  set showCopyLinkIcon(showCopyLinkIcon: boolean) {
    this._node.showCopyLinkIcon = showCopyLinkIcon;
  }

  get queryPath(): string {
    return this._node.queryPath;
  }
}

export class TopLevelAsbiepSummary {
  library: LibrarySummary;
  release: ReleaseSummary;

  topLevelAsbiepId: number;
  basedTopLevelAsbiepId: number;
  asbiepId: number;
  guid: string;

  den: string;
  propertyTerm: string;
  displayName: string;
  version: string;
  status: string;
  state: string;
  deprecated: boolean;
  inverseMode: boolean;

  owner: ScoreUser;
  created: WhoAndWhen;
  lastUpdated: WhoAndWhen;
}

export class AbieDetails {
  abieId: number;
  guid: string;
  basedAcc: AccSummary;

  path: string;
  hashPath: string;
  definition: string;
  remark: string;
  bizTerm: string;
  ownerTopLevelAsbiep: TopLevelAsbiepSummary;

  owner: ScoreUser;
  created: WhoAndWhen;
  lastUpdated: WhoAndWhen;
}

export class AsbieDetails {
  asbieId: number;
  guid: string;
  basedAscc: AsccSummary;

  path: string;
  hashPath: string;
  fromAbieId: number;
  toAsbiepId: number;
  cardinality: Cardinality;
  definition: string;
  remark: string;
  nillable: boolean;
  deprecated: boolean;
  used: boolean;
  ownerTopLevelAsbiep: TopLevelAsbiepSummary;

  owner: ScoreUser;
  created: WhoAndWhen;
  lastUpdated: WhoAndWhen;
}

export class AsbiepDetails {
  asbiepId: number;
  guid: string;
  basedAsccp: AsccpSummary;
  roleOfAbieId: number;

  path: string;
  hashPath: string;
  definition: string;
  remark: string;
  bizTerm: string;
  displayName: string;
  supportDocList: AsbiepSupportDoc[];
  ownerTopLevelAsbiep: TopLevelAsbiepSummary;

  owner: ScoreUser;
  created: WhoAndWhen;
  lastUpdated: WhoAndWhen;
}

export class BbieDetails {
  bbieId: number;
  guid: string;
  basedBcc: BccSummary;

  path: string;
  hashPath: string;
  fromAbieId: number;
  toBbiepId: number;
  cardinality: Cardinality;
  primitiveRestriction: PrimitiveRestriction;
  valueConstraint: ValueConstraint;
  facet: Facet;
  definition: string;
  remark: string;
  example: string;
  nillable: boolean;
  deprecated: boolean;
  used: boolean;
  ownerTopLevelAsbiep: TopLevelAsbiepSummary;

  owner: ScoreUser;
  created: WhoAndWhen;
  lastUpdated: WhoAndWhen;
}

export class BbiepDetails {
  bbiepId: number;
  guid: string;
  basedBccp: BccpSummary;

  path: string;
  hashPath: string;
  definition: string;
  remark: string;
  bizTerm: string;
  valueConstraint: ValueConstraint;
  displayName: string;
  ownerTopLevelAsbiep: TopLevelAsbiepSummary;

  owner: ScoreUser;
  created: WhoAndWhen;
  lastUpdated: WhoAndWhen;
}

export class BdtDetail {
  private _node: BbiepFlatNode | BbieScFlatNode;

  guid: string;
  cardinalityMin: number;
  cardinalityMax: number;
  propertyTerm: string;
  representationTerm: string;
  definition: string;
  state: string;
  den: string;

  constructor(node: BbiepFlatNode | BbieScFlatNode) {
    this._node = node;
  }

  get bdtManifestId(): number {
    return this._node.bdtNode.manifestId;
  }
}

export class BdtScDetail {
  dtScManifestId: number;
  cardinalityMin: number;
  cardinalityMax: number;
  propertyTerm: string;
  representationTerm: string;
  definition: string;
  state: string;
  defaultValue: string;
  fixedValue: string;
  fixedOrDefault: string;
  cdtPrimitives: string[];
}

export class BbieScDetails {
  bbieScId: number;
  guid: string;
  basedDtSc: DtScSummary;
  bbieId: number;

  path: string;
  hashPath: string;
  cardinality: Cardinality;
  primitiveRestriction: PrimitiveRestriction;
  valueConstraint: ValueConstraint;
  facet: Facet;
  definition: string;
  remark: string;
  bizTerm: string;
  displayName: string;
  example: string;
  deprecated: boolean;
  used: boolean;
  ownerTopLevelAsbiep: TopLevelAsbiepSummary;

  owner: ScoreUser;
  created: WhoAndWhen;
  lastUpdated: WhoAndWhen;
}

export class AbieDetail {
  private _node: AbieFlatNode | AsbiepFlatNode;

  ownerTopLevelAsbiepId: number;
  abieId: number;
  guid: string;
  den: string;

  private _version: string;
  private _status: string;
  private _remark: string;
  private _bizTerm: string;
  private _definition: string;

  constructor(node: AbieFlatNode | AsbiepFlatNode) {
    this._node = node;
  }

  get version(): string {
    return this._version;
  }

  set version(value: string) {
    this._version = value;
    this._node.fireChangeEvent('version', value);
  }

  get status(): string {
    return this._status;
  }

  set status(value: string) {
    this._status = value;
    this._node.fireChangeEvent('status', value);
  }

  get remark(): string {
    return this._remark;
  }

  set remark(value: string) {
    this._remark = value;
    this._node.fireChangeEvent('remark', value);
  }

  get bizTerm(): string {
    return this._bizTerm;
  }

  set bizTerm(value: string) {
    this._bizTerm = value;
    this._node.fireChangeEvent('bizTerm', value);
  }

  get definition(): string {
    return this._definition;
  }

  set definition(value: string) {
    this._definition = value;
    this._node.fireChangeEvent('definition', value);
  }

  get path(): string {
    return this._node.abiePath;
  }

  get hashPath(): string {
    return this._node.abieHashPath;
  }

  get basedAccManifestId(): number {
    return this._node.accNode.manifestId;
  }

  update(obj?: AbieDetails) {
    if (obj) {
      this.ownerTopLevelAsbiepId = obj.ownerTopLevelAsbiep.topLevelAsbiepId;
      this.abieId = obj.abieId;
      this.guid = obj.guid;
      this.version = obj.ownerTopLevelAsbiep.version;
      this.status = obj.ownerTopLevelAsbiep.status;
      this.remark = obj.remark;
      this.bizTerm = obj.bizTerm;
      this.definition = obj.definition;
    }
  }

  get hashCode(): number {
    return hashCode4Array(
      this.abieId, this.guid,
      this.version, this.status, this.remark, this.bizTerm, this.definition
    );
  }

  get json(): any {
    return {
      abieId: this.abieId,
      guid: this.guid,
      version: this.version,
      status: this.status,
      remark: this.remark,
      bizTerm: this.bizTerm,
      definition: this.definition,
      basedAccManifestId: this.basedAccManifestId,
      path: this.path,
      hashPath: this.hashPath
    };
  }
}

export class AsbieDetail {
  private _node: AsbiepFlatNode;

  ownerTopLevelAsbiepId: number;
  asbieId: number;
  toAsbiepId: number;
  guid: string;
  seqKey: number;
  private _definition: string;
  private _cardinalityMin: number;
  private _cardinalityMax: number;
  private _nillable: boolean;
  private _remark: string;
  private _deprecated: boolean;

  constructor(node: AsbiepFlatNode) {
    this._node = node;
  }

  get definition(): string {
    return this._definition;
  }

  set definition(value: string) {
    this._definition = value;
    this._node.fireChangeEvent('definition', value);
  }

  get cardinalityMin(): number {
    return this._cardinalityMin;
  }

  set cardinalityMin(value: number) {
    this._cardinalityMin = value;
    this._node.cardinalityMin = value;
    this._node.fireChangeEvent('cardinalityMin', value);
  }

  get cardinalityMax(): number {
    return this._cardinalityMax;
  }

  set cardinalityMax(value: number) {
    this._cardinalityMax = value;
    this._node.cardinalityMax = value;
    this._node.fireChangeEvent('cardinalityMax', value);
  }

  get nillable(): boolean {
    return this._nillable;
  }

  set nillable(value: boolean) {
    this._nillable = value;
    this._node.bieNillable = value;
    this._node.fireChangeEvent('nillable', value);
  }

  get remark(): string {
    return this._remark;
  }

  set remark(value: string) {
    this._remark = value;
    this._node.fireChangeEvent('remark', value);
  }

  get deprecated(): boolean {
    return this._deprecated;
  }

  set deprecated(value: boolean) {
    this._deprecated = value;
    this._node.deprecated = value;
    this._node.fireChangeEvent('deprecated', value);
  }

  get used(): boolean {
    return this._node.used as boolean;
  }

  get basedAsccManifestId(): number {
    return this._node.asccNode.manifestId;
  }

  get path(): string {
    return this._node.asbiePath;
  }

  get hashPath(): string {
    return this._node.asbieHashPath;
  }

  get fromAbiePath(): string {
    return (this._node.parent as AbieFlatNode).abiePath;
  }

  get fromAbieHashPath(): string {
    return (this._node.parent as AbieFlatNode).abieHashPath;
  }

  get toAsbiepPath(): string {
    return this._node.asbiepPath;
  }

  get toAsbiepHashPath(): string {
    return this._node.asbiepHashPath;
  }

  update(obj?: AsbieDetails) {
    if (obj) {
      this.ownerTopLevelAsbiepId = obj.ownerTopLevelAsbiep.topLevelAsbiepId;
      this.asbieId = obj.asbieId;
      this.toAsbiepId = obj.toAsbiepId;
      this.guid = obj.guid;
      this.definition = obj.definition;
      this.cardinalityMin = obj.cardinality.min;
      this.cardinalityMax = obj.cardinality.max;
      this.nillable = obj.nillable;
      this.remark = obj.remark;
      this.deprecated = obj.deprecated;
      this.seqKey = 0;
    }
  }

  get hashCode(): number {
    return hashCode4Array(
      this.asbieId, this.guid,
      this.definition, this.cardinalityMin, this.cardinalityMax,
      this.nillable, this.deprecated, this.remark,
      this.seqKey
    );
  }

  get json(): any {
    return {
      asbieId: this.asbieId,
      guid: this.guid,
      definition: this.definition,
      cardinalityMin: this.cardinalityMin,
      cardinalityMax: this.cardinalityMax,
      nillable: this.nillable,
      remark: this.remark,
      seqKey: this.seqKey,
      used: this.used,
      deprecated: this.deprecated,
      basedAsccManifestId: this.basedAsccManifestId,
      path: this.path,
      hashPath: this.hashPath,
      fromAbiePath: this.fromAbiePath,
      fromAbieHashPath: this.fromAbieHashPath,
      toAsbiepPath: this.toAsbiepPath,
      toAsbiepHashPath: this.toAsbiepHashPath
    };
  }
}

export class AsbiepSupportDoc {
  asbiepSupportDocId: number;
  asbiepId: number;
  content: string;
  description: string;
}

export class AsbiepDetail {
  private _node: AbieFlatNode | AsbiepFlatNode;

  ownerTopLevelAsbiepId: number;
  asbiepId: number;
  guid: string;
  roleOfAbieId: number;
  private _remark: string;
  private _bizTerm: string;
  private _definition: string;
  private _supportDocList: AsbiepSupportDoc[] = [];

  constructor(node: AbieFlatNode | AsbiepFlatNode) {
    this._node = node;
  }

  get remark(): string {
    return this._remark;
  }

  set remark(value: string) {
    this._remark = value;
    this._node.fireChangeEvent('remark', value);
  }

  get bizTerm(): string {
    return this._bizTerm;
  }

  set bizTerm(value: string) {
    this._bizTerm = value;
    this._node.fireChangeEvent('bizTerm', value);
  }

  get definition(): string {
    return this._definition;
  }

  set definition(value: string) {
    this._definition = value;
    this._node.fireChangeEvent('definition', value);
  }

  get supportDocList(): AsbiepSupportDoc[] {
    return this._supportDocList || [];
  }

  set supportDocList(value: AsbiepSupportDoc[]) {
    this._supportDocList = value;
    this._node.fireChangeEvent('supportDocList', value);
  }

  get displayName(): string {
    return this._node.displayName;
  }

  set displayName(value: string) {
    this._node.displayName = value;
  }

  get basedAsccpManifestId(): number {
    return this._node.asccpNode.manifestId;
  }

  get path(): string {
    return this._node.asbiepPath;
  }

  get hashPath(): string {
    return this._node.asbiepHashPath;
  }

  get roleOfAbiePath(): string {
    return this._node.abiePath;
  }

  get roleOfAbieHashPath(): string {
    return this._node.abieHashPath;
  }

  update(obj?: AsbiepDetails) {
    if (obj) {
      this.ownerTopLevelAsbiepId = obj.ownerTopLevelAsbiep.topLevelAsbiepId;
      this.asbiepId = obj.asbiepId;
      this.guid = obj.guid;
      this.roleOfAbieId = obj.roleOfAbieId;
      this.remark = obj.remark;
      this.bizTerm = obj.bizTerm;
      this.definition = obj.definition;
      this.displayName = obj.displayName;
      this.supportDocList = obj.supportDocList || [];

      // Add an empty obj to display initial input fields.
      if (this.supportDocList.length === 0) {
        this.supportDocList.push(new AsbiepSupportDoc());
      }
    }
  }

  get hashCode(): number {
    return hashCode4Array(
      this.asbiepId, this.guid, this.roleOfAbieId,
      this.remark, this.bizTerm, this.definition, this.supportDocList,
      ((!!this.displayName && this.displayName !== this._node.name) ? this.displayName : undefined)
    );
  }

  get json(): any {
    return {
      asbiepId: this.asbiepId,
      guid: this.guid,
      roleOfAbieId: this.roleOfAbieId,
      remark: this.remark,
      bizTerm: this.bizTerm,
      supportDocList: this.supportDocList,
      definition: this.definition,
      displayName: this.displayName,
      basedAsccpManifestId: this.basedAsccpManifestId,
      path: this.path,
      hashPath: this.hashPath,
      roleOfAbiePath: this.roleOfAbiePath,
      roleOfAbieHashPath: this.roleOfAbieHashPath
    };
  }
}

export class BbieDetail {
  private _node: BbiepFlatNode;

  ownerTopLevelAsbiepId: number;
  bbieId: number;
  guid: string;
  seqKey: number;
  private _cardinalityMin: number;
  private _cardinalityMax: number;
  private _facetMinLength: number;
  private _facetMaxLength: number;
  private _facetPattern: string;
  private _nillable: boolean;
  private _remark: string;
  private _definition: string;
  private _defaultValue: string;
  private _fixedValue: string;
  fixedOrDefault: string;
  private _example: string;
  private _deprecated: boolean;

  valueDomainType: string;
  private _xbtManifestId: number;
  private _codeListManifestId: number;
  private _agencyIdListManifestId: number;

  constructor(node: BbiepFlatNode) {
    this._node = node;
  }

  get cardinalityMin(): number {
    return this._cardinalityMin;
  }

  set cardinalityMin(value: number) {
    this._cardinalityMin = value;
    this._node.cardinalityMin = value;
    this._node.fireChangeEvent('cardinalityMin', value);
  }

  get cardinalityMax(): number {
    return this._cardinalityMax;
  }

  set cardinalityMax(value: number) {
    this._cardinalityMax = value;
    this._node.cardinalityMax = value;
    this._node.fireChangeEvent('cardinalityMax', value);
  }

  get facetMinLength(): number {
    return this._facetMinLength;
  }

  set facetMinLength(value: number) {
    this._facetMinLength = value;
    this._node.fireChangeEvent('facetMinLength', value);
  }

  get facetMaxLength(): number {
    return this._facetMaxLength;
  }

  set facetMaxLength(value: number) {
    this._facetMaxLength = value;
    this._node.fireChangeEvent('facetMaxLength', value);
  }

  get facetPattern(): string {
    return this._facetPattern;
  }

  set facetPattern(value: string) {
    this._facetPattern = value;
    this._node.fireChangeEvent('facetPattern', value);
  }

  get nillable(): boolean {
    return this._nillable;
  }

  set nillable(value: boolean) {
    this._nillable = value;
    this._node.bieNillable = value;
    this._node.fireChangeEvent('nillable', value);
  }

  get remark(): string {
    return this._remark;
  }

  set remark(value: string) {
    this._remark = value;
    this._node.fireChangeEvent('remark', value);
  }

  get definition(): string {
    return this._definition;
  }

  set definition(value: string) {
    this._definition = value;
    this._node.fireChangeEvent('definition', value);
  }

  get defaultValue(): string {
    return this._defaultValue;
  }

  set defaultValue(value: string) {
    this._defaultValue = value;
    this._node.fireChangeEvent('defaultValue', value);
  }

  get fixedValue(): string {
    return this._fixedValue;
  }

  set fixedValue(value: string) {
    this._fixedValue = value;
    this._node.fireChangeEvent('fixedValue', value);
  }

  get example(): string {
    return this._example;
  }

  set example(value: string) {
    this._example = value;
    this._node.fireChangeEvent('example', value);
  }

  get deprecated(): boolean {
    return this._deprecated;
  }

  set deprecated(value: boolean) {
    this._deprecated = value;
    this._node.deprecated = value;
    this._node.fireChangeEvent('deprecated', value);
  }

  get xbtManifestId(): number {
    return this._xbtManifestId;
  }

  set xbtManifestId(value: number) {
    this._xbtManifestId = value;
    this._node.fireChangeEvent('xbtManifestId', value);
  }

  get codeListManifestId(): number {
    return this._codeListManifestId;
  }

  set codeListManifestId(value: number) {
    this._codeListManifestId = value;
    this._node.fireChangeEvent('codeListManifestId', value);
  }

  get agencyIdListManifestId(): number {
    return this._agencyIdListManifestId;
  }

  set agencyIdListManifestId(value: number) {
    this._agencyIdListManifestId = value;
    this._node.fireChangeEvent('agencyIdListManifestId', value);
  }

  get used(): boolean {
    return this._node.used as boolean;
  }

  get basedBccManifestId(): number {
    return this._node.bccNode.manifestId;
  }

  get path(): string {
    return this._node.bbiePath;
  }

  get hashPath(): string {
    return this._node.bbieHashPath;
  }

  get fromAbiePath(): string {
    return (this._node.parent as AbieFlatNode).abiePath;
  }

  get fromAbieHashPath(): string {
    return (this._node.parent as AbieFlatNode).abieHashPath;
  }

  get toBbiepPath(): string {
    return this._node.bbiepPath;
  }

  get toBbiepHashPath(): string {
    return this._node.bbiepHashPath;
  }

  update(obj?: BbieDetails) {
    if (obj) {
      this.ownerTopLevelAsbiepId = obj.ownerTopLevelAsbiep.topLevelAsbiepId;
      this.bbieId = obj.bbieId;
      this.guid = obj.guid;
      this.remark = obj.remark;
      this.definition = obj.definition;
      this.cardinalityMin = obj.cardinality.min;
      this.cardinalityMax = obj.cardinality.max;
      if (!!obj.facet) {
        this.facetMinLength = obj.facet.minLength;
        this.facetMaxLength = obj.facet.maxLength;
        this.facetPattern = obj.facet.pattern;
      }
      this.definition = obj.definition;
      this.deprecated = obj.deprecated;
      this.nillable = obj.nillable;
      this.remark = obj.remark;
      if (!!obj.valueConstraint) {
        this.defaultValue = obj.valueConstraint.defaultValue;
        this.fixedValue = obj.valueConstraint.fixedValue;
      }
      this.example = obj.example;
      if (obj.primitiveRestriction.agencyIdListManifestId) {
        this.agencyIdListManifestId = obj.primitiveRestriction.agencyIdListManifestId;
        this.valueDomainType = 'Agency';
      } else if (obj.primitiveRestriction.codeListManifestId) {
        this.codeListManifestId = obj.primitiveRestriction.codeListManifestId;
        this.valueDomainType = 'Code';
      } else {
        this.xbtManifestId = obj.primitiveRestriction.xbtManifestId;
        this.valueDomainType = 'Primitive';
      }
      this.seqKey = 0;
    }
  }

  get hashCode(): number {
    return hashCode4Array(
      this.bbieId, this.guid, this.definition, this.cardinalityMin, this.cardinalityMax,
      this.facetMinLength, this.facetMaxLength, this.facetPattern,
      this.nillable, this.deprecated,
      this.remark, this.example, this.defaultValue, this.fixedValue,
      this.xbtManifestId, this.codeListManifestId, this.agencyIdListManifestId,
      this.seqKey
    );
  }

  get json(): any {
    return {
      bbieId: this.bbieId,
      guid: this.guid,
      definition: this.definition,
      cardinalityMin: this.cardinalityMin,
      cardinalityMax: this.cardinalityMax,
      facetMinLength: this.facetMinLength,
      facetMaxLength: this.facetMaxLength,
      facetPattern: this.facetPattern,
      nillable: this.nillable,
      deprecated: this.deprecated,
      remark: this.remark,
      example: this.example,
      defaultValue: this.defaultValue,
      fixedValue: this.fixedValue,
      xbtManifestId: this.xbtManifestId,
      codeListManifestId: this.codeListManifestId,
      agencyIdListManifestId: this.agencyIdListManifestId,
      seqKey: this.seqKey,
      used: this.used,
      basedBccManifestId: this.basedBccManifestId,
      path: this.path,
      hashPath: this.hashPath,
      fromAbiePath: this.fromAbiePath,
      fromAbieHashPath: this.fromAbieHashPath,
      toBbiepPath: this.toBbiepPath,
      toBbiepHashPath: this.toBbiepHashPath
    };
  }
}

export class BbiepDetail {
  private _node: BbiepFlatNode;

  ownerTopLevelAsbiepId: number;
  bbiepId: number;
  guid: string;
  private _remark: string;
  private _bizTerm: string;
  private _definition: string;

  constructor(node: BbiepFlatNode) {
    this._node = node;
  }

  get remark(): string {
    return this._remark;
  }

  set remark(value: string) {
    this._remark = value;
    this._node.fireChangeEvent('remark', value);
  }

  get bizTerm(): string {
    return this._bizTerm;
  }

  set bizTerm(value: string) {
    this._bizTerm = value;
    this._node.fireChangeEvent('bizTerm', value);
  }

  get definition(): string {
    return this._definition;
  }

  set definition(value: string) {
    this._definition = value;
    this._node.fireChangeEvent('definition', value);
  }

  get displayName(): string {
    return this._node.displayName;
  }

  set displayName(value: string) {
    this._node.displayName = value;
  }

  get path(): string {
    return this._node.bbiepPath;
  }

  get hashPath(): string {
    return this._node.bbiepHashPath;
  }

  get basedBccpManifestId(): number {
    return this._node.bccpNode.manifestId;
  }

  update(obj?: BbiepDetails) {
    if (obj) {
      this.ownerTopLevelAsbiepId = obj.ownerTopLevelAsbiep.topLevelAsbiepId;
      this.bbiepId = obj.bbiepId;
      this.guid = obj.guid;
      this.definition = obj.definition;
      this.remark = obj.remark;
      this.bizTerm = obj.bizTerm;
      this.displayName = obj.displayName;
    }
  }

  get hashCode(): number {
    return hashCode4Array(
      this.bbiepId, this.guid, this.definition, this.remark, this.bizTerm,
      ((!!this.displayName && this.displayName !== this._node.name) ? this.displayName : undefined)
    );
  }

  get json(): any {
    return {
      bbiepId: this.bbiepId,
      guid: this.guid,
      definition: this.definition,
      remark: this.remark,
      bizTerm: this.bizTerm,
      displayName: this.displayName,
      basedBccpManifestId: this.basedBccpManifestId,
      path: this.path,
      hashPath: this.hashPath
    };
  }
}

export class BbieScDetail {
  private _node: BbieScFlatNode;

  ownerTopLevelAsbiepId: number;
  bbieScId: number;
  guid: string;
  private _cardinalityMin: number;
  private _cardinalityMax: number;
  private _facetMinLength: number;
  private _facetMaxLength: number;
  private _facetPattern: string;
  private _remark: string;
  private _bizTerm: string;
  private _definition: string;
  private _defaultValue: string;
  private _fixedValue: string;
  fixedOrDefault: string;
  private _example: string;
  private _deprecated: boolean;

  valueDomainType: string;
  private _xbtManifestId: number;
  private _codeListManifestId: number;
  private _agencyIdListManifestId: number;

  constructor(node: BbieScFlatNode) {
    this._node = node;
  }

  get cardinalityMin(): number {
    return this._cardinalityMin;
  }

  set cardinalityMin(value: number) {
    this._cardinalityMin = value;
    this._node.cardinalityMin = value;
    this._node.fireChangeEvent('cardinalityMin', value);
  }

  get cardinalityMax(): number {
    return this._cardinalityMax;
  }

  set cardinalityMax(value: number) {
    this._cardinalityMax = value;
    this._node.cardinalityMax = value;
    this._node.fireChangeEvent('cardinalityMax', value);
  }

  get facetMinLength(): number {
    return this._facetMinLength;
  }

  set facetMinLength(value: number) {
    this._facetMinLength = value;
    this._node.fireChangeEvent('facetMinLength', value);
  }

  get facetMaxLength(): number {
    return this._facetMaxLength;
  }

  set facetMaxLength(value: number) {
    this._facetMaxLength = value;
    this._node.fireChangeEvent('facetMaxLength', value);
  }

  get facetPattern(): string {
    return this._facetPattern;
  }

  set facetPattern(value: string) {
    this._facetPattern = value;
    this._node.fireChangeEvent('facetPattern', value);
  }

  get remark(): string {
    return this._remark;
  }

  set remark(value: string) {
    this._remark = value;
    this._node.fireChangeEvent('remark', value);
  }

  get bizTerm(): string {
    return this._bizTerm;
  }

  set bizTerm(value: string) {
    this._bizTerm = value;
    this._node.fireChangeEvent('bizTerm', value);
  }

  get definition(): string {
    return this._definition;
  }

  set definition(value: string) {
    this._definition = value;
    this._node.fireChangeEvent('definition', value);
  }

  get displayName(): string {
    return this._node.displayName;
  }

  set displayName(value: string) {
    this._node.displayName = value;
  }

  get defaultValue(): string {
    return this._defaultValue;
  }

  set defaultValue(value: string) {
    this._defaultValue = value;
    this._node.fireChangeEvent('defaultValue', value);
  }

  get fixedValue(): string {
    return this._fixedValue;
  }

  set fixedValue(value: string) {
    this._fixedValue = value;
    this._node.fireChangeEvent('fixedValue', value);
  }

  get example(): string {
    return this._example;
  }

  set example(value: string) {
    this._example = value;
    this._node.fireChangeEvent('example', value);
  }

  get deprecated(): boolean {
    return this._deprecated;
  }

  set deprecated(value: boolean) {
    this._deprecated = value;
    this._node.deprecated = value;
    this._node.fireChangeEvent('deprecated', value);
  }

  get xbtManifestId(): number {
    return this._xbtManifestId;
  }

  set xbtManifestId(value: number) {
    this._xbtManifestId = value;
    this._node.fireChangeEvent('xbtManifestId', value);
  }

  get codeListManifestId(): number {
    return this._codeListManifestId;
  }

  set codeListManifestId(value: number) {
    this._codeListManifestId = value;
    this._node.fireChangeEvent('codeListManifestId', value);
  }

  get agencyIdListManifestId(): number {
    return this._agencyIdListManifestId;
  }

  set agencyIdListManifestId(value: number) {
    this._agencyIdListManifestId = value;
    this._node.fireChangeEvent('agencyIdListManifestId', value);
  }

  get used(): boolean {
    return this._node.used as boolean;
  }

  get basedDtScManifestId(): number {
    return this._node.bdtScNode.manifestId;
  }

  get path(): string {
    return this._node.bbieScPath;
  }

  get hashPath(): string {
    return this._node.bbieScHashPath;
  }

  get bbieHashPath(): string {
    return (this._node.parent as BbiepFlatNode).bbieHashPath;
  }

  update(obj?: BbieScDetails) {
    if (obj) {
      this.ownerTopLevelAsbiepId = obj.ownerTopLevelAsbiep.topLevelAsbiepId;
      this.bbieScId = obj.bbieScId;
      this.guid = obj.guid;
      this.cardinalityMin = obj.cardinality.min;
      this.cardinalityMax = obj.cardinality.max;
      if (!!obj.facet) {
        this.facetMinLength = obj.facet.minLength;
        this.facetMaxLength = obj.facet.maxLength;
        this.facetPattern = obj.facet.pattern;
      }
      this.definition = obj.definition;
      this.bizTerm = obj.bizTerm;
      this.remark = obj.remark;
      this.displayName = obj.displayName;
      if (!!obj.valueConstraint) {
        this.defaultValue = obj.valueConstraint.defaultValue;
        this.fixedValue = obj.valueConstraint.fixedValue;
      }
      this.example = obj.example;
      this.deprecated = obj.deprecated;
      if (obj.primitiveRestriction.agencyIdListManifestId) {
        this.agencyIdListManifestId = obj.primitiveRestriction.agencyIdListManifestId;
        this.valueDomainType = 'Agency';
      } else if (obj.primitiveRestriction.codeListManifestId) {
        this.codeListManifestId = obj.primitiveRestriction.codeListManifestId;
        this.valueDomainType = 'Code';
      } else {
        this.xbtManifestId = obj.primitiveRestriction.xbtManifestId;
        this.valueDomainType = 'Primitive';
      }
    }
  }

  get hashCode(): number {
    return hashCode4Array(
      this.bbieScId, this.guid, this.definition, this.cardinalityMin, this.cardinalityMax,
      this.facetMinLength, this.facetMaxLength, this.facetPattern,
      this.bizTerm, this.remark,
      ((!!this.displayName && this.displayName !== this._node.name) ? this.displayName : undefined),
      this.example, this.deprecated, this.defaultValue, this.fixedValue,
      this.xbtManifestId, this.codeListManifestId, this.agencyIdListManifestId
    );
  }

  get json(): any {
    return {
      bbieScId: this.bbieScId,
      guid: this.guid,
      definition: this.definition,
      cardinalityMin: this.cardinalityMin,
      cardinalityMax: this.cardinalityMax,
      facetMinLength: this.facetMinLength,
      facetMaxLength: this.facetMaxLength,
      facetPattern: this.facetPattern,
      bizTerm: this.bizTerm,
      remark: this.remark,
      displayName: this.displayName,
      example: this.example,
      deprecated: this.deprecated,
      defaultValue: this.defaultValue,
      fixedValue: this.fixedValue,
      xbtManifestId: this.xbtManifestId,
      codeListManifestId: this.codeListManifestId,
      agencyIdListManifestId: this.agencyIdListManifestId,
      used: this.used,
      basedDtScManifestId: this.basedDtScManifestId,
      path: this.path,
      hashPath: this.hashPath,
      bbieHashPath: this.bbieHashPath
    };
  }
}

export abstract class BieEditNodeDetail {
  $hashCode: number;
  isLoaded: boolean;

  get isChanged() {
    return this.$hashCode !== this.hashCode;
  }

  get isValid() {
    return false;
  }

  reset() {
    this.$hashCode = this.hashCode;
  }

  abstract get hashCode(): number;
}

export class BieEditAbieNodeDetail extends BieEditNodeDetail {
  private _node: BieFlatNode;

  acc: AccSummary;
  abie: AbieDetail;
  asccp: AsccpSummary;
  asbiep: AsbiepDetail;

  base?: BieEditAbieNodeDetail;

  constructor(node: BieFlatNode) {
    super();
    this._node = node;
    this.abie = new AbieDetail(node as AbieFlatNode);
    this.asbiep = new AsbiepDetail(node as AbieFlatNode);
    this.reset();
  }

  get hashCode(): number {
    return this.asbiep.hashCode + this.abie.hashCode;
  }

  get isValid() {
    return true;
  }

  reset() {
    super.reset();
    this._node.fireChangeEvent('reset', this);
  }

}

export class BieEditAsbiepNodeDetail extends BieEditNodeDetail {
  private _node: BieFlatNode;

  acc: AccSummary;
  abie: AbieDetail;
  ascc: AsccSummary;
  asbie: AsbieDetail;
  asccp: AsccpSummary;
  asbiep: AsbiepDetail;

  base?: BieEditAsbiepNodeDetail;

  constructor(node: BieFlatNode) {
    super();
    this._node = node;
    this.abie = new AbieDetail(node as AsbiepFlatNode);
    this.asbie = new AsbieDetail(node as AsbiepFlatNode);
    this.asbiep = new AsbiepDetail(node as AsbiepFlatNode);
    this.asbie.seqKey = 0;
    this.asbie.deprecated = node.deprecated;
    this.reset();
  }

  get hashCode(): number {
    return this.asbie.hashCode + this.asbiep.hashCode + this.abie.hashCode;
  }

  get isValid() {
    return true;
  }

  reset() {
    super.reset();
    this._node.fireChangeEvent('reset', this);
  }
}

export class BieEditBbiepNodeDetail extends BieEditNodeDetail {
  private _node: BieFlatNode;

  bcc: BccSummary;
  bccp: BccpSummary;
  bbie: BbieDetail;
  bbiep: BbiepDetail;
  bdt: DtDetails;

  base?: BieEditBbiepNodeDetail;

  constructor(node: BieFlatNode) {
    super();
    this._node = node;
    this.bbie = new BbieDetail(node as BbiepFlatNode);
    this.bbiep = new BbiepDetail(node as BbiepFlatNode);
    this.bdt = new DtDetails();
    this.bdt.dtManifestId = (node as BbiepFlatNode).bdtNode.manifestId;

    this.bbie.seqKey = 0;
    this.bbie.deprecated = node.deprecated;
    this.reset();
  }

  get hashCode(): number {
    return this.bbie.hashCode + this.bbiep.hashCode;
  }

  get isValid() {
    if (!(this.bbie.xbtManifestId || this.bbie.codeListManifestId || this.bbie.agencyIdListManifestId)) {
      return false;
    }
    return true;
  }

  reset() {
    super.reset();
    this._node.fireChangeEvent('reset', this);
  }
}

export class BieEditBbieScNodeDetail extends BieEditNodeDetail {
  private _node: BieFlatNode;

  bbieSc: BbieScDetail;
  bdtSc: DtScSummary;
  bdt: DtDetails;

  base?: BieEditBbieScNodeDetail;

  constructor(node: BieFlatNode) {
    super();
    this._node = node;
    this.bbieSc = new BbieScDetail(node as BbieScFlatNode);
    this.bdt = new DtDetails();
    this.bdt.dtManifestId = (node as BbieScFlatNode).bdtNode.manifestId;
    this.bbieSc.deprecated = node.deprecated;
    this.reset();
  }

  get hashCode(): number {
    return this.bbieSc.hashCode;
  }

  get isValid() {
    if (!(this.bbieSc.xbtManifestId || this.bbieSc.codeListManifestId || this.bbieSc.agencyIdListManifestId)) {
      return false;
    }
    return true;
  }

  reset() {
    super.reset();
    this._node.fireChangeEvent('reset', this);
  }
}

export class Association {

  intermediateAccNodes: CcGraphNode[] = [];
  fromAccNode: CcGraphNode;
  assocNode: CcGraphNode;

}

export class BieFlatNodeDatabase<T extends BieFlatNode> {

  private _ccGraph: CcGraph;
  private _topLevelAsbiepId: number;
  private _abieNode: BieEditAbieNode;
  private _validState: string[];

  private _usedAsbieMap = {};
  private _usedBbieMap = {};
  private _usedBbieScMap = {};

  private _baseUsedAsbieMap = {};
  private _baseUsedBbieMap = {};
  private _baseUsedBbieScMap = {};

  private _usedBieList: UsedBie[] = [];
  private _baseUsedBieList: UsedBie[] = [];
  private _refBieList: RefBie[] = [];
  // Issue #1638: instance-level sibling sort weights, keyed "<viewParentAcc>:ASCC|BCC:<child>".
  // Shared CC-level order with the model browser; empty by default => children() is a stable no-op.
  private _viewOrderMap: Map<string, number> = new Map<string, number>();

  dataSource: BieFlatNodeDataSource<T>;

  readonly hideUnusedFilter = new BieHideUnusedFilter();
  /** What the tree may hide ("Hide unused"); the data source and the nodes ask it for the rows they list. */
  readonly filters = new TreeFilterSet<BieFlatNode>({
    childrenOf: node => this.filterableChildren(node as T),
    identityOf: node => this.unwrapNode(node),
    exempt: node => !!this.dataSource?.searcher?.isSearchResult(node as T)
  });

  constructor(ccGraph: CcGraph, abieNode: BieEditAbieNode, topLevelAsbiepId: number,
              usedBieList: UsedBie[], refBieList: RefBie[], viewOrderMap?: Map<string, number>) {
    this.filters.add(this.hideUnusedFilter);
    this._ccGraph = ccGraph;
    this._abieNode = abieNode;
    this._topLevelAsbiepId = topLevelAsbiepId;
    this._validState = ['Published', 'Production'];

    this.setUsedBieList(usedBieList);
    this._refBieList = refBieList;
    if (viewOrderMap) {
      this._viewOrderMap = viewOrderMap;
    }
  }

  setViewOrderMap(viewOrderMap: Map<string, number>) {
    this._viewOrderMap = viewOrderMap || new Map<string, number>();
  }

  /**
   * Replace the stored weights for ONE view parent (Issue #1638): drop that parent's existing keys,
   * then set the given entries. Used by the lazy per-parent fetch as each ABIE node is expanded;
   * clearing first means a reset (a removed row) correctly drops back to the seq_key order.
   */
  setViewOrderForParent(viewParentAccManifestId: number, entries: BieViewOrderEntry[]) {
    const prefix = viewParentAccManifestId + ':';
    for (const key of Array.from(this._viewOrderMap.keys())) {
      if (key.startsWith(prefix)) {
        this._viewOrderMap.delete(key);
      }
    }
    (entries || []).forEach(e => {
      if (e.asccManifestId !== undefined && e.asccManifestId !== null) {
        this._viewOrderMap.set(asccViewOrderKey(e.fromAccManifestId, e.asccManifestId), e.weight);
      } else if (e.bccManifestId !== undefined && e.bccManifestId !== null) {
        this._viewOrderMap.set(bccViewOrderKey(e.fromAccManifestId, e.bccManifestId), e.weight);
      }
    });
  }

  /** The current weight of a flattened sibling under the given view parent, or undefined if none. */
  getViewOrderWeight(viewParentAccManifestId: number, node: T): number | undefined {
    const key = this.viewOrderKey(viewParentAccManifestId, node);
    return (key !== undefined) ? this._viewOrderMap.get(key) : undefined;
  }

  /** The view-parent ACC manifest id of an expanded node (the key the children's weights are stored under). */
  viewParentAccManifestId(node: T): number | undefined {
    const self = node.self as AbieFlatNode;
    return (self && self.accNode) ? self.accNode.manifestId : undefined;
  }

  setUsedBieList(usedBieList: UsedBie[]) {
    this._usedBieList = usedBieList || [];
    this._usedAsbieMap = this._usedBieList.filter(e => e.type === 'ASBIE').reduce((r, a) => {
      r[a.manifestId] = [...r[a.manifestId] || [], a];
      return r;
    }, {});
    this._usedBbieMap = this._usedBieList.filter(e => e.type === 'BBIE').reduce((r, a) => {
      r[a.manifestId] = [...r[a.manifestId] || [], a];
      return r;
    }, {});
    this._usedBbieScMap = this._usedBieList.filter(e => e.type === 'BBIE_SC').reduce((r, a) => {
      r[a.manifestId] = [...r[a.manifestId] || [], a];
      return r;
    }, {});
  }

  appendUsedBieList(usedBieList: UsedBie[]) {
    this.setUsedBieList(this._usedBieList.concat(usedBieList || []));
  }

  setRefBieList(refBieList: RefBie[]) {
    this._refBieList = refBieList || [];
  }

  appendRefBieList(refBieList: RefBie[]) {
    this.setRefBieList(this._refBieList.concat(refBieList || []));
  }

  setBaseUsedBieList(baseUsedBieList: UsedBie[]) {
    const usedBieList = baseUsedBieList || [];
    this._baseUsedBieList = usedBieList;
    this._baseUsedAsbieMap = usedBieList.filter(e => e.type === 'ASBIE').reduce((r, a) => {
      r[a.manifestId] = [...r[a.manifestId] || [], a];
      return r;
    }, {});
    this._baseUsedBbieMap = usedBieList.filter(e => e.type === 'BBIE').reduce((r, a) => {
      r[a.manifestId] = [...r[a.manifestId] || [], a];
      return r;
    }, {});
    this._baseUsedBbieScMap = usedBieList.filter(e => e.type === 'BBIE_SC').reduce((r, a) => {
      r[a.manifestId] = [...r[a.manifestId] || [], a];
      return r;
    }, {});
  }

  appendBaseUsedBieList(baseUsedBieList: UsedBie[]) {
    this.setBaseUsedBieList(this._baseUsedBieList.concat(baseUsedBieList || []));
  }

  children(node: T): T[] {
    if (!node) {
      return [];
    }
    if (node.getChildren().length === 0) {
      this.loadChildren(node);
    }

    // Flatten groups first (no sorting), then apply the view order ONCE at this expanded node using
    // ITS acc as the view parent — so the order matches the model browser and the weights stored
    // under the displayed parent, regardless of intervening group nesting (#1638).
    const { attributes, nodes } = this.flatten(node);
    const viewParentAccManifestId = this.viewParentAccManifestId(node);
    return this.sortByViewOrder(viewParentAccManifestId, attributes)
      .concat(this.sortByViewOrder(viewParentAccManifestId, nodes));
  }

  /**
   * Whether the node shows only some of its CC children (and so does everything below it), which makes its component's
   * children list unusable as the general one. The uplift target tree does this below a node that reuses a BIE.
   */
  protected hasFilteredChildren(node: T): boolean {
    return false;
  }

  /**
   * The tree as a `SearchDag` (see `ModelBrowserNodeDatabase.searchGraph`): one record per CC component with its
   * children in the order the tree shows them, so that a search runs on the components instead of on the nodes they
   * unfold into.
   *
   * What a BIE adds to the CC structure is data of single places: whether it is used or inherited, a display name
   * (which a search matches too) and the reuse of another BIE. Those places, and the places above them, get a record of their own (a "clone" showing the
   * same component); everything below stays shared. The places are found by walking the nodes that carry BIE data
   * (used, inherited or reusing), which are few. The result is built anew for every search, as that data can change
   * at any time.
   *
   * While a filter is on (see `filters`) the tree is only what the filters let stay, so every place of it is a clone
   * with just those children: the DAG is then the tree the user sees, which is small. The search does not tell the tree
   * what to show; the tree answers for the filters it has.
   *
   * Undefined when the tree cannot be described this way, in which case it has to be searched by walking it.
   */
  searchGraph(root: T, marks?: BieServerMarks, ccMarks?: CcServerMarks): {
    dag: SearchDag, recordOf: (node: T) => number, flagsOf: (node: T) => Record<string, AttrValue>
  } | undefined {
    const filtered = this.filters.active;
    // A search result stays visible in the tree whatever the filters say, but the graph is what the search is made
    // from, so the filters alone decide here.
    const shownChildren = (node: T): T[] => this.children(node).filter(child => this.filters.passes(child));
    const builder = new SearchDagBuilder();
    const clones = new WeakMap<object, number>();
    const representatives: T[] = [];
    const represented = new Set<string>();
    let cloneCount = 0;

    const keyOf = (node: T): string => {
      const key = this.searchKey(node);
      if (key === undefined) {
        throw new Error('A node of an unknown type cannot be searched through its graph.');
      }
      return key;
    };

    const plain = (node: T): number => {
      const key = keyOf(node);
      const raw = this.unwrapNode(node);
      const { index } = builder.record(key, [raw.name], this.identityKey(node),
        { ...bieSearchAttributes(raw, raw.name), used: false, inherited: false, reused: false, ...ccFlags(raw) });
      // A node that shows only some of its children says nothing about what its component's children are. A cycle has
      // none loaded, but its component's children can be read from it all the same (see `childrenOfPlace`).
      if (!represented.has(key) && !this.hasFilteredChildren(node)) {
        represented.add(key);
        representatives.push(node);
      }
      return index;
    };

    // the places the backend found text in (or that have unsaved text), and the places above them, have to be found by
    // walking from the root
    const marked = this.markedPlaces(root, marks, shownChildren);
    // A place whose BIE row says a value domain, a fixed value or a default value has the one the row says, whatever its
    // core component starts with; what the row says nothing about is that of the core component.
    const ccFlags = (raw: T): Record<string, AttrValue> =>
      ccMarks?.flagsOf(biePlace(raw), attributesOfRow(marked.flags.get(raw))) ?? {};
    const hasBieFlags = (raw: T): boolean => !!(raw.bieNillable || (raw.deprecated && !raw.ccDeprecated));
    const carriesBieData = (node: T): boolean => {
      const raw = this.unwrapNode(node);
      return filtered || !!(raw.used || raw.inherited || raw.reused) || hasBieFlags(raw) || marked.places.has(raw);
    };

    const isSpecial = (node: T): boolean => {
      const raw = this.unwrapNode(node);
      return filtered || carriesBieData(node) || (!!raw.displayName && raw.displayName !== raw.name) || this.hasFilteredChildren(node);
    };

    // What is below an unused node is unused, whatever its own row says: a node is used when it is and everything above it
    // is. What the BIE stores decides when it stores something (loading a used node below an unused one makes the tree
    // check the unused one, which must not change what a search finds); a node it stores nothing about says what it is now.
    const place = (node: T, parentUsed = true): { record: number, clone: boolean } => {
      const raw0 = this.unwrapNode(node);
      const usedHere = parentUsed && (this.storedUsed(raw0) ?? !!raw0.used);
      const placed = shownChildren(node)
        .map(child => carriesBieData(child) ? place(child, usedHere) : { record: plain(child), clone: false });
      if (!isSpecial(node) && !placed.some(child => child.clone)) {
        return { record: plain(node), clone: false };
      }
      const raw = this.unwrapNode(node);
      const names = [raw.name, raw.displayName].filter((name, i, all) => !!name && all.indexOf(name) === i);
      const { index } = builder.record('@' + (cloneCount++), names, this.identityKey(node), {
        ...bieSearchAttributes(raw, raw.displayName || raw.name),
        used: usedHere, inherited: !!raw.inherited, reused: !!raw.reused,
        ...ccFlags(raw),
        ...marked.flags.get(raw)
      });
      builder.setChildren(index, placed.map(child => child.record));
      clones.set(raw, index);
      return { record: index, clone: true };
    };

    try {
      place(root);
      for (let i = 0; i < representatives.length; i++) {
        const node = representatives[i];
        builder.setChildren(builder.indexOf(keyOf(node)), this.childrenOfPlace(node).map(child => plain(child)));
      }
    } catch (e) {
      return undefined;
    }

    return {
      dag: builder.build(),
      flagsOf: node => ({ ...ccFlags(this.unwrapNode(node)), ...marked.flags.get(this.unwrapNode(node)) }),
      recordOf: node => {
        const clone = clones.get(this.unwrapNode(node));
        if (clone !== undefined) {
          return clone;
        }
        const key = this.searchKey(node);
        return key === undefined ? -1 : (builder.indexOf(key) ?? -1);
      }
    };
  }

  private searchKey(node: T): string | undefined {
    const identity = this.identityKey(node);
    return identity === undefined ? undefined : identity + cardinalityKey(bieCardinality(this.unwrapNode(node))) + associationIdKey(bieAssociation(this.unwrapNode(node)));
  }

  /** The component a node shows, which is what the rule "a component is not expanded below itself" goes by. */
  private identityKey(node: T): string | undefined {
    const raw = this.unwrapNode(node) as BieFlatNode;
    if (raw instanceof AbieFlatNode) {
      return 'ASCCP-' + raw.asccpNode.manifestId;
    }
    if (raw instanceof BbiepFlatNode) {
      return 'BCCP-' + raw.bccpNode.manifestId + (raw.bccNode?.entityType === 'Attribute' ? '#attribute' : '');
    }
    if (raw instanceof BbieScFlatNode) {
      return 'SC-' + raw.bdtScNode.manifestId;
    }
    return undefined;
  }

  private unwrapNode<N extends BieFlatNode>(node: N): N {
    let raw = node;
    let next = raw?.self as N;
    while (next && next !== raw) {
      raw = next;
      next = raw.self as N;
    }
    return raw;
  }

  /**
   * The places that a server predicate holds for, and the places above them (which a search graph needs a record of
   * their own for). A place is one the backend found (its rows are looked up by hash path, and only the branches that
   * lead to a matched path are followed, so nothing unrelated is unfolded), or one with unsaved text, which is judged
   * here with the text being edited instead of what the backend has saved.
   */
  private markedPlaces(root: T, marks: BieServerMarks | undefined, shownChildren: (node: T) => T[]):
    { places: Set<unknown>, flags: Map<unknown, Record<string, AttrValue>> } {
    const places = new Set<unknown>();
    const flags = new Map<unknown, Record<string, AttrValue>>();
    if (!marks) {
      return { places, flags };
    }

    const rootOwnerId = this.unwrapNode(root).topLevelAsbiepId;
    const hasReusedMatches = marks.hasReusedMatches(rootOwnerId);
    const followed = new Set<unknown>();
    const follow = (node: T): boolean => {
      const raw = this.unwrapNode(node);
      if (!raw || followed.has(raw)) {
        return places.has(raw);
      }
      followed.add(raw);
      let found = false;
      const shouldDescend = raw.isGroup
        || marks.leadsToMatch(bieEntryPath(raw), raw.topLevelAsbiepId)
        || (raw.reused && marks.leadsToMatch((raw as unknown as AsbiepFlatNode).asbiepPath, raw.topLevelAsbiepId))
        || (hasReusedMatches && !!(raw.used || raw.inherited || raw.reused));
      if (shouldDescend) {
        for (const child of shownChildren(node)) {
          found = follow(child) || found;
        }
      }
      const own = marks.flagsOf(bieRows(raw));
      if (own.length > 0) {
        flags.set(raw, Object.fromEntries(own.map(flag => [flag, true])));
      }
      if (found || own.length > 0) {
        places.add(raw);
      }
      return places.has(raw);
    };
    follow(root);

    // what is being edited is only known to the nodes that are loaded, so those are the ones to look at
    const visited = new Set<unknown>();
    const overlay = (node: T): boolean => {
      const raw = this.unwrapNode(node);
      if (!raw || visited.has(raw)) {
        return places.has(raw);
      }
      visited.add(raw);
      const children = raw.getChildren ? raw.getChildren() : raw.children;
      let found = false;
      for (const child of children) {
        found = overlay(child as T) || found;
      }
      const unsaved = unsavedFlags(raw, marks);
      if (unsaved) {
        flags.set(raw, { ...flags.get(raw), ...unsaved });
        found = true;
      }
      if (found) {
        places.add(raw);
      }
      return places.has(raw);
    };
    overlay(root);
    return { places, flags };
  }

  /** Whether the node is used or inherited, or has such a node below it, whether "Hide unused" is on or not. */
  hasUsedOrInheritedDescendant(node: T): boolean {
    return this.filters.satisfies(this.hideUnusedFilter, node);
  }

  /**
   * The children the filters look at below a node to keep the way to what they accept.
   *
   * Filtering must not materialize unused CC branches. Persisted usage is resolved when a node is loaded;
   * presentation groups are loaded with their parent. So only the existing descendants are inspected. The flags
   * are read live, so edits cannot leave cached visibility behind.
   */
  protected filterableChildren(node: T): BieFlatNode[] {
    const rawNode = this.unwrapNode(node);
    return (rawNode.getChildren ? rawNode.getChildren() : rawNode.children) as BieFlatNode[];
  }

  /** Whether the children of a cycle are being read (the tree itself never loads them). */
  private loadingCycle = false;

  /**
   * The children of a place for the search graph. A cycle shows none, but its component has the same children at any
   * other place, and the search stops at a component that is on its own path by itself; so they are read from a copy
   * of the node (the tree keeps showing the cycle as it is), and no component is left without children for lack of
   * a place that is not a cycle among the places the graph visits.
   */
  private childrenOfPlace(node: T): T[] {
    if (!this.isCycleNode(node)) {
      return this.children(node);
    }
    const copy = Object.create(this.unwrapNode(node)) as T;
    (copy as any)._children = [];
    this.loadingCycle = true;
    try {
      return this.children(copy);
    } finally {
      this.loadingCycle = false;
    }
  }

  private isCycleNode(node: BieFlatNode): boolean {
    if (!node || node.isCycle) {
      return !!node?.isCycle;
    }

    const self = ((node as any).self || node) as AsbiepFlatNode;
    const asccpManifestId = self?.asccpNode?.manifestId;
    if (asccpManifestId === undefined || asccpManifestId === null) {
      return false;
    }

    let parent = node.parent as BieFlatNode;
    let nodeStillInGroups = true;
    const visitedParents = new Set<BieFlatNode>();
    while (parent) {
      if (visitedParents.has(parent)) {
        break;
      }
      visitedParents.add(parent);
      const parentSelf = ((parent as any).self || parent) as AsbiepFlatNode;
      if (!isAboveInternally(self, parentSelf, nodeStillInGroups) && parentSelf?.bieType === 'ASBIEP' && parentSelf.asccpNode?.manifestId === asccpManifestId) {
        return true;
      }
      nodeStillInGroups = nodeStillInGroups && parentSelf?.isGroup;
      parent = parent.parent as BieFlatNode;
    }
    return false;
  }

  /**
   * Recursively flatten a node's children into the attributes-first partition WITHOUT sorting.
   * Preserves the exact pre-#1638 partitioning (attribute groups + attribute BBIEs => attributes).
   */
  private flatten(node: T, active: Set<BieFlatNode> = new Set()): { attributes: T[], nodes: T[] } {
    const nodes: T[] = [];
    const attributes: T[] = [];
    const identity = node?.self || node;
    if (!identity || active.has(identity)) {
      return { attributes, nodes };
    }
    active.add(identity);
    const children = node.getChildren ? node.getChildren() : node.children;
    children.map(e => e as T).forEach(e => {
      const _node = e.self; // in case of it is WrappedBieFlatNode
      if (_node.isGroup) {
        const sub = this.flatten(e, active);
        const combined = sub.attributes.concat(sub.nodes);
        if ((_node as AsbiepFlatNode).accNode.componentType === 'AttributeGroup') {
          attributes.push(...combined);
        } else {
          nodes.push(...combined);
        }
      } else {
        if (_node instanceof BbiepFlatNode && (_node as BbiepFlatNode).bccNode.entityType === 'Attribute') {
          attributes.push(e);
        } else {
          nodes.push(e);
        }
      }
    });
    active.delete(identity);
    return { attributes, nodes };
  }

  /** The weight-map key for a flattened sibling under the given view parent, or undefined if not keyable. */
  private viewOrderKey(viewParentAccManifestId: number | undefined, node: T): string | undefined {
    if (viewParentAccManifestId === undefined || viewParentAccManifestId === null) {
      return undefined;
    }
    const self = node.self;
    if (self instanceof AsbiepFlatNode && (self as AsbiepFlatNode).asccNode) {
      return asccViewOrderKey(viewParentAccManifestId, (self as AsbiepFlatNode).asccNode.manifestId);
    }
    if (self instanceof BbiepFlatNode && (self as BbiepFlatNode).bccNode) {
      return bccViewOrderKey(viewParentAccManifestId, (self as BbiepFlatNode).bccNode.manifestId);
    }
    return undefined;
  }

  /**
   * Sort within a partition by weight DESC, then (among weighted ties) property term ASC; unweighted
   * siblings keep their current (seq_key) order after all weighted ones. Stable => empty map is a no-op.
   */
  private sortByViewOrder(viewParentAccManifestId: number | undefined, list: T[]): T[] {
    if (!this._viewOrderMap || this._viewOrderMap.size === 0 || viewParentAccManifestId === undefined) {
      return list;
    }
    return applyViewOrder(
      list,
      (n: T) => {
        const key = this.viewOrderKey(viewParentAccManifestId, n);
        return (key !== undefined) ? this._viewOrderMap.get(key) : undefined;
      },
      (n: T) => n.name
    );
  }

  /** What the BIE stores about the node being used: undefined when it stores nothing (the root is always used). */
  storedUsed(node: BieFlatNode): boolean | undefined {
    const raw = this.unwrapNode(node as T) as BieFlatNode;
    if (raw.isGroup) {
      return raw.parent ? this.storedUsed(raw.parent as BieFlatNode) : undefined;
    }
    let rows: UsedBie[];
    if (raw instanceof AsbiepFlatNode) {
      rows = (this._usedAsbieMap[raw.asccNode.manifestId] || []).filter((u: UsedBie) => u.hashPath === raw.asbieHashPath
        && u.ownerTopLevelAsbiepId === (raw.reused ? (raw.parent as AbieFlatNode).topLevelAsbiepId : raw.topLevelAsbiepId));
    } else if (raw instanceof BbiepFlatNode) {
      rows = (this._usedBbieMap[raw.bccNode.manifestId] || []).filter((u: UsedBie) => u.hashPath === raw.bbieHashPath && u.ownerTopLevelAsbiepId === raw.topLevelAsbiepId);
    } else if (raw instanceof BbieScFlatNode) {
      rows = (this._usedBbieScMap[raw.bdtScNode.manifestId] || []).filter((u: UsedBie) => u.hashPath === raw.hashPath && u.ownerTopLevelAsbiepId === raw.topLevelAsbiepId);
    } else {
      return raw.bieType === 'ABIE' ? true : undefined;
    }
    return rows.length > 0 ? rows[0].used : undefined;
  }

  loadChildren(node: T) {
    // `children` is hide-unused aware and can therefore be empty even after
    // the raw child list has been materialized. Use the unfiltered list to
    // make loading idempotent when the data source hides unused nodes.
    if (node.getChildren().length > 0 || (this.isCycleNode(node) && !this.loadingCycle)) {
      return;
    }

    let children = [];
    const nodeBieType = node.bieType;
    const _node = this.unwrapNode(node).self; // in case of it is WrappedBieFlatNode
    if (nodeBieType === 'ABIE' || nodeBieType === 'ASBIEP') {
      children = this.getAssociations((_node as AsbiepFlatNode).accNode);
      node.children = children.map((e: Association) => {
        if (e.assocNode.type === 'ASCC') {
          const asbiepNode: AsbiepFlatNode = this.toAsbiepNode(e, _node as AsbiepFlatNode);
          if (!asbiepNode) {
            return undefined;
          }
          this.afterAsbiepFlatNode(asbiepNode);
          asbiepNode.reset();
          return asbiepNode;
        } else {
          const bbiepNode: BbiepFlatNode = this.toBbiepNode(e, _node as AsbiepFlatNode);
          if (!bbiepNode) {
            return undefined;
          }
          this.afterBbiepFlatNode(bbiepNode);
          bbiepNode.reset();
          return bbiepNode;
        }
      }).filter(e => !!e);

      node.children.map(e => e as T).forEach(e => {
        if (e.isGroup) {
          this.loadChildren(e);
        }
      });
    } else if (nodeBieType === 'BBIEP') {
      children = this.getChildren((_node as BbiepFlatNode).bdtNode);
      node.children = children.map(e => {
        const bbieScNode = this.toBbieScNode((_node as BbiepFlatNode).bccNode, e, node);
        if (!bbieScNode) {
          return undefined;
        }
        this.afterBbieScFlatNode(bbieScNode);
        bbieScNode.reset();
        return bbieScNode;
      }).filter(e => !!e).sort((a, b) => a.name.localeCompare(b.name));
    }
    // Cache only structural leaves, never children hidden by view filters.
    if (node.getChildren().length === 0) {
      node.expandable = false;
    }
  }

  afterAsbiepFlatNode(node: AsbiepFlatNode) {
    let reused = this._refBieList.filter(u => u.basedAsccManifestId === node.asccNode.manifestId);
    if (!!reused && reused.length > 0) {
      reused = reused.filter(u => {
        const reusingTopLevelAsbiepId = u.topLevelAsbiepId;
        return reusingTopLevelAsbiepId === node.topLevelAsbiepId &&
          u.hashPath === node.asbieHashPath;
      });
    }
    node.reused = !!reused && reused.length > 0;
    if (node.reused) {
      node.topLevelAsbiepId = reused[0].refTopLevelAsbiepId;
      /*
       * If the Reuse BIE has a Base BIE, it retrieves the Base of the Reuse BIE;
       * otherwise, it retrieves the Base of the current BIE.
       */
      // A reference may point to a normal BIE even when the owner BIE is
      // inherited. In that case the referenced subtree still belongs to the
      // owner's inheritance family and must use the owner's base identity.
      node.basedTopLevelAsbiepId = isValidBasedTopLevelAsbiepId(reused[0].refBasedTopLevelAsbiepId)
        ? reused[0].refBasedTopLevelAsbiepId
        : reused[0].basedTopLevelAsbiepId;
      node.inherited = isValidBasedTopLevelAsbiepId(node.basedTopLevelAsbiepId);
      node.rootNode = new BieEditAbieNode();
      node.rootNode.topLevelAsbiepId = reused[0].refTopLevelAsbiepId;
      node.rootNode.basedTopLevelAsbiepId = node.basedTopLevelAsbiepId;
      node.rootNode.inverseMode = reused[0].refInverseMode;
    }

    // Check if it's reused.
    let used = this._usedAsbieMap[node.asccNode.manifestId];
    if (!!used && used.length > 0) {
      used = used.filter(u => {
        if (node.reused) {
          return u.ownerTopLevelAsbiepId === (node.parent as AbieFlatNode).topLevelAsbiepId &&
            u.hashPath === node.asbieHashPath;
        } else {
          return u.ownerTopLevelAsbiepId === node.topLevelAsbiepId &&
            u.hashPath === node.asbieHashPath;
        }
      });
      if (!!used && used.length > 0) {
        node.bieId = used[0].bieId;
        node.used = used[0].used;
        node.displayName = used[0].displayName;
        node.cardinalityMin = used[0].cardinalityMin;
        node.cardinalityMax = used[0].cardinalityMax;
        node.deprecated = node.ccDeprecated || used[0].deprecated;
        node.bieNillable = used[0].nillable;
      }
    }

    // Check if it's inherited
    let baseUsed = this._baseUsedAsbieMap[node.asccNode.manifestId];
    if (!!baseUsed && baseUsed.length > 0) {
      baseUsed = baseUsed.filter(u => {
        if (node.reused) {
          return u.ownerTopLevelAsbiepId === (node.parent as AbieFlatNode).basedTopLevelAsbiepId &&
            u.hashPath === node.asbieHashPath;
        } else {
          return u.ownerTopLevelAsbiepId === (node.basedTopLevelAsbiepId ? node.basedTopLevelAsbiepId : node.topLevelAsbiepId) &&
            u.hashPath === node.asbieHashPath;
        }
      });
      if (!!baseUsed && baseUsed.length > 0 && baseUsed[0].used &&
          isValidBasedTopLevelAsbiepId(node.basedTopLevelAsbiepId)) {
        node.inherited = true;
      }
    }

    if (!node.rootNode) {
      node.rootNode = node.parent.rootNode;
    }
  }

  afterBbiepFlatNode(node: BbiepFlatNode) {
    let used = this._usedBbieMap[node.bccNode.manifestId];
    if (!!used && used.length > 0) {
      used = used.filter(u => u.ownerTopLevelAsbiepId === node.topLevelAsbiepId && u.hashPath === node.bbieHashPath);

      if (!!used && used.length > 0) {
        node.bieId = used[0].bieId;
        node.used = used[0].used;
        node.displayName = used[0].displayName;
        node.cardinalityMin = used[0].cardinalityMin;
        node.cardinalityMax = used[0].cardinalityMax;
        node.deprecated = node.ccDeprecated || used[0].deprecated;
        node.bieNillable = used[0].nillable;
      }
    }

    // Check if it's inherited
    let baseUsed = this._baseUsedBbieMap[node.bccNode.manifestId];
    if (!!baseUsed && baseUsed.length > 0) {
      baseUsed = baseUsed.filter(u => u.ownerTopLevelAsbiepId === node.basedTopLevelAsbiepId && u.hashPath === node.bbieHashPath);
      if (!!baseUsed && baseUsed.length > 0 && baseUsed[0].used &&
          isValidBasedTopLevelAsbiepId(node.basedTopLevelAsbiepId)) {
        node.inherited = true;
      }
    }

    if (!node.rootNode) {
      node.rootNode = node.parent.rootNode;
    }
  }

  afterBbieScFlatNode(node: BbieScFlatNode) {
    let used = this._usedBbieScMap[node.bdtScNode.manifestId];
    if (!!used && used.length > 0) {
      used = used.filter(u => u.ownerTopLevelAsbiepId === node.topLevelAsbiepId && u.hashPath === node.hashPath);

      if (!!used && used.length > 0) {
        node.bieId = used[0].bieId;
        node.used = used[0].used;
        node.displayName = used[0].displayName;
        node.cardinalityMin = used[0].cardinalityMin;
        node.cardinalityMax = used[0].cardinalityMax;
        node.deprecated = node.ccDeprecated || used[0].deprecated;
      }
    }

    // Check if it's inherited
    let baseUsed = this._baseUsedBbieScMap[node.bdtScNode.manifestId];
    if (!!baseUsed && baseUsed.length > 0) {
      baseUsed = baseUsed.filter(u => u.ownerTopLevelAsbiepId === node.basedTopLevelAsbiepId && u.hashPath === node.hashPath);
      if (!!baseUsed && baseUsed.length > 0 && baseUsed[0].used &&
          isValidBasedTopLevelAsbiepId(node.basedTopLevelAsbiepId)) {
        node.inherited = true;
      }
    }

    if (!node.rootNode) {
      node.rootNode = (node.parent as BieFlatNodeImpl).rootNode;
    }
  }

  getChildren(node: CcGraphNode): CcGraphNode[] {
    if (!node) {
      return [];
    }
    const nodes = this._ccGraph.graph.nodes;
    const edges = this._ccGraph.graph.edges;

    const edge = edges[getKey(node)];
    const targets = (!!edge) ? edge.targets : [];
    if (!targets || targets.length === 0) {
      return [];
    }

    switch (node.type) {
      case 'ACC':
        return this.getAssociations(node).map(e => e.assocNode);

      case 'ASCC':
      case 'BCC':
      case 'ASCCP':
      case 'BCCP':
        return nodes[targets[0]] ? [nodes[targets[0]], ] : [];

      case 'DT':
        return targets.map(e => nodes[e]).filter(e => e && e.cardinalityMax > 0);

      case 'DT_SC':
        return [];
    }
  }

  getAssociations(node: CcGraphNode, intermediates?: CcGraphNode[], visited: Set<string> = new Set()): Association[] {
    if (!node || node.type !== 'ACC') {
      return [];
    }

    const nodeKey = getKey(node);
    if (visited.has(nodeKey)) {
      return [];
    }
    visited.add(nodeKey);

    const nodes = this._ccGraph.graph.nodes;
    const edges = this._ccGraph.graph.edges;

    const edge = edges[getKey(node)];
    const targets = (!!edge) ? edge.targets : [];
    if (!targets || targets.length === 0) {
      return [];
    }

    let children: Association[] = [];
    let startIdx = 0;
    if (targets[0].startsWith('ACC')) {
      const basedAcc = nodes[targets[0]];
      if (!intermediates) {
        intermediates = [node];
      }
      children = this.getAssociations(basedAcc, intermediates.concat(basedAcc), visited);
      startIdx = 1;
    }

    const attributes: Association[] = [];
    for (const target of targets.slice(startIdx)) {
      const child = new Association();
      child.intermediateAccNodes = (intermediates || []);
      child.fromAccNode = node;
      child.assocNode = nodes[target];

      if (child.assocNode.type === 'BCC' && child.assocNode.entityType === 'Attribute') {
        attributes.push(child);
        continue;
      }
      children.push(child);
    }

    let lastAttrIndex = 0;
    for (const child of children) {
      if (child.assocNode.type === 'BCC' && child.assocNode.entityType === 'Attribute') {
        lastAttrIndex += 1;
      } else {
        break;
      }
    }

    return children.slice(0, lastAttrIndex).concat(attributes).concat(
      children.slice(lastAttrIndex, children.length)
    );
  }

  get rootNode(): T {
    const node = this.toAbieNode('ASCCP-' + this._abieNode.asccpManifestId);
    node.topLevelAsbiepId = this._topLevelAsbiepId;
    node.basedTopLevelAsbiepId = this._abieNode.basedTopLevelAsbiepId;
    node.rootNode = this._abieNode;
    node.deprecated = this._abieNode.deprecated;
    node.inherited = isValidBasedTopLevelAsbiepId(node.basedTopLevelAsbiepId);
    node.displayName = this._abieNode.displayName;
    return node as unknown as T;
  }

  toAbieNode(key: string): AbieFlatNode {
    const node = new AbieFlatNode();
    node.asccpNode = this._ccGraph.graph.nodes[key];
    node.accNode = this.getChildren(node.asccpNode)[0];
    node.name = node.asccpNode.propertyTerm;
    node.level = 0;
    node.used = true;
    node.required = true;
    node.deprecated = node.asccpNode.deprecated || node.accNode.deprecated;
    node.dataSource = this.dataSource;
    return node;
  }

  toAsbiepNode(ascc: Association, parent: AsbiepFlatNode) {
    parent = this.unwrapNode(parent) as AsbiepFlatNode;
    const node = new AsbiepFlatNode();
    node.asccNode = ascc.assocNode;
    node.required = node.asccNode.cardinalityMin > 0;
    node.asccpNode = this.getChildren(node.asccNode)[0];
    if (!node.asccpNode) {
      return undefined;
    }
    node.accNode = this.getChildren(node.asccpNode)[0];
    if (!node.accNode || !parent.accNode) {
      return undefined;
    }
    node.name = node.asccpNode.propertyTerm;
    if (parent.isGroup) {
      node.level = parent.level;
      node.parent = parent;
    } else {
      node.level = parent.level + 1;
      node.parent = parent;
    }
    node.intermediateAccNodes = ascc.intermediateAccNodes;
    const usable = this._validState.indexOf(parent.accNode.state) > -1
      && this._validState.indexOf(node.asccNode.state) > -1
      && this._validState.indexOf(node.asccpNode.state) > -1
      && this._validState.indexOf(node.accNode.state) > -1;
    if (parent.reused || !usable) {
      node.locked = true;
    } else {
      node.locked = parent.locked;
    }
    node.topLevelAsbiepId = parent.topLevelAsbiepId;
    node.basedTopLevelAsbiepId = parent.basedTopLevelAsbiepId;
    node.isCycle = this.detectCycle(node);
    node.deprecated = node.ccDeprecated;
    node.dataSource = this.dataSource;
    return node;
  }

  toBbiepNode(bcc: Association, parent: AsbiepFlatNode) {
    parent = this.unwrapNode(parent) as AsbiepFlatNode;
    const node = new BbiepFlatNode();
    node.bccNode = bcc.assocNode;
    node.required = node.bccNode.cardinalityMin > 0;
    node.bccpNode = this.getChildren(node.bccNode)[0];
    if (!node.bccpNode) {
      return undefined;
    }
    node.bdtNode = this.getChildren(node.bccpNode)[0];
    if (!node.bdtNode || !parent.accNode) {
      return undefined;
    }
    node.name = node.bccpNode.propertyTerm;
    if (parent.isGroup) {
      node.level = parent.level;
      node.parent = parent;
    } else {
      node.level = parent.level + 1;
      node.parent = parent;
    }
    node.intermediateAccNodes = bcc.intermediateAccNodes;
    const usable = this._validState.indexOf(parent.accNode.state) > -1
      && this._validState.indexOf(node.bccNode.state) > -1
      && this._validState.indexOf(node.bccpNode.state) > -1
      && this._validState.indexOf(node.bdtNode.state) > -1;
    if (parent.reused || !usable) {
      node.locked = true;
    } else {
      node.locked = parent.locked;
    }
    node.topLevelAsbiepId = parent.topLevelAsbiepId;
    node.basedTopLevelAsbiepId = parent.basedTopLevelAsbiepId;
    node.deprecated = node.ccDeprecated;
    node.dataSource = this.dataSource;
    return node;
  }

  toBbieScNode(bccNode: CcGraphNode, bdtScNode: CcGraphNode, parent: T) {
    parent = this.unwrapNode(parent);
    const node = new BbieScFlatNode();
    node.bccNode = bccNode;
    node.bdtScNode = this._ccGraph.graph.nodes[getKey(bdtScNode)];
    if (!node.bccNode || !node.bdtScNode) {
      return undefined;
    }
    const bccpNode = this.getChildren(node.bccNode)[0];
    if (!bccpNode) {
      return undefined;
    }
    node.bdtNode = this.getChildren(bccpNode)[0];
    if (!node.bdtNode) {
      return undefined;
    }
    node.required = node.bdtScNode.cardinalityMin > 0;
    node.name = node.bdtScNode.propertyTerm + ' ' + node.bdtScNode.representationTerm;
    node.level = parent.level + 1;
    node.parent = parent;
    const usable = this._validState.indexOf(node.bccNode.state) > -1
      && this._validState.indexOf(node.bdtScNode.state) > -1;
    if (parent.reused || !usable) {
      node.locked = true;
    } else {
      node.locked = parent.locked;
    }
    node.topLevelAsbiepId = parent.topLevelAsbiepId;
    node.basedTopLevelAsbiepId = parent.basedTopLevelAsbiepId;
    node.deprecated = node.bdtScNode.deprecated;
    node.dataSource = this.dataSource;
    return node;
  }

  detectCycle(node: AsbiepFlatNode): boolean {
    const asccpManifestId = node?.asccpNode?.manifestId;
    if (asccpManifestId === undefined || asccpManifestId === null) {
      return false;
    }
    let cur = node.parent;
    let groupsAbove = true;
    const visitedParents = new Set<BieFlatNode>();
    while (cur) {
      if (visitedParents.has(cur)) {
        break;
      }
      visitedParents.add(cur);
      const curSelf = ((cur as any).self || cur) as AsbiepFlatNode;
      if (!isAboveInternally(node, curSelf, groupsAbove) && (cur as AbieFlatNode).asccpNode?.manifestId === asccpManifestId) {
        return true;
      }
      groupsAbove = groupsAbove && !!curSelf?.isGroup;
      cur = cur.parent as BieFlatNode;
    }
    return false;
  }
}

export class BieFlatNodeDataSource<T extends BieFlatNode> implements DataSource<T>, ChangeListener<T> {

  dataChange = new BehaviorSubject<T[]>([]);
  // Issue #1638: emits each time a node is expanded, so the editor can lazily fetch that view
  // parent's sibling order (the view parent is known only on the client — group flattening is here).
  readonly nodeExpanded$ = new Subject<T>();
  _listeners: ChangeListener<BieFlatNodeDataSource<T>>[] = [];

  searcher: BieFlatNodeDataSourceSearcher<T>;

  get data(): T[] {
    return this.dataChange.value;
  }

  set data(value: T[]) {
    value.forEach(e => e.addChangeListener(this));
    this.dataChange.next(value);
  }

  addListener(listener: ChangeListener<BieFlatNodeDataSource<T>>) {
    if (!!listener && this._listeners.indexOf(listener) === -1) {
      this._listeners.push(listener);
    }
  }

  init() {
    this.data = [this._database.rootNode as unknown as T, ];

    // pre-expanding nodes to recognize required elements.
    const visited = new Set<BieFlatNode>();
    let nodes = [this.data[0], ];
    while (nodes.length > 0) {
      const node = nodes.shift();
      if (visited.has(node)) {
        continue;
      }
      visited.add(node);
      if (node.required && node.expandable && node.children.length === 0 && !(node as any).isCycle) {
        this._database.loadChildren(node);
      }
      nodes = node.children.concat(nodes) as T[];
    }
  }

  update(updateResponse: BieDetailUpdateResponse) {
    this.data.forEach(node => {
      if (node.bieType === 'ABIE') {
        const abieNode = node as unknown as AbieFlatNode;
        const abieDetail = updateResponse.abieDetailMap[node.hashPath];
        if (abieDetail) {
          abieNode.abieId = abieDetail.abieId;
          if (abieNode.detail) {
            (abieNode.detail as BieEditAbieNodeDetail).abie.abieId = abieDetail.abieId;
          }
        }
      } else if (node.bieType === 'ASBIEP') {
        const asbiepNode = node as unknown as AsbiepFlatNode;
        const asbieDetail = updateResponse.asbieDetailMap[asbiepNode.asbieHashPath];
        if (asbieDetail) {
          asbiepNode.asbieId = asbieDetail.asbieId;
          if (asbiepNode.detail) {
            (asbiepNode.detail as BieEditAsbiepNodeDetail).asbie.asbieId = asbieDetail.asbieId;
          }
        }
        const asbiepDetail = updateResponse.asbiepDetailMap[asbiepNode.asbiepHashPath];
        if (asbiepDetail) {
          asbiepNode.asbiepId = asbieDetail.asbiepId;
          if (asbiepNode.detail) {
            (asbiepNode.detail as BieEditAsbiepNodeDetail).asbiep.asbiepId = asbieDetail.asbiepId;
          }
        }
      } else if (node.bieType === 'BBIEP') {
        const bbiepNode = node as unknown as BbiepFlatNode;
        const bbieDetail = updateResponse.bbieDetailMap[bbiepNode.bbieHashPath];
        if (bbieDetail) {
          bbiepNode.bbieId = bbieDetail.bbieId;
          if (bbiepNode.detail) {
            (bbiepNode.detail as BieEditBbiepNodeDetail).bbie.bbieId = bbieDetail.bbieId;
          }
        }
        const bbiepDetail = updateResponse.bbiepDetailMap[bbiepNode.bbiepHashPath];
        if (bbiepDetail) {
          bbiepNode.bbiepId = bbieDetail.bbiepId;
          if (bbiepNode.detail) {
            (bbiepNode.detail as BieEditBbiepNodeDetail).bbiep.bbiepId = bbieDetail.bbiepId;
          }
        }
      } else if (node.bieType === 'BBIE_SC') {
        const bbieScNode = node as unknown as BbieScFlatNode;
        const bbieScDetail = updateResponse.bbieScDetailMap[bbieScNode.bbieScHashPath];
        if (bbieScDetail) {
          bbieScNode.bbieScId = bbieScDetail.bbieScId;
          if (bbieScNode.detail) {
            (bbieScNode.detail as BieEditBbieScNodeDetail).bbieSc.bbieScId = bbieScDetail.bbieScId;
          }
        }
      }
    });
  }

  getChanged(): T[] {
    if (!this.data || this.data.length === 0) {
      return [];
    }

    let nodes = [this.data[0], ];
    const changedNodes = [];
    while (nodes.length > 0) {
      const node = nodes.shift();
      if (!node.isGroup && node.isChanged) {
        changedNodes.push(node);
      }
      const children = node.getChildren();
      if (children && children.length > 0) {
        nodes = children.concat(nodes) as T[];
      }
    }
    return changedNodes.filter(e => {
      if (!e.inverseMode && !e.bieId && !e.used) {
        return false;
      }
      return true;
    });
  }

  onChange(entity: T, propertyName: string, val: any) {
    if (!!this.delegatedListeners) {
      this.delegatedListeners.forEach(e => e.onChange(entity, propertyName, val));
    }
  }

  get filters(): TreeFilterSet<BieFlatNode> {
    return this._database.filters;
  }

  get hideUnused(): boolean {
    return this.filters.isActive(HIDE_UNUSED_FILTER);
  }

  set hideUnused(hideUnused: boolean) {
    this.filters.setActive(HIDE_UNUSED_FILTER, hideUnused);
  }

  /** Rebuilds the rows after a filter was switched on or off. */
  private onFilterChange({ filter, active }: TreeFilterChange<BieFlatNode>) {
    this.data.forEach(e => {
      e.expandable = undefined;
    });
    if (active) {
      this.data = this.data.filter(e => this.filters.passes(e));
    } else {
      const expandedData = this.data.filter(e => this.isExpanded(e));
      this.collapse(this.data[0] as T);
      this.data = [this.data[0], ];

      for (const item of expandedData) {
        this.expand(item as T);
      }
    }

    this._listeners.forEach(e => e.onChange(this, filter.id, active));
  }

  constructor(
    private _database: BieFlatNodeDatabase<T>,
    private service: BieEditService,
    private ccService: CcNodeService,
    private delegatedListeners?: ChangeListener<T>[]
  ) {
    _database.dataSource = this;
    _database.filters.changes$.subscribe(change => this.onFilterChange(change));
  }

  get database(): BieFlatNodeDatabase<T> {
    return this._database;
  }

  isExpanded(node: T): boolean {
    if (!node) {
      return false;
    }
    return node.expanded;
  }

  getLevel(node: T): number {
    return node.level;
  }

  isExpandable(node: T): boolean {
    if (!node) {
      return false;
    }
    return node.expandable;
  }

  toggle(node: T) {
    if (!node) {
      return;
    }
    if (this.isExpanded(node)) {
      this.collapse(node);
    } else {
      this.expand(node);
    }
  }

  expand(node: T) {
    if (!node) {
      return;
    }
    if (node.parent && !this.isExpanded(node.parent as T)) {
      this.expand(node.parent as T);
    }
    if (this.isExpanded(node)) {
      return;
    }
    this.toggleNode(node, true);
  }

  expandDescendants(node: T, level?: number) {
    this.expand(node);

    if (level > 0) {
      node.children.forEach(e => this.expandDescendants(e as T, level - 1));
    }
  }

  collapse(node: T) {
    if (!node) {
      return;
    }
    if (!this.isExpanded(node)) {
      return;
    }
    this.toggleNode(node, false);
    this.collapseDescendants(node);
  }

  collapseDescendants(dataNode: T) {
    if (!!dataNode.children) {
      dataNode.children.forEach(e => this.collapse(e as T));
    }
  }

  connect(collectionViewer: CollectionViewer): Observable<T[]> {
    return this.dataChange;
  }

  disconnect(collectionViewer: CollectionViewer): void {
  }

  /** Handle expand/collapse behaviors */
  handleTreeControl(change: SelectionChange<T>) {
    if (change.added) {
      change.added.forEach(node => this.toggleNode(node, true));
    }
    if (change.removed) {
      change.removed
        .slice()
        .reverse()
        .forEach(node => this.toggleNode(node, false));
    }
  }

  /**
   * Toggle the node, remove from display list
   */
  toggleNode(node: T, expand: boolean) {
    if (!this.applyToggle(node, expand)) {
      return;
    }

    // notify the change
    this.dataChange.next(this.data);
    node.expanded = expand;

    // Issue #1638: announce expansions so the editor can lazily fetch this view parent's order.
    if (expand) {
      this.nodeExpanded$.next(node);
    }
  }

  /**
   * Expands the node and every collapsed ancestor, announcing the change once. Expanding them one by one announces
   * each, and every announcement re-renders the rows on screen, which in a deep tree is what takes the time.
   */
  expandTo(node: T) {
    const chain: T[] = [];
    for (let n = node; n; n = n.parent as T) {
      if (!this.isExpanded(n)) {
        chain.push(n);
      }
    }
    const expanded = chain.reverse().filter(n => {
      const applied = this.applyToggle(n, true);
      if (applied) {
        n.expanded = true;
      }
      return applied;
    });
    if (expanded.length > 0) {
      this.dataChange.next(this.data);
      expanded.forEach(n => this.nodeExpanded$.next(n));
    }
  }

  /** Changes the rows for the toggle without announcing it; false when there is nothing to change. */
  private applyToggle(node: T, expand: boolean): boolean {
    if (!node) {
      return false;
    }

    const children = this.filters.visibleChildren(this._database.children(node));
    // Prefer object identity so repeated occurrences with identical names remain
    // independent. The query path is only a compatibility fallback when a
    // wrapper instance has been recreated, and is rejected when ambiguous.
    const index = this.getNodeIndex(node);

    if (!children || index < 0) {
      // If no children, or cannot find the node, no op
      return false;
    }

    if (expand) {
      children.map(e => e as T).forEach(e => {
        e.expanded = false;
        e.addChangeListener(this);
      });
      this.data.splice(index + 1, 0, ...children);
    } else {
      let count = 0;
      for (
        let i = index + 1;
        i < this.data.length && this.data[i].level > node.level;
        i++, count++
      ) {
      }
      this.data.splice(index + 1, count).forEach(e => {
        e.expanded = false;
        e.removeChangeListener(this);
      });

      // Release an unchanged BBIEP subtree after collapse. Changed children
      // must remain materialized so edits (including uplift mappings held by
      // wrapped nodes) are not lost.
      if (node.bieType === 'BBIEP') {
        if (children.length > 0 && children.every(e => !e.isChanged)) {
          node.children = [];
        }
      }
    }
    return true;
  }

  getNodeIndex(node: T): number {
    return findRowIndex(this.data, node);
  }

  loadDetails(node: T, callbackFn?) {
    if (node.detail.isLoaded) {
      return callbackFn && callbackFn(node);
    }

    switch (node.bieType.toUpperCase()) {
      case 'ABIE':
        const abieNode = (node as unknown as AbieFlatNode);

        const doAfterAbie =
            (abieDetails: AbieDetails, asbiepDetails: AsbiepDetails,
             basedAbieDetails?: AbieDetails, basedAsbiepDetails?: AsbiepDetails) => {
          (node.detail as BieEditAbieNodeDetail).acc = abieDetails.basedAcc;
          (node.detail as BieEditAbieNodeDetail).abie.update(abieDetails);
          (node.detail as BieEditAbieNodeDetail).asccp = asbiepDetails.basedAsccp;
          (node.detail as BieEditAbieNodeDetail).asbiep.update(asbiepDetails);

          if (basedAbieDetails && basedAsbiepDetails) {
            const basedNode = Object.create(node);

            (node.detail as BieEditAbieNodeDetail).base = new BieEditAbieNodeDetail(basedNode);
            (node.detail as BieEditAbieNodeDetail).base.acc = basedAbieDetails.basedAcc;
            (node.detail as BieEditAbieNodeDetail).base.abie.update(basedAbieDetails);
            (node.detail as BieEditAbieNodeDetail).base.asccp = basedAsbiepDetails.basedAsccp;
            (node.detail as BieEditAbieNodeDetail).base.asbiep.update(basedAsbiepDetails);
          }

          (node.detail as BieEditAbieNodeDetail).reset();
          node.detail.isLoaded = true;
          return callbackFn && callbackFn(node);
        };

        if (!node.inherited) {
          forkJoin([
            this.service.getAbieDetailsByPath(node.topLevelAsbiepId, abieNode.accNode.manifestId, abieNode.abiePath),
            this.service.getAsbiepDetailsByPath(node.topLevelAsbiepId, abieNode.asccpNode.manifestId, abieNode.asbiepPath)
          ]).subscribe(([abieDetails, asbiepDetails]) => {
            return doAfterAbie(abieDetails, asbiepDetails);
          });
        } else {
          forkJoin([
            this.service.getAbieDetailsByPath(node.topLevelAsbiepId, abieNode.accNode.manifestId, abieNode.abiePath),
            this.service.getAsbiepDetailsByPath(node.topLevelAsbiepId, abieNode.asccpNode.manifestId, abieNode.asbiepPath),
            this.service.getAbieDetailsByPath(node.basedTopLevelAsbiepId, abieNode.accNode.manifestId, abieNode.abiePath),
            this.service.getAsbiepDetailsByPath(node.basedTopLevelAsbiepId, abieNode.asccpNode.manifestId, abieNode.asbiepPath)
          ]).subscribe(([abieDetails, asbiepDetails, basedAbieDetails, basedAsbiepDetails]) => {
            return doAfterAbie(abieDetails, asbiepDetails, basedAbieDetails, basedAsbiepDetails);
          });
        }
        break;

      case 'ASBIEP':
        const asbiepNode = (node as unknown as AsbiepFlatNode);

        const doAfterAsbiep = (
          asbieDetails: AsbieDetails, asbiepDetails: AsbiepDetails, abieDetails: AbieDetails,
          basedAsbieDetails?: AsbieDetails, basedAsbiepDetails?: AsbiepDetails, basedAbieDetails?: AbieDetails) => {
          const storedCardinalityMax = (node.detail as BieEditAsbiepNodeDetail).asbie.cardinalityMax;
          const storedDeprecated = (node.detail as BieEditAsbiepNodeDetail).asbie.deprecated;
          (node.detail as BieEditAsbiepNodeDetail).ascc = asbieDetails.basedAscc;
          (node.detail as BieEditAsbiepNodeDetail).asbie.update(asbieDetails);
          (node.detail as BieEditAsbiepNodeDetail).asccp = asbiepDetails.basedAsccp;
          (node.detail as BieEditAsbiepNodeDetail).asbiep.update(asbiepDetails);
          if (!!abieDetails) {
            (node.detail as BieEditAsbiepNodeDetail).acc = abieDetails.basedAcc;
            (node.detail as BieEditAsbiepNodeDetail).abie.update(abieDetails);
          }

          if (basedAsbieDetails && basedAsbiepDetails && basedAbieDetails) {
            const basedNode = Object.create(node);

            (node.detail as BieEditAsbiepNodeDetail).base = new BieEditAsbiepNodeDetail(basedNode);
            (node.detail as BieEditAsbiepNodeDetail).base.ascc = basedAsbieDetails.basedAscc;
            (node.detail as BieEditAsbiepNodeDetail).base.asbie.update(basedAsbieDetails);
            (node.detail as BieEditAsbiepNodeDetail).base.asccp = basedAsbiepDetails.basedAsccp;
            (node.detail as BieEditAsbiepNodeDetail).base.asbiep.update(basedAsbiepDetails);
            (node.detail as BieEditAsbiepNodeDetail).base.acc = basedAbieDetails.basedAcc;
            (node.detail as BieEditAsbiepNodeDetail).base.abie.update(basedAbieDetails);
          }

          (node.detail as BieEditAsbiepNodeDetail).reset();
          node.detail.isLoaded = true;
          if (storedCardinalityMax !== undefined) {
            (node.detail as BieEditAsbiepNodeDetail).asbie.cardinalityMax = storedCardinalityMax;
          }
          if (storedDeprecated) {
            (node.detail as BieEditAsbiepNodeDetail).asbie.deprecated = storedDeprecated;
          }

          return callbackFn && callbackFn(node);
        };

        if (!node.inherited) {
          forkJoin([
            this.service.getAsbieDetailsByPath((node.reused) ? (node.parent as AsbiepFlatNode).topLevelAsbiepId : node.topLevelAsbiepId,
                asbiepNode.asccNode.manifestId, asbiepNode.asbiePath),
            this.service.getAsbiepDetailsByPath(node.topLevelAsbiepId, asbiepNode.asccpNode.manifestId, asbiepNode.asbiepPath),
            this.service.getAbieDetailsByPath(node.topLevelAsbiepId, asbiepNode.accNode.manifestId, asbiepNode.abiePath)
          ]).subscribe(([asbieDetails, asbiepDetails, abieDetailss]) => {
            return doAfterAsbiep(asbieDetails, asbiepDetails, abieDetailss);
          });
        } else {
          // The incoming ASBIE path belongs to its containing BIE, even when
          // the referenced BIE has its own inheritance family. Without an
          // inherited owner, the current association is the comparison baseline.
          const associationOwner = node.reused ? (node.parent as BieFlatNode) : node;
          const basedTopLevelAsbiepId = associationOwner.basedTopLevelAsbiepId
            ?? associationOwner.topLevelAsbiepId;
          forkJoin([
            this.service.getAsbieDetailsByPath((node.reused) ? (node.parent as AsbiepFlatNode).topLevelAsbiepId : node.topLevelAsbiepId,
                asbiepNode.asccNode.manifestId, asbiepNode.asbiePath),
            this.service.getAsbiepDetailsByPath(node.topLevelAsbiepId, asbiepNode.asccpNode.manifestId, asbiepNode.asbiepPath),
            this.service.getAbieDetailsByPath(node.topLevelAsbiepId, asbiepNode.accNode.manifestId, asbiepNode.abiePath),
            this.service.getAsbieDetailsByPath(basedTopLevelAsbiepId,
                asbiepNode.asccNode.manifestId, asbiepNode.asbiePath)
          ]).subscribe(([asbieDetails, asbiepDetails, abieDetails, basedAsbieDetails]) => {
            if (asbieDetails.toAsbiepId === basedAsbieDetails.toAsbiepId) {
              return doAfterAsbiep(asbieDetails, asbiepDetails, abieDetails, basedAsbieDetails, asbiepDetails, abieDetails);
            } else if (!basedAsbieDetails.toAsbiepId) {
              // The base BIE no longer reuses a BIE here, so its side is what it holds at this path itself.
              forkJoin([
                this.service.getAsbiepDetailsByPath(basedTopLevelAsbiepId,
                    asbiepNode.asccpNode.manifestId, asbiepNode.asbiepPath),
                this.service.getAbieDetailsByPath(basedTopLevelAsbiepId, asbiepNode.accNode.manifestId, asbiepNode.abiePath)
              ]).subscribe(([basedAsbiepDetails, basedAbieDetails]) => {
                return doAfterAsbiep(asbieDetails, asbiepDetails, abieDetails,
                    basedAsbieDetails, basedAsbiepDetails, basedAbieDetails);
              });
            } else {
              this.service.getAsbiepDetails(basedAsbieDetails.toAsbiepId).subscribe(
                basedAsbiepDetail => this.service.getAbieDetails(basedAsbiepDetail.roleOfAbieId).subscribe(
                  basedAbieDetails => {
                    return doAfterAsbiep(asbieDetails, asbiepDetails, abieDetails,
                        basedAsbieDetails, basedAsbiepDetail, basedAbieDetails);
                  }
                )
              );
            }
          });
        }
        break;

      case 'BBIEP':
        const bbiepNode = (node as unknown as BbiepFlatNode);

        const doAfterBbiep = (
          bbieDetails: BbieDetails, bbiepDetails: BbiepDetails, bdtDetail: DtDetails,
          basedBbieDetails?: BbieDetails, basedBbiepDetails?: BbiepDetails, basedBdtDetail?: DtDetails) => {
          const storedCardinalityMax = (node.detail as BieEditBbiepNodeDetail).bbie.cardinalityMax;
          const storedDeprecated = (node.detail as BieEditBbiepNodeDetail).bbie.deprecated;

          // If a value constraint is not specified in the BCC, use the one from the BCCP.
          if (!bbieDetails.valueConstraint ||
              (!bbieDetails.valueConstraint.defaultValue && !bbieDetails.valueConstraint.fixedValue)) {
            bbieDetails.valueConstraint = bbiepDetails.valueConstraint;
          }

          (node.detail as BieEditBbiepNodeDetail).bcc = bbieDetails.basedBcc;
          (node.detail as BieEditBbiepNodeDetail).bbie.update(bbieDetails);
          (node.detail as BieEditBbiepNodeDetail).bccp = bbiepDetails.basedBccp;
          (node.detail as BieEditBbiepNodeDetail).bbiep.update(bbiepDetails);
          (node.detail as BieEditBbiepNodeDetail).bdt = bdtDetail;

          if (basedBbieDetails && basedBbiepDetails && basedBdtDetail) {
            const basedNode = Object.create(node);

            // If a value constraint is not specified in the BCC, use the one from the BCCP.
            if (!basedBbieDetails.valueConstraint ||
                (!basedBbieDetails.valueConstraint.defaultValue && !basedBbieDetails.valueConstraint.fixedValue)) {
              basedBbieDetails.valueConstraint = basedBbiepDetails.valueConstraint;
            }

            (node.detail as BieEditBbiepNodeDetail).base = new BieEditBbiepNodeDetail(basedNode);
            (node.detail as BieEditBbiepNodeDetail).base.bcc = basedBbieDetails.basedBcc;
            (node.detail as BieEditBbiepNodeDetail).base.bbie.update(basedBbieDetails);
            (node.detail as BieEditBbiepNodeDetail).base.bccp = basedBbiepDetails.basedBccp;
            (node.detail as BieEditBbiepNodeDetail).base.bbiep.update(basedBbiepDetails);
            (node.detail as BieEditBbiepNodeDetail).base.bdt = basedBdtDetail;
          }

          (node.detail as BieEditBbiepNodeDetail).reset();
          node.detail.isLoaded = true;
          if (storedCardinalityMax !== undefined) {
            (node.detail as BieEditBbiepNodeDetail).bbie.cardinalityMax = storedCardinalityMax;
          }
          if (storedDeprecated) {
            (node.detail as BieEditBbiepNodeDetail).bbie.deprecated = storedDeprecated;
          }
          return callbackFn && callbackFn(node);
        };

        if (!node.inherited) {
          forkJoin([
            this.service.getBbieDetailsByPath(node.topLevelAsbiepId, bbiepNode.bccNode.manifestId, bbiepNode.bbiePath),
            this.service.getBbiepDetailsByPath(node.topLevelAsbiepId, bbiepNode.bccpNode.manifestId, bbiepNode.bbiepPath),
            this.ccService.getDtDetails(bbiepNode.bdtNode.manifestId)
          ]).subscribe(([bbieDetails, bbiepDetails, bdtDetail]) => {
            return doAfterBbiep(bbieDetails, bbiepDetails, bdtDetail);
          });
        } else {
          forkJoin([
            this.service.getBbieDetailsByPath(node.topLevelAsbiepId, bbiepNode.bccNode.manifestId, bbiepNode.bbiePath),
            this.service.getBbiepDetailsByPath(node.topLevelAsbiepId, bbiepNode.bccpNode.manifestId, bbiepNode.bbiepPath),
            this.ccService.getDtDetails(bbiepNode.bdtNode.manifestId),
            this.service.getBbieDetailsByPath(node.basedTopLevelAsbiepId, bbiepNode.bccNode.manifestId, bbiepNode.bbiePath),
            this.service.getBbiepDetailsByPath(node.basedTopLevelAsbiepId, bbiepNode.bccpNode.manifestId, bbiepNode.bbiepPath)
          ]).subscribe(([bbieDetails, bbiepDetails, bdtDetail, basedBbieDetails, basedBbiepDetails]) => {

            this.ccService.getDtDetails(basedBbiepDetails.basedBccp.dtManifestId).subscribe(basedBdtDetail => {
              return doAfterBbiep(bbieDetails, bbiepDetails, bdtDetail, basedBbieDetails, basedBbiepDetails, basedBdtDetail);
            });
          });
        }
        break;

      case 'BBIE_SC':
        const bbieScNode = (node as unknown as BbieScFlatNode);

        const doAfterBbieSc =
            (bbieScDetails: BbieScDetails, bdtDetails: DtDetails, basedBbieScDetails?: BbieScDetails, basedBdtDetails?: DtDetails) => {
              const storedCardinalityMax = (node.detail as BieEditBbieScNodeDetail).bbieSc.cardinalityMax;
              const storedDeprecated = (node.detail as BieEditBbieScNodeDetail).bbieSc.deprecated;
              (node.detail as BieEditBbieScNodeDetail).bdtSc = bbieScDetails.basedDtSc;
              (node.detail as BieEditBbieScNodeDetail).bbieSc.update(bbieScDetails);
              (node.detail as BieEditBbieScNodeDetail).bdt = bdtDetails;

              if (basedBbieScDetails && basedBdtDetails) {
                const basedNode = Object.create(node);

                (node.detail as BieEditBbieScNodeDetail).base = new BieEditBbieScNodeDetail(basedNode);
                (node.detail as BieEditBbieScNodeDetail).base.bdtSc = (basedBbieScDetails as unknown as BieEditBbieScNodeDetail).bdtSc;
                (node.detail as BieEditBbieScNodeDetail).base.bbieSc.update(basedBbieScDetails);
                (node.detail as BieEditBbieScNodeDetail).base.bdt = basedBdtDetails;
              }

              (node.detail as BieEditBbieScNodeDetail).reset();
              node.detail.isLoaded = true;
              if (storedCardinalityMax !== undefined) {
                (node.detail as BieEditBbieScNodeDetail).bbieSc.cardinalityMax = storedCardinalityMax;
              }
              if (storedDeprecated) {
                (node.detail as BieEditBbieScNodeDetail).bbieSc.deprecated = storedDeprecated;
              }
              return callbackFn && callbackFn(node);
            };

        if (!node.inherited) {
          forkJoin([
            this.service.getBbieScDetailsByPath(node.topLevelAsbiepId, bbieScNode.bdtScNode.manifestId, bbieScNode.bbieScPath),
            this.ccService.getDtDetails(bbieScNode.bdtNode.manifestId)
          ]).subscribe(([bbieScDetails, bdtDetail]) => {
            return doAfterBbieSc(bbieScDetails, bdtDetail);
          });
        } else {
          forkJoin([
            this.service.getBbieScDetailsByPath(node.topLevelAsbiepId, bbieScNode.bdtScNode.manifestId, bbieScNode.bbieScPath),
            this.ccService.getDtDetails(bbieScNode.bdtNode.manifestId),
            this.service.getBbieScDetailsByPath(node.basedTopLevelAsbiepId, bbieScNode.bdtScNode.manifestId, bbieScNode.bbieScPath)
          ]).subscribe(([bbieScDetails, bdtDetail, basedBbieScDetail]) => {

            this.ccService.getDtDetails(basedBbieScDetail.basedDtSc.ownerDtManifestId).subscribe(basedBdtDetail => {
              return doAfterBbieSc(bbieScDetails, bdtDetail, basedBbieScDetail, basedBdtDetail);
            });
          });
        }
        break;
    }
  }
}

export class BieFlatNodeDataSourceSearcher<T extends BieFlatNode>
  extends TreeNodeSearcher<T, BieFlatNodeDataSource<T>>
  implements ChangeListener<BieFlatNodeDataSource<T>> {

  /** What the backend said about the server predicates of the latest search: about the BIE, and about its components. */
  private serverMarks: BieServerMarks | undefined;
  private componentMarks: CcServerMarks | undefined;
  private readonly serverNames: ReadonlySet<string>;

  /**
   * @param serverSearch          asks the backend about the text of the BIE (definition, remark, ...); a tree that is not a saved
   *                              BIE (the target of an uplift) has none and so cannot be searched by that text
   * @param componentServerSearch asks the backend about the definitions of the core components the tree profiles
   * @param serverValues          asks the backend for the values the search bar offers after `business_term =`
   */
  constructor(dataSource: BieFlatNodeDataSource<T>,
              private database: BieFlatNodeDatabase<T>,
              private serverSearch?: BieServerSearch,
              private componentServerSearch?: CcServerSearch,
              serverValues?: BieServerValues) {
    super(dataSource);
    const names = new Set<string>();
    if (serverSearch) {
      // a value domain is the BIE's where it stores one and the data type's where it does not: both are needed
      BIE_TEXT_ATTRIBUTES.forEach(name => (componentServerSearch || !BIE_VALUE_DOMAIN_ATTRIBUTES.has(name)) && names.add(name));
    }
    if (componentServerSearch) {
      BIE_COMPONENT_TEXT_ATTRIBUTES.forEach(name => names.add(name));
    }
    this.serverNames = names;
    (this as { searchAttributes: SearchAttribute[] }).searchAttributes =
      BIE_SEARCH_ATTRIBUTES.filter(a => a.source !== 'server' || names.has(a.name.toLowerCase()))
        .map(a => serverValues && BIE_SUGGESTED_ATTRIBUTES.has(a.name) ? { ...a, valueSource: (text: string) => serverValues(a.name, text) } : a);
    dataSource.addListener(this);
    dataSource.searcher = this;
  }

  protected override serverAttributes(): ReadonlySet<string> {
    return this.serverNames;
  }

  protected override async resolveServerPredicates(predicates: ServerPredicate[], caseSensitive: boolean): Promise<void> {
    let own = predicates.filter(p => BIE_TEXT_ATTRIBUTES.has(p.attribute));
    if (this.componentServerSearch && own.some(p => BIE_VALUE_DOMAIN_ATTRIBUTES.has(p.attribute))) {
      own = [...own, BIE_VALUE_DOMAIN_ROW_PREDICATE];
    }
    if (this.componentServerSearch && own.some(p => BIE_VALUE_CONSTRAINT_ATTRIBUTES.has(p.attribute))) {
      own = [...own, ...BIE_VALUE_CONSTRAINT_ROW_PREDICATES];
    }
    const components = !this.componentServerSearch ? [] :
      predicates.filter(p => BIE_COMPONENT_TEXT_ATTRIBUTES.has(p.attribute) || BIE_CC_FALLBACK_ATTRIBUTES.has(p.attribute));
    const root = this.dataSource.data[0]?.self as unknown as AbieFlatNode;
    const [bie, cc] = await Promise.all([
      own.length > 0 ? this.serverSearch(own, caseSensitive) : undefined,
      components.length > 0 ? this.componentServerSearch({ type: 'ASCCP', manifestId: root.asccpNode.manifestId }, components, caseSensitive) : undefined
    ]);
    this.serverMarks = bie ? new BieServerMarks(own, bie, caseSensitive) : undefined;
    this.componentMarks = cc ? new CcServerMarks(components, cc, caseSensitive) : undefined;
  }

  protected override clearServerPredicates() {
    this.serverMarks = undefined;
    this.componentMarks = undefined;
  }

  /**
   * The BIE tree as the searcher sees it: its DAG (what the tree shows, so only what its filters let stay), and the attributes a search expression may ask about (`name`, `displayName`, `type`, `used`, `inherited`,
   * `reused`). A filter changes what the DAG holds, not how it is searched.
   */
  protected override graphAdapter(): TreeGraphAdapter<T> {
    return describeTree<T, NonNullable<ReturnType<BieFlatNodeDatabase<T>['searchGraph']>>>({
      graph: () => this.database.searchGraph(this.dataSource.data[0], this.serverMarks, this.componentMarks),
      namesOf: node => {
        const raw = node.self || node;
        return raw.isGroup ? undefined : [raw.name, raw.displayName].filter(name => !!name);
      },
      attributesOf: (node, graph) => {
        const raw = node.self || node;
        return {
          ...bieSearchAttributes(raw, raw.displayName || raw.name),
          used: isUsedInTree(raw), inherited: !!raw.inherited, reused: !!raw.reused,
          ...graph?.flagsOf(node)
        };
      },
      childrenOf: node => this.database.children(node)
    });
  }

  onChange(entity: BieFlatNodeDataSource<T>, propertyName: string, val: any) {
    if (propertyName === HIDE_UNUSED_FILTER) {
      this.resetSearch();
    }
  }


}

/**
 * What a search predicate can ask about a BIE node besides its BIE state: its type and the core component it profiles.
 * `definition` is the one of the BIE (the "Context Definition" of the details); the others are those of the core
 * components the row shows: `association_definition` (ASCC or BCC), `component_definition` (ASCCP, BCCP or DT_SC) and
 * `type_definition` (ACC).
 */
/**
 * Whether an ancestor is a group the rule "a component is not expanded below itself" does not go by. A semantic group
 * is not shown in a BIE tree (what it holds is shown where it stands), so it is no place a component can repeat: only
 * a group directly above a group (a group in a group) counts, as that is what keeps a group from holding itself.
 */
function isAboveInternally(node: BieFlatNode, ancestor: BieFlatNode, onlyGroupsBetween: boolean): boolean {
  return !!ancestor?.isGroup && !(onlyGroupsBetween && !!node?.isGroup);
}

function bieSearchAttributes(node: BieFlatNode, text: string): Record<string, AttrValue> {
  const component = node instanceof BbiepFlatNode ? node.bccpNode : node instanceof BbieScFlatNode ? node.bdtScNode
    : node instanceof AsbiepFlatNode ? node.asccpNode : node instanceof AbieFlatNode ? node.accNode : undefined;
  const association = bieAssociation(node);
  return {
    ...componentSearchAttributes(node.bieType, text, component, association, bieCardinality(node)),
    // what is set on the BIE counts besides what the core component says (nillable when either is, deprecated likewise)
    // only an ASBIEP and a BBIEP can be nillable: the other nodes have no such value, as in the component trees
    nillable: node instanceof AsbiepFlatNode || node instanceof BbiepFlatNode ?
      !!(node.bieNillable || component?.nillable || association?.nillable) : undefined,
    deprecated: !!(node.deprecated || component?.deprecated),
    // an ABIE has no display name of its own
    display_name: node.bieType !== 'ABIE' && node.displayName ? node.displayName : undefined,
  };
}

/** Whether the node is used and so is everything above it: what is below an unused node is shown as unused. */
function isUsedInTree(node: BieFlatNode): boolean {
  for (let n: BieFlatNode = node; n; n = n.parent as BieFlatNode) {
    if (!(n.self || n).used) {
      return false;
    }
  }
  return true;
}

/** The ASCC or BCC that ties a node to its parent (the other types have none). */
function bieAssociation(node: BieFlatNode): CcGraphNode | undefined {
  return node instanceof BbiepFlatNode ? node.bccNode : node instanceof AsbiepFlatNode ? node.asccNode : undefined;
}

/** What the backend is asked about for a node: the core components its definitions are those of. */
function biePlace(node: BieFlatNode): CcPlace {
  const association = bieAssociation(node);
  const associationKey: CcKey | undefined = association ?
    { type: node instanceof BbiepFlatNode ? 'bcc' : 'ascc', manifestId: association.manifestId } : undefined;
  const component: CcKey | undefined = node instanceof BbiepFlatNode ? { type: 'bccp', manifestId: node.bccpNode.manifestId }
    : node instanceof BbieScFlatNode ? { type: 'dtSc', manifestId: node.bdtScNode.manifestId }
      : node instanceof AbieFlatNode ? { type: 'asccp', manifestId: node.asccpNode.manifestId } : undefined;
  return {
    own: associationKey ?? component,
    association: associationKey,
    component,
    type: node instanceof AbieFlatNode ? { type: 'acc', manifestId: node.accNode.manifestId } : undefined,
    // what the edit screen shows for a BBIEP the BIE stores no value constraint for is that of its BCCP, for a BBIE_SC that of its DT_SC
    valueConstraint: node instanceof BbiepFlatNode || node instanceof BbieScFlatNode ? component : undefined
  };
}

/** The rows of the BIE that a node's text is kept in, as the backend names them (`BieSearchNodeKey`). */
function bieRows(node: BieFlatNode): { table: string, hashPath: string, ownerTopLevelAsbiepId?: number }[] {
  const owner = node.topLevelAsbiepId;
  switch (node.bieType) {
    case 'ABIE':
      return [
        { table: 'asbiep', hashPath: (node as AbieFlatNode).asbiepHashPath, ownerTopLevelAsbiepId: owner },
        { table: 'abie', hashPath: node.hashPath, ownerTopLevelAsbiepId: owner }
      ];
    case 'ASBIEP': {
      // On a reused ASBIEP, the ASBIE row belongs to the outer BIE while the ASBIEP and ABIE rows belong to the reused BIE.
      const asbieOwner = node.reused ? ((node.parent as BieFlatNode)?.topLevelAsbiepId ?? owner) : owner;
      return [
        { table: 'asbie', hashPath: (node as AsbiepFlatNode).asbieHashPath, ownerTopLevelAsbiepId: asbieOwner },
        { table: 'asbiep', hashPath: (node as AsbiepFlatNode).asbiepHashPath, ownerTopLevelAsbiepId: owner },
        { table: 'abie', hashPath: node.hashPath, ownerTopLevelAsbiepId: owner }
      ];
    }
    case 'BBIEP':
      return [
        { table: 'bbie', hashPath: (node as BbiepFlatNode).bbieHashPath, ownerTopLevelAsbiepId: owner },
        { table: 'bbiep', hashPath: (node as BbiepFlatNode).bbiepHashPath, ownerTopLevelAsbiepId: owner }
      ];
    case 'BBIE_SC':
      return [{ table: 'bbie_sc', hashPath: (node as BbieScFlatNode).bbieScHashPath, ownerTopLevelAsbiepId: owner }];
    default:
      return [];
  }
}

/** The path of the first row of a node (the one the paths of its rows and of everything below it start with). */
function bieEntryPath(node: BieFlatNode): string {
  switch (node.bieType) {
    case 'ABIE':
      return (node as AbieFlatNode).asbiepPath;
    case 'ASBIEP':
      return (node as AsbiepFlatNode).asbiePath;
    case 'BBIEP':
      return (node as BbiepFlatNode).bbiePath;
    case 'BBIE_SC':
      return (node as BbieScFlatNode).bbieScPath;
    default:
      return node.path;
  }
}

/**
 * What a node says now about the server predicates, when it has text that is not saved yet: the answer of the backend
 * is about what is saved. Undefined when the node has nothing unsaved (or its details are not loaded).
 */
function unsavedFlags(node: BieFlatNode, marks: BieServerMarks): Record<string, AttrValue> | undefined {
  const detail = (node as BieFlatNodeImpl)._detail;
  if (!detail || !detail.isChanged) {
    return undefined;
  }
  const flags: Record<string, AttrValue> = {};
  // the fixed value and the default value are the BIE's while it has one of them, and those of the core component after
  // it has none: a place that holds none now says nothing about them, so that the core component's answer stands
  const constraintText = (attribute: string) => unsavedText(node, detail, attribute);
  const noConstraint = constraintText('fixed_value') !== null && !constraintText('fixed_value') && !constraintText('default_value');
  for (const predicate of marks.predicates) {
    const text = unsavedText(node, detail, predicate.attribute);
    if (text === null) {
      continue;
    }
    if (BIE_VALUE_CONSTRAINT_ROW_PREDICATES.includes(predicate)) {
      flags[predicate.flag] = !!text;
    } else if (!(noConstraint && BIE_VALUE_CONSTRAINT_ATTRIBUTES.has(predicate.attribute))) {
      flags[predicate.flag] = satisfiesServerPredicate(text, predicate, marks.caseSensitive);
    }
  }
  return Object.keys(flags).length > 0 ? flags : undefined;
}

/** The text the details of a node hold for the attribute; undefined when it has none, null when the details do not know it. */
function unsavedText(node: BieFlatNode, detail: BieEditNodeDetail, attribute: string): string | undefined | null {
  let values: Record<string, string | undefined>;
  switch (node.bieType) {
    case 'ABIE': {
      const d = detail as BieEditAbieNodeDetail;
      values = { definition: d.asbiep.definition, remark: d.asbiep.remark };
      break;
    }
    case 'ASBIEP': {
      const d = detail as BieEditAsbiepNodeDetail;
      values = { definition: d.asbie.definition, remark: d.asbiep.remark };
      break;
    }
    case 'BBIEP': {
      const d = detail as BieEditBbiepNodeDetail;
      values = {definition: d.bbie.definition, remark: d.bbiep.remark, example: d.bbie.example,
        fixed_value: d.bbie.fixedValue, default_value: d.bbie.defaultValue};
      break;
    }
    case 'BBIE_SC': {
      const d = (detail as BieEditBbieScNodeDetail).bbieSc;
      values = { definition: d.definition, remark: d.remark, example: d.example, fixed_value: d.fixedValue, default_value: d.defaultValue };
      break;
    }
    default:
      return null;
  }
  return attribute in values ? values[attribute] : null;
}

/** The cardinality of the ASBIE, BBIE or BBIE_SC that ties a node to its parent (an ABIE has none). */
function bieCardinality(node: BieFlatNode): NodeCardinality | undefined {
  return node.bieType === 'ABIE' || node.bieType === undefined ? undefined : { min: node.cardinalityMin, max: node.cardinalityMax };
}
