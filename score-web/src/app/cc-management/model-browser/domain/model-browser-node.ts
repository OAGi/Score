import { associationIdKey, cardinalityKey, componentSearchAttributes, NodeCardinality } from '../../../common/tree-search/component-search-attributes';
import { AttrValue } from '../../../common/tree-search/search-expression';
import { MODEL_BROWSER_SEARCH_ATTRIBUTES, SearchAttribute } from '../../../common/tree-search/search-suggest';
import { ServerPredicate } from '../../../common/tree-search/server-predicate';
import { CcKey, CcPlace, CcSearchRoot, CcServerMarks, CcServerSearch } from '../../domain/cc-server-search';
import { CollectionViewer, DataSource, SelectionChange } from '@angular/cdk/collections';
import { ChangeListener } from '../../../bie-management/domain/bie-flat-tree';
import { describeTree, TreeGraphAdapter } from '../../../common/tree-search/graph-tree-search';
import { SearchDag, SearchDagBuilder } from '../../../common/tree-search/search-dag';
import { TreeNodeSearcher } from '../../../common/tree-search/tree-node-searcher';
import { FlatNode, getKey } from '../../../common/flat-tree';
import { BehaviorSubject, forkJoin, Observable, Subject } from 'rxjs';
import {
  AccDetails,
  AsccDetails,
  AsccpDetails,
  BccDetails,
  BccpDetails,
  CcGraph,
  CcGraphNode,
  DtAwdPriDetails,
  DtDetails,
  DtScAwdPriDetails,
  DtScDetails
} from '../../domain/core-component-node';
import { hashCode4String, sha256 } from '../../../common/utility';
import { CcNodeService } from '../../domain/core-component-node.service';
import { applyViewOrder, asccViewOrderKey, bccViewOrderKey, BieViewOrderEntry } from './bie-view-order';

export interface ModelBrowserNode extends FlatNode {

  self: ModelBrowserNode;
  ccType: string;
  deprecated: boolean;
  ccDeprecated: boolean;
  rootNode: ModelBrowserNode;

  required?: boolean;
  locked?: boolean;
  reused?: boolean;

  isGroup: boolean;
  isChanged: boolean;
  isCycle: boolean;
  isChoice: boolean;

  cardinalityMin: number;
  cardinalityMax: number;

  path: string;
  hashPath: string;

  detail: ModelBrowserNodeDetail;

  parents: ModelBrowserNode[];

  showCopyLinkIcon: boolean;
  queryPath: string;

  addChangeListener(listener: ChangeListener<ModelBrowserNode>);

  removeChangeListener(listener: ChangeListener<ModelBrowserNode>);

  fireChangeEvent(propertyName: string, val: any);

  reset();

}

export abstract class ModelBrowserNodeImpl implements ModelBrowserNode {

  get self(): ModelBrowserNode {
    return this;
  }

  get type(): string {
    return this.ccType;
  }

  set type(value: string) {
    this.ccType = value;
  }

  get ccType(): string {
    return this._ccType;
  }

  set ccType(value: string) {
    this._ccType = value;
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

  get parents(): ModelBrowserNode[] {
    let node: ModelBrowserNode = this;
    const result: ModelBrowserNode[] = [node];
    while (node.parent) {
      if (!(node.parent as ModelBrowserNode).isGroup && !(node.parent as ModelBrowserNode).isChoice) {
        result.push(node.parent as ModelBrowserNode);
      }
      node = node.parent as ModelBrowserNode;
    }
    return result.reverse();
  }

  get expanded(): boolean {
    return this._expanded || false;
  }

  set expanded(expanded: boolean) {
    this._expanded = expanded;
    this.children.filter(e => (e as ModelBrowserNode).isGroup || (e as ModelBrowserNode).isChoice)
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

  get hashCode() {
    let hashCode = 7;
    hashCode = 31 * hashCode + hashCode4String(this.hashPath);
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

  get detail(): ModelBrowserNodeDetail {
    if (this._detail === undefined) {
      if (this.ccType === 'ACC') {
        this._detail = new ModelBrowserAccNodeDetail(this);
      } else if (this.ccType === 'ASCCP') {
        this._detail = new ModelBrowserAsccpNodeDetail(this);
      } else if (this.ccType === 'BCCP') {
        this._detail = new ModelBrowserBccpNodeDetail(this);
      } else {
        this._detail = new ModelBrowserDtScNodeDetail(this);
      }
    }
    return this._detail;
  }

  set detail(detail: ModelBrowserNodeDetail) {
    this._detail = detail;
  }

  changeListeners: ChangeListener<ModelBrowserNode>[] = [];
  $hashCode?: number;

  name: string;
  level: number;

  _ccType: string;
  _expanded = false;
  _expandable: boolean = undefined;
  required?: boolean;
  locked?: boolean;
  _reused?: boolean;
  isCycle = false;

  parent?: ModelBrowserNode;
  _children: ModelBrowserNode[] = [];
  _detail: ModelBrowserNodeDetail;

  deprecated: boolean;
  rootNode: ModelBrowserAccNode;

  dataSource: ModelBrowserNodeDataSource<any>;

  showCopyLinkIcon = false;

  get queryPath(): string {
    let parent = this.parent;
    while (!!parent && (parent.isGroup || parent.isChoice)) {
      parent = parent.parent as ModelBrowserNode;
    }

    if (!!parent) {
      return [parent.queryPath,
        this.name.replace(new RegExp(' ', 'g'), '')].join('/');
    }
    return this.name.replace(new RegExp(' ', 'g'), '');
  }

  reset() {
    this.$hashCode = this.hashCode;
    if (this._detail) {
      this._detail.reset();
    }
    this.fireChangeEvent('reset', this);
  }

  addChangeListener(listener: ChangeListener<ModelBrowserNode>) {
    if (listener && this.changeListeners.indexOf(listener) === -1) {
      this.changeListeners.push(listener);
    }
  }

  removeChangeListener(listener: ChangeListener<ModelBrowserNode>) {
    if (!!listener && this.changeListeners.indexOf(listener) > -1) {
      this.changeListeners.splice(this.changeListeners.indexOf(listener), 1);
    }
  }

  fireChangeEvent(propertyName: string, val: any) {
    this.changeListeners.forEach(listener => {
      listener.onChange(this, propertyName, val);
    });
  }

  getChildren(options?: any | undefined): ModelBrowserNode[] {
    return this._children;
  }

  get children(): ModelBrowserNode[] {
    return this.getChildren();
  }

  set children(children: ModelBrowserNode[]) {
    this._children = children;
  }

  get expandable(): boolean {
    if (this._expandable !== undefined) {
      return this._expandable;
    }
    if (this._children.length === 0) {
      this.dataSource.database.loadChildren(this);
    }
    this._expandable = this._children.length !== 0;
    this._expandable = this.dataSource.database.children(this).length > 0;
    return this._expandable;
  }

  set expandable(expandable: boolean) {
    this._expandable = expandable;
  }
}

export class ModelBrowserAccNode extends ModelBrowserNodeImpl {

  protected _asccpPath: string;
  private _path: string;
  private _asccpHashPath: string;
  private _hashPath: string;

  asccpNode: CcGraphNode;
  accNode: CcGraphNode;

  constructor() {
    super();
    this.ccType = 'ACC';
  }

  get accManifestId(): number {
    return this.accNode.manifestId;
  }

  get asccpManifestId(): number {
    return this.asccpNode.manifestId;
  }

  get asccpPath(): string {
    if (!this._asccpPath) {
      this._asccpPath = 'ASCCP-' + this.asccpNode.manifestId;
    }
    return this._asccpPath;
  }

  get asccpHashPath(): string {
    if (!this._asccpHashPath) {
      this._asccpHashPath = sha256(this.asccpPath);
    }
    return this._asccpHashPath;
  }

  get accPath(): string {
    return (this.isGroup) ? (this.parent as ModelBrowserAccNode).accPath : this.path;
  }

  get accHashPath(): string {
    return (this.isGroup) ? (this.parent as ModelBrowserAccNode).accHashPath : this.hashPath;
  }

  get path(): string {
    if (!this._path) {
      this._path = [this.asccpPath, 'ACC-' + this.accNode.manifestId].join('>');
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
}

export class ModelBrowserAsccpNode extends ModelBrowserAccNode {
  private _asccPath: string;
  private _asccHashPath: string;

  intermediateAccNodes: CcGraphNode[];
  asccNode: CcGraphNode;

  private _cardinalityMin: number = undefined;
  private _cardinalityMax: number = undefined;

  constructor() {
    super();
    this.ccType = 'ASCCP';
  }

  get asccManifestId(): number {
    return this.asccNode.manifestId;
  }

  get type(): string {
    if (this.name === 'Extension') {
      return this.ccType + '-EXTENSION';
    }
    return this.ccType;
  }

  get isGroup(): boolean {
    return this.accNode.componentType.endsWith('Group');
  }

  get isChoice(): boolean {
    return this.accNode.componentType.endsWith('Choice');
  }

  get asccPath(): string {
    if (!this._asccPath) {
      let arr;
      if (this.intermediateAccNodes && this.intermediateAccNodes.length > 0) {
        arr = [(this.parent as ModelBrowserAsccpNode).asccpPath, this.intermediateAccNodes.map(e => getKey(e)).join('>')];
      } else {
        arr = [(this.parent as ModelBrowserNode).path,];
      }
      arr.push('ASCC-' + this.asccNode.manifestId);
      this._asccPath = arr.join('>');
    }
    return this._asccPath;
  }

  get asccHashPath(): string {
    if (!this._asccHashPath) {
      this._asccHashPath = sha256(this.asccPath);
    }
    return this._asccHashPath;
  }

  get asccpPath(): string {
    if (!this._asccpPath) {
      if (this.reused) {
        this._asccpPath = 'ASCCP-' + this.asccpNode.manifestId;
      } else {
        this._asccpPath = [this.asccPath, 'ASCCP-' + this.asccpNode.manifestId].join('>');
      }
    }
    return this._asccpPath;
  }

  get reused(): boolean {
    return this._reused || false;
  }

  set reused(reused: boolean) {
    this._reused = reused;
    this._asccPath = undefined;
  }

  get cardinalityMin(): number {
    if (!!this._detail && !!(this._detail as ModelBrowserAsccpNodeDetail).ascc.cardinalityMin) {
      return (this._detail as ModelBrowserAsccpNodeDetail).ascc.cardinalityMin;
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
    if (!!this._detail && !!(this._detail as ModelBrowserAsccpNodeDetail).ascc.cardinalityMax) {
      return (this._detail as ModelBrowserAsccpNodeDetail).ascc.cardinalityMax;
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

export class ModelBrowserBccpNode extends ModelBrowserNodeImpl {

  private _bccPath: string;
  private _bccpPath: string;
  private _bdtPath: string;
  private _bccHashPath: string;
  private _bccpHashPath: string;
  private _bdtHashPath: string;

  intermediateAccNodes: CcGraphNode[];

  bccNode: CcGraphNode;
  bccpNode: CcGraphNode;
  bdtNode: CcGraphNode;

  private _cardinalityMin: number = undefined;
  private _cardinalityMax: number = undefined;

  constructor() {
    super();
    this.ccType = 'BCCP';
  }

  get bccManifestId(): number {
    return (!!this.bccNode) ? this.bccNode.manifestId : undefined;
  }

  get bccpManifestId(): number {
    return this.bccpNode.manifestId;
  }

  get dtManifestId(): number {
    return this.bdtNode.manifestId;
  }

  get type(): string {
    if (this.entityType === 'Attribute') {
      return this.ccType + '-ATTRIBUTE';
    }
    return this.ccType;
  }

  get entityType(): string {
    return (!!this.bccNode) ? this.bccNode.entityType : undefined;
  }

  get bccPath(): string {
    if (!this._bccPath) {
      if (!this.bccNode) {
        this._bccPath = this.bccpPath;
        return this._bccPath;
      }

      let arr;
      if (this.intermediateAccNodes && this.intermediateAccNodes.length > 0) {
        arr = [(this.parent as ModelBrowserAsccpNode).asccpPath, this.intermediateAccNodes.map(e => getKey(e)).join('>')];
      } else {
        arr = [(this.parent as ModelBrowserNode).path,];
      }
      arr.push('BCC-' + this.bccNode.manifestId);
      this._bccPath = arr.join('>');
    }
    return this._bccPath;
  }

  get bccHashPath(): string {
    if (!this._bccHashPath) {
      this._bccHashPath = sha256(this.bccPath);
    }
    return this._bccHashPath;
  }

  get bccpPath(): string {
    if (!this._bccpPath) {
      if (!!this.bccNode) {
        this._bccpPath = [this.bccPath, 'BCCP-' + this.bccpNode.manifestId].join('>');
      } else {
        this._bccpPath = 'BCCP-' + this.bccpNode.manifestId;
      }
    }
    return this._bccpPath;
  }

  get bccpHashPath(): string {
    if (!this._bccpHashPath) {
      this._bccpHashPath = sha256(this.bccpPath);
    }
    return this._bccpHashPath;
  }

  get bdtPath(): string {
    if (!this._bdtPath) {
      this._bdtPath = [this.bccpPath, 'DT-' + this.bdtNode.manifestId].join('>');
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
    if (!!this._detail && !!(this._detail as ModelBrowserBccpNodeDetail).bcc.cardinalityMin) {
      return (this._detail as ModelBrowserBccpNodeDetail).bcc.cardinalityMin;
    }
    if (this._cardinalityMin === undefined) {
      if (!this.bccNode) {
        return this.required ? 1 : 0;
      }
      return this.bccNode.cardinalityMin;
    }
    return this._cardinalityMin;
  }

  set cardinalityMin(cardinalityMin: number) {
    this._cardinalityMin = cardinalityMin;
  }

  get cardinalityMax(): number {
    if (!!this._detail && !!(this._detail as ModelBrowserBccpNodeDetail).bcc.cardinalityMax) {
      return (this._detail as ModelBrowserBccpNodeDetail).bcc.cardinalityMax;
    }
    if (this._cardinalityMax === undefined) {
      if (!this.bccNode) {
        return 1;
      }
      return this.bccNode.cardinalityMax;
    }
    return this._cardinalityMax;
  }

  set cardinalityMax(cardinalityMax: number) {
    this._cardinalityMax = cardinalityMax;
  }

  get ccDeprecated(): boolean {
    return this.bccpNode.deprecated || this.bdtNode.deprecated || (!!this.bccNode && this.bccNode.deprecated);
  }
}

export class ModelBrowserBdtScNode extends ModelBrowserNodeImpl {

  private _bdtScPath: string;
  private _bdtScHashPath: string;

  bccNode: CcGraphNode;
  bdtScNode: CcGraphNode;
  bdtNode: CcGraphNode;

  private _cardinalityMin: number = undefined;
  private _cardinalityMax: number = undefined;

  constructor() {
    super();
    this.ccType = 'BDT_SC';
  }

  get dtManifestId(): number {
    return this.bdtNode.manifestId;
  }

  get dtScManifestId(): number {
    return this.bdtScNode.manifestId;
  }

  get bdtScPath(): string {
    if (!this._bdtScPath) {
      this._bdtScPath = [(this.parent as ModelBrowserNode).path, 'DT_SC-' + this.bdtScNode.manifestId].join('>');
    }
    return this._bdtScPath;
  }

  get bdtScHashPath(): string {
    if (!this._bdtScHashPath) {
      this._bdtScHashPath = sha256(this.bdtScPath);
    }
    return this._bdtScHashPath;
  }

  get path(): string {
    return this.bdtScPath;
  }

  get hashPath(): string {
    return this.bdtScHashPath;
  }

  get cardinalityMin(): number {
    if (!!this._detail && !!(this._detail as ModelBrowserDtScNodeDetail).dtSc.cardinalityMin) {
      return (this._detail as ModelBrowserDtScNodeDetail).dtSc.cardinalityMin;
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
    if (!!this._detail && !!(this._detail as ModelBrowserDtScNodeDetail).dtSc.cardinalityMax) {
      return (this._detail as ModelBrowserDtScNodeDetail).dtSc.cardinalityMax;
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

export class AccDetail {

  private _node: ModelBrowserAccNode;

  accManifestId: number;
  guid: string;
  objectClassTerm: string;
  den: string;
  definition: string;
  state: string;

  constructor(node: ModelBrowserAccNode) {
    this._node = node;
  }

  get manifestId(): number {
    return this._node.accManifestId;
  }

  get path(): string {
    return this._node.accPath;
  }

  get hashPath(): string {
    return this._node.accHashPath;
  }

  get hashCode(): number {
    return ((this.manifestId) ? this.manifestId : 0) +
      ((this.guid) ? hashCode4String(this.guid) : 0) +
      ((!!this.objectClassTerm) ? hashCode4String(this.objectClassTerm) : 0) +
      ((!!this.definition) ? hashCode4String(this.definition) : 0);
  }

}

export class AsccDetail {

  private _node: ModelBrowserAsccpNode;

  asccManifestId: number;
  guid: string;
  den: string;
  definition: string;
  cardinalityMin: number;
  cardinalityMax: number;
  deprecated: boolean;

  constructor(node: ModelBrowserAsccpNode) {
    this._node = node;
  }

  get manifestId(): number {
    return this._node.asccManifestId;
  }

  get path(): string {
    return this._node.asccPath;
  }

  get hashPath(): string {
    return this._node.asccHashPath;
  }

  get toAsccpPath(): string {
    return this._node.asccpPath;
  }

  get toAsccpHashPath(): string {
    return this._node.asccpHashPath;
  }

  get hashCode(): number {
    return ((this.manifestId) ? this.manifestId : 0) +
      ((this.guid) ? hashCode4String(this.guid) : 0) +
      ((!!this.definition) ? hashCode4String(this.definition) : 0) +
      ((this.cardinalityMin) ? this.cardinalityMin : 0) +
      ((this.cardinalityMax) ? this.cardinalityMax : 0);
  }

}

export class AsccpDetail {

  private _node: ModelBrowserAccNode | ModelBrowserAsccpNode;

  asccpManifestId: number;
  asccManifestId: number;
  libraryName: string;
  releaseNum: string;
  owner: string;
  guid: string;
  propertyTerm: string;
  den: string;
  definition: string;
  state: string;
  nillable: boolean;
  deprecated: boolean;

  constructor(node: ModelBrowserAccNode | ModelBrowserAsccpNode) {
    this._node = node;
  }

  get manifestId(): number {
    return this._node.asccpManifestId;
  }

  get path(): string {
    return this._node.asccpPath;
  }

  get hashPath(): string {
    return this._node.asccpHashPath;
  }

  get roleOfAccPath(): string {
    return this._node.accPath;
  }

  get roleOfAccHashPath(): string {
    return this._node.accHashPath;
  }

  get hashCode(): number {
    return ((this.manifestId) ? this.manifestId : 0) +
      ((this.guid) ? hashCode4String(this.guid) : 0) +
      ((this.propertyTerm) ? hashCode4String(this.propertyTerm) : 0) +
      ((!!this.definition) ? hashCode4String(this.definition) : 0);
  }

}

export class BccDetail {

  private _node: ModelBrowserBccpNode;

  bccManifestId: number;
  guid: string;
  den: string;
  definition: string;
  nillable: boolean;
  deprecated: boolean;
  cardinalityMin: number;
  cardinalityMax: number;
  defaultValue: string;
  fixedValue: string;

  constructor(node: ModelBrowserBccpNode) {
    this._node = node;
  }

  get manifestId(): number {
    return (!!this._node.bccNode) ? this._node.bccNode.manifestId : undefined;
  }

  get path(): string {
    return this._node.bccPath;
  }

  get hashPath(): string {
    return this._node.bccHashPath;
  }

  get fromAccPath(): string {
    const parent = this._node.parent as ModelBrowserAsccpNode;
    return (!!parent) ? parent.accPath : '';
  }

  get fromAccHashPath(): string {
    const parent = this._node.parent as ModelBrowserAsccpNode;
    return (!!parent) ? parent.accHashPath : '';
  }

  get toBccpPath(): string {
    return this._node.bccpPath;
  }

  get toBccpHashPath(): string {
    return this._node.bccpHashPath;
  }

  get fixedOrDefault(): string {
    if (!!this.fixedValue) {
      return 'fixed';
    } else if (!!this.defaultValue) {
      return 'default';
    } else {
      return 'none';
    }
  }

  get hashCode(): number {
    return ((this.manifestId) ? this.manifestId : 0) +
      ((this.guid) ? hashCode4String(this.guid) : 0) +
      ((!!this.definition) ? hashCode4String(this.definition) : 0) +
      ((this.cardinalityMin) ? this.cardinalityMin : 0) +
      ((this.cardinalityMax) ? this.cardinalityMax : 0) +
      ((this.nillable) ? 1231 : 1237) +
      ((this.deprecated) ? 1231 : 1237) +
      ((!!this.defaultValue) ? hashCode4String(this.defaultValue) : 0) +
      ((!!this.fixedValue) ? hashCode4String(this.fixedValue) : 0);
  }

}

export class BccpDetail {

  private _node: ModelBrowserBccpNode;

  bccpManifestId: number;
  guid: string;
  propertyTerm: string;
  den: string;
  definition: string;
  state: string;
  nillable: boolean;
  defaultValue: string;
  fixedValue: string;

  constructor(node: ModelBrowserBccpNode) {
    this._node = node;
  }

  get manifestId(): number {
    return this._node.bccpNode.manifestId;
  }

  get path(): string {
    return this._node.bccpPath;
  }

  get hashPath(): string {
    return this._node.bccpHashPath;
  }

  get hashCode(): number {
    return ((this.manifestId) ? this.manifestId : 0) +
      ((this.guid) ? hashCode4String(this.guid) : 0) +
      ((!!this.propertyTerm) ? hashCode4String(this.propertyTerm) : 0) +
      ((!!this.definition) ? hashCode4String(this.definition) : 0);
  }

}

export class DtDetail {
  private _node: ModelBrowserBccpNode | ModelBrowserBdtScNode;

  guid: string;
  dataTypeTerm: string;
  representationTerm: string;
  definition: string;
  state: string;
  den: string;
  dtAwdPriList: DtAwdPriDetails[];

  constructor(node: ModelBrowserBccpNode | ModelBrowserBdtScNode) {
    this._node = node;
  }

  get bdtManifestId(): number {
    return this._node.bdtNode.manifestId;
  }

  get valueDomainType(): string {
    return 'Primitive';
  }

  get primitiveDtAwdPriList(): DtAwdPriDetails[] {
    return (this.dtAwdPriList || []).filter(e => !!e.xbt && !e.codeList && !e.agencyIdList);
  }

  get defaultDtAwdPri(): any {
    if (!this.primitiveDtAwdPriList.length) {
      return {};
    }
    return this.primitiveDtAwdPriList.filter(e => e.isDefault)[0];
  }

}

export class BdtScDetail {

  private _node: ModelBrowserBdtScNode;

  dtScManifestId: number;
  cardinalityMin: number;
  cardinalityMax: number;
  propertyTerm: string;
  representationTerm: string;
  definition: string;
  state: string;
  fixedValue: string;
  defaultValue: string;
  deprecated: boolean;
  dtScAwdPriList: DtScAwdPriDetails[];

  constructor(node: ModelBrowserBdtScNode) {
    this._node = node;
  }

  get manifestId(): number {
    return this._node.bdtScNode.manifestId;
  }

  get fixedOrDefault(): string {
    if (!!this.fixedValue) {
      return 'fixed';
    } else if (!!this.defaultValue) {
      return 'default';
    } else {
      return 'none';
    }
  }

  get valueDomainType(): string {
    return 'Primitive';
  }

  get primitiveDtScAwdPriList(): DtScAwdPriDetails[] {
    return (this.dtScAwdPriList || []).filter(e => !!e.xbt && !e.codeList && !e.agencyIdList);
  }

  get defaultDtScAwdPri(): any {
    if (!this.primitiveDtScAwdPriList.length) {
      return {};
    }
    return this.primitiveDtScAwdPriList.filter(e => e.isDefault)[0];
  }

  get path(): string {
    return this._node.bdtScPath;
  }

  get hashPath(): string {
    return this._node.bdtScHashPath;
  }

  get bccHashPath(): string {
    return (this._node.parent as ModelBrowserBccpNode).bccHashPath;
  }

  get hashCode(): number {
    return ((this.manifestId) ? this.manifestId : 0) +
      ((!!this.definition) ? hashCode4String(this.definition) : 0) +
      ((this.cardinalityMin) ? this.cardinalityMin : 0) +
      ((this.cardinalityMax) ? this.cardinalityMax : 0) +
      ((this.deprecated) ? 1231 : 1237) +
      ((!!this.defaultValue) ? hashCode4String(this.defaultValue) : 0) +
      ((!!this.fixedValue) ? hashCode4String(this.fixedValue) : 0);
  }

}

export abstract class ModelBrowserNodeDetail {
  $hashCode: number;
  isLoaded: boolean;

  get isChanged() {
    return this.$hashCode !== this.hashCode;
  }

  reset() {
    this.$hashCode = this.hashCode;
  }

  abstract get hashCode(): number;
}

export class ModelBrowserAccNodeDetail extends ModelBrowserNodeDetail {
  private _node: ModelBrowserNode;

  acc: AccDetail;
  asccp: AsccpDetail;

  constructor(node: ModelBrowserNode) {
    super();
    this._node = node;
    this.acc = new AccDetail(node as ModelBrowserAccNode);
    this.asccp = new AsccpDetail(node as ModelBrowserAccNode);
    this.reset();
  }

  get hashCode(): number {
    return this.asccp.hashCode + this.acc.hashCode;
  }

  updateAcc(acc: AccDetails) {
    this.acc.accManifestId = acc.accManifestId;
    this.acc.guid = acc.guid;
    this.acc.objectClassTerm = acc.objectClassTerm;
    this.acc.den = acc.den;
    if (!!acc.definition) {
      this.acc.definition = acc.definition.content;
    }
    this.acc.state = acc.state;
  }

  updateAsccp(asccp: AsccpDetails) {
    this.asccp.asccpManifestId = asccp.asccpManifestId;
    this.asccp.libraryName = asccp.library.name;
    this.asccp.releaseNum = asccp.release.releaseNum;
    this.asccp.owner = asccp.owner.loginId;
    this.asccp.guid = asccp.guid;
    this.asccp.propertyTerm = asccp.propertyTerm;
    this.asccp.den = asccp.den;
    if (!!asccp.definition) {
      this.asccp.definition = asccp.definition.content;
    }
    this.asccp.state = asccp.state;
    this.asccp.nillable = asccp.nillable;
    this.asccp.deprecated = asccp.deprecated;
  }

  reset() {
    super.reset();
    this._node.fireChangeEvent('reset', this);
  }

}

export class ModelBrowserAsccpNodeDetail extends ModelBrowserNodeDetail {
  private _node: ModelBrowserNode;

  acc: AccDetail;
  ascc: AsccDetail;
  asccp: AsccpDetail;

  constructor(node: ModelBrowserNode, obj?: any) {
    super();
    this._node = node;
    this.asccp = new AsccpDetail(node as ModelBrowserAsccpNode);
    this.acc = new AccDetail(node as ModelBrowserAsccpNode);
    this.ascc = new AsccDetail(node as ModelBrowserAsccpNode);
    this.ascc.deprecated = node.deprecated;
    this.reset();
  }

  get hashCode(): number {
    return this.ascc.hashCode + this.asccp.hashCode + this.acc.hashCode;
  }

  updateAcc(acc: AccDetails) {
    this.acc.accManifestId = acc.accManifestId;
    this.acc.guid = acc.guid;
    this.acc.objectClassTerm = acc.objectClassTerm;
    this.acc.den = acc.den;
    if (!!acc.definition) {
      this.acc.definition = acc.definition.content;
    }
    this.acc.state = acc.state;
  }

  updateAsccp(asccp: AsccpDetails) {
    this.asccp.asccpManifestId = asccp.asccpManifestId;
    this.asccp.releaseNum = asccp.release.releaseNum;
    this.asccp.owner = asccp.owner.loginId;
    this.asccp.guid = asccp.guid;
    this.asccp.propertyTerm = asccp.propertyTerm;
    this.asccp.den = asccp.den;
    if (!!asccp.definition) {
      this.asccp.definition = asccp.definition.content;
    }
    this.asccp.state = asccp.state;
    this.asccp.nillable = asccp.nillable;
    this.asccp.deprecated = asccp.deprecated;
  }

  updateAscc(ascc: AsccDetails) {
    this.ascc.asccManifestId = ascc.asccManifestId;
    this.ascc.guid = ascc.guid;
    this.ascc.den = ascc.den;
    if (!!ascc.definition) {
      this.ascc.definition = ascc.definition.content;
    }
    this.ascc.cardinalityMin = ascc.cardinality.min;
    this.ascc.cardinalityMax = ascc.cardinality.max;
    this.ascc.deprecated = ascc.deprecated;
  }

  reset() {
    super.reset();
    this._node.fireChangeEvent('reset', this);
  }
}

export class ModelBrowserBccpNodeDetail extends ModelBrowserNodeDetail {
  private _node: ModelBrowserNode;

  bcc: BccDetail;
  bccp: BccpDetail;
  dt: DtDetail;

  constructor(node: ModelBrowserNode, obj?: any) {
    super();
    this._node = node;
    this.bccp = new BccpDetail(node as ModelBrowserBccpNode);
    this.bcc = new BccDetail(node as ModelBrowserBccpNode);
    this.dt = new DtDetail(node as ModelBrowserBccpNode);
    this.bcc.deprecated = node.deprecated;
    this.reset();
  }

  get hashCode(): number {
    return this.bcc.hashCode + this.bccp.hashCode;
  }

  updateBdt(bdt: DtDetails) {
    this.dt.guid = bdt.guid;
    this.dt.dataTypeTerm = bdt.dataTypeTerm;
    this.dt.representationTerm = bdt.representationTerm;
    if (!!bdt.definition) {
      this.dt.definition = bdt.definition.content;
    }
    this.dt.state = bdt.state;
    this.dt.den = bdt.den;
    this.dt.dtAwdPriList = bdt.dtAwdPriList;
  }

  updateBccp(bccp: BccpDetails) {
    this.bccp.bccpManifestId = bccp.bccpManifestId;
    this.bccp.guid = bccp.guid;
    this.bccp.propertyTerm = bccp.propertyTerm;
    this.bccp.den = bccp.den;
    if (!!bccp.definition) {
      this.bccp.definition = bccp.definition.content;
    }
    this.bccp.state = bccp.state;
    this.bccp.nillable = bccp.nillable;
    if (!!bccp.valueConstraint) {
      this.bccp.defaultValue = bccp.valueConstraint.defaultValue;
      this.bccp.fixedValue = bccp.valueConstraint.fixedValue;
    }
  }

  updateBcc(bcc: BccDetails) {
    this.bcc.bccManifestId = bcc.bccManifestId;
    this.bcc.guid = bcc.guid;
    this.bcc.den = bcc.den;
    if (!!bcc.definition) {
      this.bcc.definition = bcc.definition.content;
    }
    this.bcc.nillable = bcc.nillable;
    this.bcc.deprecated = bcc.deprecated;
    this.bcc.cardinalityMin = bcc.cardinality.min;
    this.bcc.cardinalityMax = bcc.cardinality.max;
    if (!!bcc.valueConstraint) {
      this.bcc.defaultValue = bcc.valueConstraint.defaultValue;
      this.bcc.fixedValue = bcc.valueConstraint.fixedValue;
    }
  }

  reset() {
    super.reset();
    this._node.fireChangeEvent('reset', this);
  }
}

export class ModelBrowserDtScNodeDetail extends ModelBrowserNodeDetail {
  private _node: ModelBrowserNode;

  dtSc: BdtScDetail;
  dt: DtDetail;

  constructor(node: ModelBrowserNode, obj?: any) {
    super();
    this._node = node;
    this.dt = new DtDetail(node as ModelBrowserBdtScNode);
    this.dtSc = new BdtScDetail(node as ModelBrowserBdtScNode);
    this.dtSc.deprecated = node.deprecated;
    this.reset();
  }

  get hashCode(): number {
    return this.dtSc.hashCode;
  }

  updateBdt(dt: DtDetails) {
    this.dt.guid = dt.guid;
    this.dt.dataTypeTerm = dt.dataTypeTerm;
    this.dt.representationTerm = dt.representationTerm;
    if (!!dt.definition) {
      this.dt.definition = dt.definition.content;
    }
    this.dt.state = dt.state;
    this.dt.den = dt.den;
    this.dt.dtAwdPriList = dt.dtAwdPriList;
  }

  updateBdtSc(dtSc: DtScDetails) {
    this.dtSc.dtScManifestId = dtSc.dtScManifestId;
    this.dtSc.cardinalityMin = dtSc.cardinality.min;
    this.dtSc.cardinalityMax = dtSc.cardinality.max;
    this.dtSc.propertyTerm = dtSc.propertyTerm;
    this.dtSc.representationTerm = dtSc.representationTerm;
    if (!!dtSc.definition) {
      this.dtSc.definition = dtSc.definition.content;
    }
    this.dtSc.state = dtSc.state;
    if (!!dtSc.valueConstraint) {
      this.dtSc.fixedValue = dtSc.valueConstraint.fixedValue;
      this.dtSc.defaultValue = dtSc.valueConstraint.defaultValue;
    }
    this.dtSc.deprecated = dtSc.deprecated;
    this.dtSc.dtScAwdPriList = dtSc.dtScAwdPriList;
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

export class ModelBrowserNodeDataSource<T extends ModelBrowserNode> implements DataSource<T>, ChangeListener<T> {

  dataChange = new BehaviorSubject<T[]>([]);
  // Issue #1638: emits each time a node is expanded, so the component can lazily fetch that view
  // parent's sibling order (the view parent is known only on the client — group flattening is here).
  readonly nodeExpanded$ = new Subject<T>();
  _listeners: ChangeListener<ModelBrowserNodeDataSource<T>>[] = [];

  get data(): T[] {
    return this.dataChange.value;
  }

  set data(value: T[]) {
    value.forEach(e => e.addChangeListener(this));
    this.dataChange.next(value);
  }

  addListener(listener: ChangeListener<ModelBrowserNodeDataSource<T>>) {
    if (!!listener && this._listeners.indexOf(listener) === -1) {
      this._listeners.push(listener);
    }
  }

  init() {
    this.data = [this._database.rootNode as unknown as T,];

    // pre-expanding nodes to recognize required elements.
    let nodes = [this.data[0],];
    while (nodes.length > 0) {
      const node = nodes.shift();
      if (node.required && node.expandable && node.children.length === 0) {
        this._database.loadChildren(node);
      }
      nodes = node.children.concat(nodes) as T[];
    }
  }

  onChange(entity: T, propertyName: string, val: any) {
    if (!!this.delegatedListeners) {
      this.delegatedListeners.forEach(e => e.onChange(entity, propertyName, val));
    }
  }

  constructor(
    private _database: ModelBrowserNodeDatabase<T>,
    private ccNodeService: CcNodeService,
    private delegatedListeners?: ChangeListener<T>[]
  ) {
    _database.dataSource = this;
  }

  get database(): ModelBrowserNodeDatabase<T> {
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

    // Issue #1638: announce expansions so the component can lazily fetch this view parent's order.
    if (expand) {
      this.nodeExpanded$.next(node);
    }
  }

  /** Expands the node and every collapsed ancestor, announcing the change once (see `BieFlatNodeDataSource.expandTo`). */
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

    let children = this._database.children(node);
    let index = this.data.map(e => e.hashPath).indexOf(node.hashPath);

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

      // Too many nodes in CC tree.
      if (node.ccType === 'BCCP') {
        if (children.filter(e => !e.isChanged).length === 0) {
          node.children = [];
        }
      }
    }
    return true;
  }

  loadDetail(node: T, callbackFn?) {
    if (node.detail.isLoaded) {
      return callbackFn && callbackFn(node);
    }

    switch (node.ccType.toUpperCase()) {
      case 'ACC':
        const accNode = (node as unknown as ModelBrowserAccNode);
        forkJoin([
          this.ccNodeService.getAccDetails(accNode.accManifestId),
          this.ccNodeService.getAsccpDetails(accNode.asccpManifestId)
        ]).subscribe(([ccAcc, ccAsccp]) => {
          const detail = (node.detail as ModelBrowserAccNodeDetail);
          detail.updateAcc(ccAcc);
          detail.updateAsccp(ccAsccp);
          detail.reset();
          detail.isLoaded = true;
          return callbackFn && callbackFn(node);
        });
        break;

      case 'ASCCP':
        const asccpNode = (node as unknown as ModelBrowserAsccpNode);
        forkJoin([
          this.ccNodeService.getAccDetails(asccpNode.accManifestId),
          this.ccNodeService.getAsccDetails(asccpNode.asccManifestId),
          this.ccNodeService.getAsccpDetails(asccpNode.asccpManifestId)
        ]).subscribe(([ccAcc, ccAscc, ccAsccp]) => {
          const detail = (node.detail as ModelBrowserAsccpNodeDetail);
          detail.updateAcc(ccAcc);
          detail.updateAsccp(ccAsccp);
          detail.updateAscc(ccAscc);
          detail.reset();
          detail.isLoaded = true;
          return callbackFn && callbackFn(node);
        });
        break;

      case 'BCCP':
        const bccpNode = (node as unknown as ModelBrowserBccpNode);
        forkJoin([
          this.ccNodeService.getBccDetails(bccpNode.bccManifestId),
          this.ccNodeService.getBccpDetails(bccpNode.bccpManifestId),
          this.ccNodeService.getDtDetails(bccpNode.dtManifestId)
        ]).subscribe(([ccBcc, ccBccp, ccDt]) => {
          const detail = (node.detail as ModelBrowserBccpNodeDetail);
          detail.updateBdt(ccDt);
          detail.updateBccp(ccBccp);
          if (!!ccBcc) {
            detail.updateBcc(ccBcc);
          }
          detail.reset();
          detail.isLoaded = true;
          return callbackFn && callbackFn(node);
        });
        break;

      case 'BDT_SC':
        const dtScNode = (node as unknown as ModelBrowserBdtScNode);
        forkJoin([
          this.ccNodeService.getDtDetails(dtScNode.dtManifestId),
          this.ccNodeService.getDtScDetails(dtScNode.dtScManifestId)
        ]).subscribe(([ccBdt, ccBdtSc]) => {
          const detail = (node.detail as ModelBrowserDtScNodeDetail);
          detail.updateBdt(ccBdt);
          detail.updateBdtSc(ccBdtSc);
          detail.reset();
          detail.isLoaded = true;
          return callbackFn && callbackFn(node);
        });
        break;
    }
  }

}

export class ModelBrowserNodeDatabase<T extends ModelBrowserNode> {

  private _ccGraph: CcGraph;
  private _type: string;
  private _manifestId: number;
  // Issue #1638: instance-level sibling sort weights, keyed "<viewParentAcc>:ASCC|BCC:<child>".
  // Empty by default => children() is a stable no-op (identical to the seq_key order).
  private _viewOrderMap: Map<string, number> = new Map<string, number>();
  /** Bumped whenever the sibling order changes, which invalidates a search DAG built from the old order. */
  private _viewOrderVersion = 0;
  private _searchGraph: { version: number, root: T, marks: CcServerMarks | undefined, dag: SearchDag, builder: SearchDagBuilder } | undefined;

  dataSource: ModelBrowserNodeDataSource<T>;

  constructor(ccGraph: CcGraph, type: string, manifestId: number, viewOrderMap?: Map<string, number>) {
    this._ccGraph = ccGraph;
    this._type = type;
    this._manifestId = manifestId;
    if (viewOrderMap) {
      this._viewOrderMap = viewOrderMap;
    }
  }

  setViewOrderMap(viewOrderMap: Map<string, number>) {
    this._viewOrderMap = viewOrderMap || new Map<string, number>();
    this._viewOrderVersion++;
  }

  /**
   * Replace the stored weights for ONE view parent (Issue #1638): drop that parent's existing keys,
   * then set the given entries. Used by the lazy per-parent fetch on expand and the post-write
   * refresh — clearing first means a reset (a removed row) correctly drops back to the seq_key order.
   */
  setViewOrderForParent(viewParentAccManifestId: number, entries: BieViewOrderEntry[]) {
    this._viewOrderVersion++;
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

  children(node: T): T[] {
    if (!node.expandable) {
      return [];
    }

    // Flatten groups/choices first (structural recursion, no sorting), then apply the view order
    // ONCE at this expanded node using ITS acc as the view parent — so weights set under the
    // displayed parent match the keys used here, regardless of intervening group nesting (#1638).
    const { attributes, nodes } = this.flatten(node);
    const viewParentAccManifestId = this.viewParentAccManifestId(node);
    return this.sortByViewOrder(viewParentAccManifestId, attributes)
      .concat(this.sortByViewOrder(viewParentAccManifestId, nodes));
  }

  /**
   * Recursively flatten a node's children into the attributes-first partition WITHOUT sorting.
   * Preserves the exact pre-#1638 partitioning (attribute groups + attribute BCCs => attributes).
   */
  private flatten(node: T): { attributes: T[], nodes: T[] } {
    const nodes: T[] = [];
    const attributes: T[] = [];
    node.children.map(e => e as T).forEach(e => {
      const _node = e.self; // in case of it is WrappedBieFlatNode
      if (_node.isGroup || _node.isChoice) {
        const sub = this.flatten(e);
        const combined = sub.attributes.concat(sub.nodes);
        if ((_node as ModelBrowserAsccpNode).accNode.componentType === 'AttributeGroup') {
          attributes.push(...combined);
        } else {
          nodes.push(...combined);
        }
      } else {
        if (_node instanceof ModelBrowserBccpNode && (_node as ModelBrowserBccpNode).bccNode.entityType === 'Attribute') {
          attributes.push(e);
        } else {
          nodes.push(e);
        }
      }
    });
    return { attributes, nodes };
  }

  /** A view parent's flattened children in seq_key (default, pre-weight) order, by partition. */
  seqKeyPartitions(node: T): { attributes: T[], nodes: T[] } {
    return this.flatten(node);
  }

  /** The view-parent ACC manifest id of an expanded node (the key the children's weights are stored under). */
  viewParentAccManifestId(node: T): number | undefined {
    const self = node.self as ModelBrowserAccNode;
    return (self && self.accNode) ? self.accNode.manifestId : undefined;
  }

  /** The weight-map key for a flattened sibling under the given view parent, or undefined if not keyable. */
  private viewOrderKey(viewParentAccManifestId: number | undefined, node: T): string | undefined {
    if (viewParentAccManifestId === undefined || viewParentAccManifestId === null) {
      return undefined;
    }
    const self = node.self;
    if (self instanceof ModelBrowserAsccpNode && (self as ModelBrowserAsccpNode).asccNode) {
      return asccViewOrderKey(viewParentAccManifestId, (self as ModelBrowserAsccpNode).asccNode.manifestId);
    }
    if (self instanceof ModelBrowserBccpNode && (self as ModelBrowserBccpNode).bccNode) {
      return bccViewOrderKey(viewParentAccManifestId, (self as ModelBrowserBccpNode).bccNode.manifestId);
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

  loadChildren(node: T) {
    if (node.children.length > 0) {
      return;
    }

    let children = [];
    const nodeCcType = node.ccType;
    const _node = node.self; // in case of it is WrappedBieFlatNode
    if (nodeCcType === 'ACC' || nodeCcType === 'ASCCP') {
      children = this.getAssociations((_node as ModelBrowserAsccpNode).accNode);
      node.children = children.map((e: Association) => {
        if (e.assocNode.type === 'ASCC') {
          const asccpNode: ModelBrowserAsccpNode = this.toAsccpNode(e, _node as ModelBrowserAsccpNode);
          asccpNode.reset();
          return asccpNode;
        } else {
          const bccpNode: ModelBrowserBccpNode = this.toBccpNode(e, _node as ModelBrowserAsccpNode);
          bccpNode.reset();
          return bccpNode;
        }
      });

      node.children.map(e => e as T).forEach(e => {
        if (e.isGroup || e.isChoice) {
          this.loadChildren(e);
        }
      });
    } else if (nodeCcType === 'BCCP') {
      children = this.getChildren((_node as ModelBrowserBccpNode).bdtNode);
      node.children = children.map(e => {
        const bdtScNode = this.toBdtScNode((_node as ModelBrowserBccpNode).bccNode, e, node);
        bdtScNode.reset();
        return bdtScNode;
      }).sort((a, b) => a.name.localeCompare(b.name));
    }
  }

  getChildren(node: CcGraphNode): CcGraphNode[] {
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
        return [nodes[targets[0]],];

      case 'DT':
        return targets.map(e => nodes[e]).filter(e => e.cardinalityMax > 0);

      case 'DT_SC':
        return [];
    }
  }

  getAssociations(node: CcGraphNode, intermediates?: CcGraphNode[]): Association[] {
    if (!node || node.type !== 'ACC') {
      return [];
    }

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
      children = this.getAssociations(basedAcc, intermediates.concat(basedAcc));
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
    const type = (this._type || '').toUpperCase();
    if (type === 'BCCP') {
      return this.toRootBccpNode('BCCP-' + this._manifestId) as unknown as T;
    }

    return this.toAccNode('ASCCP-' + this._manifestId) as unknown as T;
  }

  toAccNode(key: string): ModelBrowserAccNode {
    const node = new ModelBrowserAccNode();
    node.asccpNode = this._ccGraph.graph.nodes[key];
    node.accNode = this.getChildren(node.asccpNode)[0];
    node.name = node.asccpNode.propertyTerm;
    node.level = 0;
    node.required = true;
    node.deprecated = node.asccpNode.deprecated || node.accNode.deprecated;
    node.dataSource = this.dataSource;
    return node;
  }

  toRootBccpNode(key: string): ModelBrowserBccpNode {
    const node = new ModelBrowserBccpNode();
    node.bccpNode = this._ccGraph.graph.nodes[key];
    node.bdtNode = this.getChildren(node.bccpNode)[0];
    node.name = node.bccpNode.propertyTerm;
    node.level = 0;
    node.required = true;
    node.cardinalityMin = 1;
    node.cardinalityMax = 1;
    node.deprecated = node.ccDeprecated;
    node.dataSource = this.dataSource;
    return node;
  }

  toAsccpNode(ascc: Association, parent: ModelBrowserAsccpNode) {
    const node = new ModelBrowserAsccpNode();
    node.asccNode = ascc.assocNode;
    node.required = node.asccNode.cardinalityMin > 0;
    node.asccpNode = this.getChildren(node.asccNode)[0];
    node.accNode = this.getChildren(node.asccpNode)[0];
    node.name = node.asccpNode.propertyTerm;
    if (parent.isGroup || parent.isChoice) {
      node.level = parent.level;
      node.parent = parent;
    } else {
      node.level = parent.level + 1;
      node.parent = parent;
    }
    node.intermediateAccNodes = ascc.intermediateAccNodes;
    if (parent.reused) {
      node.locked = true;
    } else {
      node.locked = parent.locked;
    }
    if (!node.isGroup) {
      node.isCycle = this.detectCycle(node);
    }

    node.deprecated = node.ccDeprecated;
    node.dataSource = this.dataSource;
    return node;
  }

  toBccpNode(bcc: Association, parent: ModelBrowserAsccpNode) {
    const node = new ModelBrowserBccpNode();
    node.bccNode = bcc.assocNode;
    node.required = node.bccNode.cardinalityMin > 0;
    node.bccpNode = this.getChildren(node.bccNode)[0];
    node.bdtNode = this.getChildren(node.bccpNode)[0];
    node.name = node.bccpNode.propertyTerm;
    if (parent.isGroup || parent.isChoice) {
      node.level = parent.level;
      node.parent = parent;
    } else {
      node.level = parent.level + 1;
      node.parent = parent;
    }
    node.intermediateAccNodes = bcc.intermediateAccNodes;
    if (parent.reused) {
      node.locked = true;
    } else {
      node.locked = parent.locked;
    }

    node.deprecated = node.ccDeprecated;
    node.dataSource = this.dataSource;
    return node;
  }

  toBdtScNode(bccNode: CcGraphNode, bdtScNode: CcGraphNode, parent: T) {
    const node = new ModelBrowserBdtScNode();
    node.bccNode = bccNode;
    node.bdtNode = this._ccGraph.graph.nodes[getKey((parent as unknown as ModelBrowserBccpNode).bdtNode)];
    node.bdtScNode = this._ccGraph.graph.nodes[getKey(bdtScNode)];
    node.required = node.bdtScNode.cardinalityMin > 0;
    node.name = node.bdtScNode.propertyTerm + ' ' + node.bdtScNode.representationTerm;
    node.level = parent.level + 1;
    node.parent = parent;
    if (parent.reused) {
      node.locked = true;
    } else {
      node.locked = parent.locked;
    }
    node.deprecated = node.bdtScNode.deprecated;
    node.dataSource = this.dataSource;
    return node;
  }

  /**
   * The tree as a `SearchDag`: one record per component (ASCCP, BCCP or supplementary component) with its children in
   * the order the tree shows them, so that a search can run on the thousands of components rather than on the
   * millions of nodes they unfold into. Built from the tree's own `children()` (one representative node per
   * component), so the names and the order are exactly the tree's; rebuilt when the sibling order changes. Undefined
   * when the tree cannot be described (a node of a type the graph does not know).
   */
  searchGraph(root: T, marks?: CcServerMarks): { dag: SearchDag, recordOf: (node: T) => number } | undefined {
    if (!this._searchGraph || this._searchGraph.version !== this._viewOrderVersion || this._searchGraph.root !== root
      || this._searchGraph.marks !== marks) {
      try {
        this._searchGraph = { version: this._viewOrderVersion, root, marks, ...this.buildSearchGraph(root, marks) };
      } catch (e) {
        this._searchGraph = undefined;
        return undefined;
      }
    }
    const builder = this._searchGraph.builder;
    return {
      dag: this._searchGraph.dag,
      recordOf: node => {
        const key = this.searchKey(node);
        return key === undefined ? -1 : (builder.indexOf(key) ?? -1);
      }
    };
  }

  private buildSearchGraph(root: T, marks?: CcServerMarks): { dag: SearchDag, builder: SearchDagBuilder } {
    const builder = new SearchDagBuilder();
    const representatives: T[] = [];
    const keyOf = (node: T): string => {
      const key = this.searchKey(node);
      if (key === undefined) {
        throw new Error('A node of an unknown type cannot be searched through its graph.');
      }
      return key;
    };
    const record = (node: T): number => {
      const { index, created } = builder.record(keyOf(node), [node.name], this.identityKey(node), browserSearchAttributes(node, marks));
      if (created) {
        representatives.push(node);
      }
      return index;
    };
    record(root);
    for (let i = 0; i < representatives.length; i++) {
      const node = representatives[i];
      builder.setChildren(builder.indexOf(keyOf(node)), this.children(node).map(child => record(child)));
    }
    return { dag: builder.build(), builder };
  }

  /** What makes two tree nodes the same component: they show the same thing and so have the same name and children. */
  private searchKey(node: T): string | undefined {
    const identity = this.identityKey(node);
    return identity === undefined ? undefined : identity + cardinalityKey(browserCardinality(node)) + associationIdKey(browserAssociation(node));
  }

  /** The component a node shows, which is what the rule "a component is not expanded below itself" goes by. */
  private identityKey(node: T): string | undefined {
    const self = node.self;
    if (self instanceof ModelBrowserAccNode) {
      return 'ASCCP-' + self.asccpNode.manifestId;
    }
    if (self instanceof ModelBrowserBccpNode) {
      return 'BCCP-' + self.bccpNode.manifestId + (self.entityType === 'Attribute' ? '#attribute' : '');
    }
    if (self instanceof ModelBrowserBdtScNode) {
      return 'SC-' + self.bdtScNode.manifestId;
    }
    return undefined;
  }

  detectCycle(node: ModelBrowserAsccpNode): boolean {
    const asccpManifestId = node.asccpNode.manifestId;
    let cur = node.parent;
    while (cur) {
      if ((cur as ModelBrowserAccNode).asccpNode.manifestId === asccpManifestId) {
        return true;
      }
      cur = cur.parent as ModelBrowserNode;
    }
    return false;
  }
}

export class ModelBrowserNodeDataSourceSearcher<T extends ModelBrowserNode>
  extends TreeNodeSearcher<T, ModelBrowserNodeDataSource<T>>
  implements ChangeListener<ModelBrowserNodeDataSource<T>> {

  /** What the backend said about the server predicates of the latest search. */
  private serverMarks: CcServerMarks | undefined;
  private readonly serverNames: ReadonlySet<string>;

  /** @param serverSearch asks the backend about the definitions of the components; without it they cannot be searched */
  constructor(dataSource: ModelBrowserNodeDataSource<T>,
              private database: ModelBrowserNodeDatabase<T>,
              private serverSearch?: CcServerSearch) {
    super(dataSource);
    (this as { searchAttributes: SearchAttribute[] }).searchAttributes = serverSearch ?
      MODEL_BROWSER_SEARCH_ATTRIBUTES : MODEL_BROWSER_SEARCH_ATTRIBUTES.filter(a => a.source !== 'server');
    this.serverNames = serverSearch ?
      new Set(MODEL_BROWSER_SEARCH_ATTRIBUTES.filter(a => a.source === 'server').map(a => a.name.toLowerCase())) : new Set();
    dataSource.addListener(this);
  }

  protected override serverAttributes(): ReadonlySet<string> {
    return this.serverNames;
  }

  protected override async resolveServerPredicates(predicates: ServerPredicate[], caseSensitive: boolean): Promise<void> {
    const self = this.dataSource.data[0]?.self;
    const root: CcSearchRoot | undefined = self instanceof ModelBrowserBccpNode ?
      { type: 'BCCP', manifestId: self.bccpNode.manifestId }
      : self instanceof ModelBrowserAccNode ? { type: 'ASCCP', manifestId: self.asccpNode.manifestId } : undefined;
    if (!root) {
      throw new Error('The tree has no root to search in.');
    }
    const response = await this.serverSearch(root, predicates, caseSensitive);
    this.serverMarks = new CcServerMarks(predicates, response, caseSensitive);
  }

  protected override clearServerPredicates() {
    this.serverMarks = undefined;
  }

  protected override graphAdapter(): TreeGraphAdapter<T> {
    return describeTree<T, NonNullable<ReturnType<ModelBrowserNodeDatabase<T>['searchGraph']>>>({
      graph: () => this.database.searchGraph(this.dataSource.data[0], this.serverMarks),
      namesOf: node => node.isGroup || node.isChoice ? undefined : [node.name],
      attributesOf: node => browserSearchAttributes(node, this.serverMarks),
      childrenOf: node => this.database.children(node)
    });
  }

  onChange(entity: ModelBrowserNodeDataSource<T>, propertyName: string, val: any) {
  }

}


/** The model browser shows core components the way a BIE is shown, so a node searches as the BIE node it stands for. */
const BIE_TYPE_OF_CC_TYPE: Record<string, string> = { ACC: 'ABIE', ASCCP: 'ASBIEP', BCCP: 'BBIEP', BDT_SC: 'BBIE_SC' };

/** What a search predicate can ask about a node of the model browser. */
function browserSearchAttributes(node: ModelBrowserNode, marks?: CcServerMarks): Record<string, AttrValue> {
  const self = node.self;
  const component = self instanceof ModelBrowserBccpNode ? self.bccpNode : self instanceof ModelBrowserBdtScNode ? self.bdtScNode
    : self instanceof ModelBrowserAsccpNode ? self.asccpNode : self instanceof ModelBrowserAccNode ? self.accNode : undefined;
  const association = browserAssociation(node);
  return {
    ...componentSearchAttributes(BIE_TYPE_OF_CC_TYPE[node.ccType] ?? node.ccType, node.name, component, association,
      browserCardinality(node)),
    // deprecated is what the tree shows: the component, the association that ties it to its parent, or (BCCP) its data type
    deprecated: !!node.deprecated,
    // the definitions are held by the backend: what it answered for the node's components
    ...marks?.flagsOf(browserPlace(node))
  };
}

/** What the backend is asked about for a node: the components its definitions are those of. */
function browserPlace(node: ModelBrowserNode): CcPlace {
  const self = node.self;
  const association = browserAssociation(node);
  const associationKey: CcKey | undefined = association ?
    { type: self instanceof ModelBrowserBccpNode ? 'bcc' : 'ascc', manifestId: association.manifestId } : undefined;
  const component: CcKey | undefined = self instanceof ModelBrowserBccpNode ? { type: 'bccp', manifestId: self.bccpNode.manifestId }
    : self instanceof ModelBrowserBdtScNode ? { type: 'dtSc', manifestId: self.bdtScNode.manifestId }
      : self instanceof ModelBrowserAsccpNode ? { type: 'asccp', manifestId: self.asccpNode.manifestId }
        : self instanceof ModelBrowserAccNode ? { type: 'acc', manifestId: self.accNode.manifestId } : undefined;
  return {
    own: associationKey ?? component,
    association: associationKey,
    component: self instanceof ModelBrowserAsccpNode || self instanceof ModelBrowserBccpNode ? component : undefined,
    type: self instanceof ModelBrowserBccpNode ? { type: 'dt', manifestId: self.bdtNode.manifestId } : undefined
  };
}

/** The ASCC or BCC that ties a node to its parent (the other types have none). */
function browserAssociation(node: ModelBrowserNode): CcGraphNode | undefined {
  const self = node.self;
  return self instanceof ModelBrowserBccpNode ? self.bccNode : self instanceof ModelBrowserAsccpNode ? self.asccNode : undefined;
}

/** The cardinality of the ASCC, BCC or DT_SC that ties a node to its parent (the other types have none). */
function browserCardinality(node: ModelBrowserNode): NodeCardinality | undefined {
  const self = node.self;
  const edge = self instanceof ModelBrowserBccpNode ? self.bccNode : self instanceof ModelBrowserBdtScNode ? self.bdtScNode
    : self instanceof ModelBrowserAsccpNode ? self.asccNode : undefined;
  return edge ? { min: edge.cardinalityMin, max: edge.cardinalityMax } : undefined;
}
