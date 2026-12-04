import { PageRequest } from '../../../basis/basis';
import { ParamMap } from '@angular/router';
import { HttpParams } from '@angular/common/http';
import { ReleaseSummary } from '../../../release-management/domain/release';
import { base64Decode, base64Encode, hashCode4Array } from '../../../common/utility';
import { ScoreUser } from '../../../authentication/domain/auth';
import { BusinessContext } from '../../../context-management/business-context/domain/business-context';
import { ChangeListener } from '../../domain/bie-flat-tree';
import { LibrarySummary } from '../../../library-management/domain/library';

export class OasDocListRequest {
  filters: {
    title: string;
    description: string;
  };
  access: string;
  updaterUsernameList: string[] = [];
  updatedDate: {
    start: Date,
    end: Date,
  };
  page: PageRequest = new PageRequest();

  constructor(paramMap?: ParamMap, defaultPageRequest?: PageRequest) {
    const q = (paramMap) ? paramMap.get('q') : undefined;
    const params = (q) ? new HttpParams({ fromString: base64Decode(q) }) : new HttpParams();

    this.page.sortActives = (params.get('sortActives')) ? Array.from(params.get('sortActives').split(',')) : undefined;
    if (!this.page.sortActives) {
      this.page.sortActives = (defaultPageRequest) ? defaultPageRequest.sortActives : [];
    }
    this.page.sortDirections = (params.get('sortDirections')) ? Array.from(params.get('sortDirections').split(',')) : undefined;
    if (!this.page.sortDirections) {
      this.page.sortDirections = (defaultPageRequest) ? defaultPageRequest.sortDirections : [];
    }
    if (params.get('pageIndex')) {
      this.page.pageIndex = Number(params.get('pageIndex'));
    } else {
      this.page.pageIndex = (defaultPageRequest) ? defaultPageRequest.pageIndex : 0;
    }
    if (params.get('pageSize')) {
      this.page.pageSize = Number(params.get('pageSize'));
    } else {
      this.page.pageSize = (defaultPageRequest) ? defaultPageRequest.pageSize : 0;
    }

    this.access = params.get('access') || '';
    this.updaterUsernameList = (params.get('updaterUsernameList')) ? Array.from(params.get('updaterUsernameList').split(',')) : [];
    this.updatedDate = {
      start: (params.get('updatedDateStart')) ? new Date(params.get('updatedDateStart')) : null,
      end: (params.get('updatedDateEnd')) ? new Date(params.get('updatedDateEnd')) : null
    };

    this.filters = {
      title: params.get('title') || '',
      description: params.get('description') || '',
    };
  }

  toParams(): HttpParams {
    let params = new HttpParams()
      .set('sortActives', this.page.sortActives.join(','))
      .set('sortDirections', this.page.sortDirections.join(','))
      .set('pageIndex', '' + this.page.pageIndex)
      .set('pageSize', '' + this.page.pageSize);

    if (this.access && this.access.length > 0) {
      params = params.set('access', '' + this.access);
    }
    if (this.updaterUsernameList && this.updaterUsernameList.length > 0) {
      params = params.set('updaterUsernameList', this.updaterUsernameList.join(','));
    }
    if (this.updatedDate.start) {
      params = params.set('updateStart', '' + this.updatedDate.start.getTime());
    }
    if (this.updatedDate.end) {
      params = params.set('updateEnd', '' + this.updatedDate.end.getTime());
    }
    if (this.filters.title && this.filters.title.length > 0) {
      params = params.set('title', '' + this.filters.title);
    }
    if (this.filters.description) {
      params = params.set('description', '' + this.filters.description);
    }
    return params;
  }

  toQuery(): string {
    const params = this.toParams();
    const str = base64Encode(params.toString());
    return (str) ? 'q=' + str : undefined;
  }
}

// Issue #1729: one entry of an OAuth Flow Object's scopes map (name -> description).
export class OasOAuthScope {
  oasOAuthScopeId?: number;
  guid?: string;
  scopeName: string;
  description?: string;
}

// Issue #1729: one OAuth Flow Object for an oauth2 scheme (a scheme may declare several flows).
export class OasOAuthFlow {
  oasOAuthFlowId?: number;
  guid?: string;
  flowType: string;             // implicit | password | clientCredentials | authorizationCode | deviceAuthorization
  authorizationUrl?: string;    // required for implicit & authorizationCode
  tokenUrl?: string;            // required for password, clientCredentials, authorizationCode, deviceAuthorization
  refreshUrl?: string;          // optional
  deviceAuthorizationUrl?: string; // required for deviceAuthorization (OpenAPI 3.2+)
  scopes?: OasOAuthScope[];
}

// Issue #1729: one named OpenAPI Security Scheme. A document can configure several (the OpenAPI
// components.securitySchemes is a map). An empty list keeps the legacy default OAuth2 scheme.
export class OasSecurityScheme {
  oasSecuritySchemeId?: number;
  guid?: string;
  schemeName?: string;       // the components.securitySchemes map key (unique within the document)
  type: string;              // 'apiKey' | 'http' | 'oauth2' | 'openIdConnect'
  description?: string;
  apiKeyName?: string;       // required when type === 'apiKey'
  apiKeyIn?: string;         // 'header' | 'query' | 'cookie'
  httpScheme?: string;       // 'bearer' | 'basic'
  bearerFormat?: string;     // optional, only for httpScheme === 'bearer'
  openIdConnectUrl?: string; // required when type === 'openIdConnect'
  flows?: OasOAuthFlow[];    // the OAuth Flows Object, when type === 'oauth2'
}

export class OasSecurityRequirementScheme {
  schemeName: string;
  scopes?: string[];
}

export class OasSecurityRequirement {
  anonymous?: boolean;
  schemes?: OasSecurityRequirementScheme[];
}

// Issue #1760: the OpenAPI Document exposes and stores only the minor family (3.0 / 3.1); the backend
// pins the canonical patch (3.0.4 / 3.1.2) when generating. Fold any stored value — including legacy
// patch values such as 3.0.3 / 3.1.1 — to its minor family, for display and for matching the version
// selector's options. Values that are already minor (or empty/blank) pass through unchanged.
export function toMinorOpenApiVersion(version: string): string {
  if (!version) {
    return version;
  }
  const parts = version.trim().split('.');
  return (parts.length >= 2) ? parts[0] + '.' + parts[1] : version.trim();
}

// Issue #1791: an HTTP header of the document, generated either as a request parameter (in: header) or as a header of
// every response of the operation: the two are separate entries, each with its own description, schema, example and
// required. An operation of its own can be given (oasOperationId); without one it applies to the whole document.
// A Schema Object: a JSON object. (OpenAPI 3.0 also allows a Reference Object, {"$ref": "#/components/schemas/X"}, in its
// place; from 3.1 on, $ref is a keyword of the Schema Object.)
export type OasHttpHeaderDirection = 'REQUEST' | 'RESPONSE';

// The location of a request parameter: the `in` of the Parameter Object.
export type OasParameterLocation = 'query' | 'header' | 'path' | 'cookie';

export type OasSchemaObject = { [keyword: string]: any };

export interface OasDocHttpHeader {
  oasOperationId?: number;
  name: string;
  description?: string;
  schema: OasSchemaObject;
  example?: any; // the example of the Parameter / Header Object (not of its schema): any JSON value
  direction: OasHttpHeaderDirection;
  in?: OasParameterLocation; // of a request parameter only; a response header is always in a header
  required: boolean;
  // How the value is serialized: with a schema and a style (undefined = the default of the specification), or with
  // `content`, a Media Type Object of this media type (then there is no style).
  style?: string;
  explode?: boolean;
  allowReserved?: boolean; // a query parameter only
  contentMediaType?: string;
}

export class OasDoc {
  oasDocId: number;
  guid: string;
  libraryId: number;
  releaseId: number;
  workingRelease: boolean;
  openAPIVersion: string;
  title: string;
  description: string;
  termsOfService: string;
  version: string;
  contactName: string;
  contactUrl: string;
  contactEmail: string;
  licenseName: string;
  licenseUrl: string;
  // Issue #1729: the document's Security Schemes (empty = default OAuth2).
  securitySchemes: OasSecurityScheme[];
  securityRequirements: OasSecurityRequirement[];
  // Issue #1791: the HTTP headers of the document.
  httpHeaders: OasDocHttpHeader[];
  access: string;
  ownerUserId: string;
  lastUpdateTimestamp: Date;
  creationTimestamp: Date;
  createdBy: ScoreUser;
  lastUpdatedBy: ScoreUser;
  bieList: BieForOasDoc[];
}

export interface SimpleOasDoc {
  oasDocId: number;
  guid: string;
  openAPIVersion: string;
  title: string;
  description: string;
  version: string;
  licenseName: string;
  ownerUserId: string;
}

export class BieForOasDocListRequest {
  library: LibrarySummary = new LibrarySummary();
  release: ReleaseSummary;
  filters: {
    propertyTerm: string;
    businessContext: string;
    version: string;
    remark: string;
    asccpManifestId: number;
    den: string;
  };
  excludePropertyTerms: string[] = [];
  excludeTopLevelAsbiepIds: number[] = [];
  access: string;
  states: string[] = [];
  types: string[] = [];
  ownerLoginIdList: string[] = [];
  updaterUsernameList: string[] = [];
  updatedDate: {
    start: Date,
    end: Date,
  };
  updaterLoginIdList: string[] = [];
  page: PageRequest = new PageRequest();
  ownedByDeveloper: boolean = undefined;

  constructor(paramMap?: ParamMap, defaultPageRequest?: PageRequest) {
    const q = (paramMap) ? paramMap.get('q') : undefined;
    const params = (q) ? new HttpParams({ fromString: base64Decode(q) }) : new HttpParams();

    this.page.sortActives = (params.get('sortActives')) ? Array.from(params.get('sortActives').split(',')) : undefined;
    if (!this.page.sortActives) {
      this.page.sortActives = (defaultPageRequest) ? defaultPageRequest.sortActives : [];
    }
    this.page.sortDirections = (params.get('sortDirections')) ? Array.from(params.get('sortDirections').split(',')) : undefined;
    if (!this.page.sortDirections) {
      this.page.sortDirections = (defaultPageRequest) ? defaultPageRequest.sortDirections : [];
    }
    if (params.get('pageIndex')) {
      this.page.pageIndex = Number(params.get('pageIndex'));
    } else {
      this.page.pageIndex = (defaultPageRequest) ? defaultPageRequest.pageIndex : 0;
    }
    if (params.get('pageSize')) {
      this.page.pageSize = Number(params.get('pageSize'));
    } else {
      this.page.pageSize = (defaultPageRequest) ? defaultPageRequest.pageSize : 0;
    }
    this.release = new ReleaseSummary();
    this.release.releaseId = Number(params.get('releaseId') || 0);
    this.excludePropertyTerms = (params.get('excludePropertyTerms')) ? Array.from(params.get('excludePropertyTerms').split(',')) : [];
    this.excludeTopLevelAsbiepIds = (params.get('excludeTopLevelAsbiepIds')) ? Array.from(params.get('excludeTopLevelAsbiepIds').split(',').map(e => Number(e))) : [];
    this.access = params.get('access') || '';
    this.states = (params.get('states')) ? Array.from(params.get('states').split(',')) : [];
    this.types = (params.get('types')) ? Array.from(params.get('types').split(',')) : [];
    this.ownerLoginIdList = (params.get('ownerLoginIdList')) ? Array.from(params.get('ownerLoginIdList').split(',')) : [];
    this.updaterLoginIdList = (params.get('updaterLoginIdList')) ? Array.from(params.get('updaterLoginIdList').split(',')) : [];
    this.updaterUsernameList = (params.get('updaterUsernameList')) ? Array.from(params.get('updaterUsernameList').split(',')) : [];
    this.updatedDate = {
      start: (params.get('updatedDateStart')) ? new Date(params.get('updatedDateStart')) : null,
      end: (params.get('updatedDateEnd')) ? new Date(params.get('updatedDateEnd')) : null
    };
    this.filters = {
      propertyTerm: params.get('propertyTerm') || '',
      businessContext: params.get('businessContext') || '',
      version: params.get('version') || '',
      remark: params.get('remark') || '',
      asccpManifestId: Number(params.get('asccpManifestId')) || 0,
      den: params.get('den') || ''
    };
  }

  toQuery(extras?): string {
    let params = new HttpParams()
      .set('sortActives', this.page.sortActives.join(','))
      .set('sortDirections', this.page.sortDirections.join(','))
      .set('pageIndex', '' + this.page.pageIndex)
      .set('pageSize', '' + this.page.pageSize);

    if (this.release) {
      params = params.set('releaseId', this.release.releaseId.toString());
    }
    if (this.excludePropertyTerms && this.excludePropertyTerms.length > 0) {
      params = params.set('excludePropertyTerms', this.excludePropertyTerms.join(','));
    }
    if (this.excludeTopLevelAsbiepIds && this.excludeTopLevelAsbiepIds.length > 0) {
      params = params.set('excludeTopLevelAsbiepIds', this.excludeTopLevelAsbiepIds.join(','));
    }
    if (this.states && this.states.length > 0) {
      params = params.set('states', this.states.join(','));
    }
    if (this.types && this.types.length > 0) {
      params = params.set('types', this.types.join(','));
    }
    if (this.access && this.access.length > 0) {
      params = params.set('access', this.access);
    }
    if (this.ownerLoginIdList && this.ownerLoginIdList.length > 0) {
      params = params.set('ownerLoginIdList', this.ownerLoginIdList.join(','));
    }
    if (this.updaterLoginIdList && this.updaterLoginIdList.length > 0) {
      params = params.set('updaterLoginIdList', this.updaterLoginIdList.join(','));
    }
    if (this.updatedDate.start) {
      params = params.set('updatedDateStart', '' + this.updatedDate.start.toUTCString());
    }
    if (this.updatedDate.end) {
      params = params.set('updatedDateEnd', '' + this.updatedDate.end.toUTCString());
    }
    if (this.filters.propertyTerm && this.filters.propertyTerm.length > 0) {
      params = params.set('propertyTerm', '' + this.filters.propertyTerm);
    }
    if (this.filters.businessContext && this.filters.businessContext.length > 0) {
      params = params.set('businessContext', '' + this.filters.businessContext);
    }
    if (this.filters.version && this.filters.version.length > 0) {
      params = params.set('version', '' + this.filters.version);
    }
    if (this.filters.remark && this.filters.remark.length > 0) {
      params = params.set('remark', '' + this.filters.remark);
    }
    if (this.filters.asccpManifestId) {
      params = params.set('asccpManifestId', this.filters.asccpManifestId.toString());
    }
    if (this.filters.den && this.filters.den.length > 0) {
      params = params.set('den', '' + this.filters.den);
    }
    if (extras) {
      Object.keys(extras).forEach(key => {
        params = params.set(key.toString(), extras[key]);
      });
    }
    const str = base64Encode(params.toString());
    return (str) ? 'q=' + str : undefined;
  }
}

export class BieForOasDoc {
  oasDocId: number;
  // Issue #1519: title + version of the owning OpenAPI Document, used to label each binding in the BIE-root
  // panel (the version disambiguates documents that share a title).
  oasDocTitle: string;
  oasDocVersion: string;
  // Issue #1610: the owning OpenAPI Document's OpenAPI spec version (3.0.x / 3.1.x). Read-only on the
  // BIE-root panel, which uses it to warn that a DELETE Request body is ignored when the document targets
  // OpenAPI 3.0.x; the version is changed on the OpenAPI Document screen, not here.
  openAPIVersion: string;
  topLevelAsbiepId: number;
  oasResourceId: number;
  oasOperationId: number;
  den: string;
  propertyTerm: string;
  displayName: string;
  remark: string;
  guid: string;
  bizCtxId: number;
  bizCtxName: string;
  access: string;
  // Issue #1347: the release of this connected BIE. The OpenAPI Document has no release of its own, so
  // the ConfirmMessage picker is locked to this (all connected BIEs of a document share one release).
  releaseId: number;
  releaseNum: string;
  owner: string;
  version: string;
  status: string;
  state: string;
  businessContext: string;
  httpStatusCode: number;
  // Issue #1347: per-operation error-response body type (PROBLEM_DETAILS | CONFIRM_MESSAGE | NONE) and,
  // for CONFIRM_MESSAGE, the picked ConfirmMessage BIE (id + DEN for display).
  errorResponseBodyType: string;
  confirmMessageTopLevelAsbiepId: number;
  confirmMessageDen: string;
  lastUpdateTimestamp: Date;
  createdBy: ScoreUser;
  lastUpdatedBy: ScoreUser;
  businessContexts: BusinessContext[] = [];
  // Issue #1791: the HTTP headers of the operation of this row. They are the objects of OasDoc.httpHeaders (see
  // linkHeadersToRows), so they are not a part of the change tracking or of json: the document is what is saved.
  httpHeaders: OasDocHttpHeader[] = [];
  private _resourceName: string;
  private _operationId: string;
  private _tagName: string;
  private _verb: string;
  private _arrayIndicator: boolean;
  private _suppressRootIndicator: boolean;
  private _messageBody: string;
  private _securityOverridden: boolean;
  private _securityRequirements: OasSecurityRequirement[];
  private $hashCode: number;
  listeners: ChangeListener<BieForOasDoc>[] = [];

  constructor(obj?: BieForOasDoc) {
    this.oasDocId = obj && obj.oasDocId || 0;
    this.oasDocTitle = obj && obj.oasDocTitle || '';
    this.oasDocVersion = obj && obj.oasDocVersion || '';
    this.openAPIVersion = obj && obj.openAPIVersion || '';
    this.topLevelAsbiepId = obj && obj.topLevelAsbiepId || 0;
    this.den = obj && obj.den || '';
    this.propertyTerm = obj && obj.propertyTerm || '';
    this.displayName = obj && obj.displayName || '';
    this.remark = obj && obj.remark || '';
    this.guid = obj && obj.guid || '';
    this.bizCtxId = obj && obj.bizCtxId || 0;
    this.bizCtxName = obj && obj.bizCtxName || '';
    this.access = obj && obj.access || '';
    this.releaseId = obj && obj.releaseId || 0;
    this.releaseNum = obj && obj.releaseNum || '';
    this.owner = obj && obj.owner || '';
    this.version = obj && obj.version || '';
    this.status = obj && obj.status || '';
    this.state = obj && obj.state || '';
    this.businessContext = obj && obj.businessContext || '';
    this.httpStatusCode = obj && obj.httpStatusCode || undefined;
    this.errorResponseBodyType = obj && obj.errorResponseBodyType || 'NONE';
    this.confirmMessageTopLevelAsbiepId = obj && obj.confirmMessageTopLevelAsbiepId || undefined;
    this.confirmMessageDen = obj && obj.confirmMessageDen || '';
    this.verb = obj && obj.verb || '';
    this.arrayIndicator = obj && obj.arrayIndicator || false;
    this.suppressRootIndicator = obj && obj.suppressRootIndicator || false;
    this.messageBody = obj && obj.messageBody || '';
    this.securityOverridden = obj && obj.securityOverridden || false;
    this.securityRequirements = obj && obj.securityRequirements || [];
    this.resourceName = obj && obj.resourceName || '';
    this.operationId = obj && obj.operationId || '';
    this.tagName = obj && obj.tagName || '';
    this.oasOperationId = obj && obj.oasOperationId || 0;
    this.oasResourceId = obj && obj.oasResourceId || 0;
    this.clientKey = obj && obj.clientKey || undefined;
    this.lastUpdateTimestamp = obj && obj.lastUpdateTimestamp || undefined;
    this.createdBy = obj && obj.createdBy || undefined;
    this.lastUpdatedBy = obj && obj.lastUpdatedBy || undefined;
    this.businessContexts = obj && obj.businessContexts || [];
    this.httpHeaders = obj && obj.httpHeaders || [];
  }

  /**
   * What the user changed of the operation since the server last answered, that the server makes the Operation ID and the
   * Resource Name of: the verb and the array indicator. The page does not make them: it says what the user did.
   */
  touched: string[] = [];

  /**
   * What the page calls a row that the user added and has not saved (it has no id yet), or `undefined` for a row of the document.
   * The server answers by it, and says what is wrong with the row by it.
   */
  clientKey: string | undefined;
  /** The summary and the description of an operation without a BIE that the user added. */
  summary: string;
  description: string;

  get isNew(): boolean {
    return !!this.clientKey;
  }

  /** The operation of the row that the page says it is, whether it is saved or not. */
  get rowId(): string {
    return this.clientKey ?? '' + this.oasOperationId;
  }

  /**
   * What the server is told of a row that the user added. A name that the user did not give (the Resource Name and the Operation ID
   * of a BIE) is the server's to make: it is not said, so that it is made again when the verb or the array indicator is changed.
   */
  get additionJson(): any {
    return {
      clientKey: this.clientKey,
      topLevelAsbiepId: this.topLevelAsbiepId || null,
      propertyTerm: this.propertyTerm,
      verb: this.verb,
      messageBody: this.messageBody,
      arrayIndicator: this.arrayIndicator,
      suppressRootIndicator: this.suppressRootIndicator,
      resourceName: this.touched.includes('resourceName') ? this.resourceName : undefined,
      operationId: this.touched.includes('operationId') ? this.operationId : undefined,
      tagName: this.tagName,
      httpStatusCode: this.httpStatusCode,
      summary: this.summary,
      description: this.description
    };
  }

  touch(field: 'verb' | 'arrayIndicator' | 'operationId' | 'resourceName'): void {
    if (!this.touched.includes(field)) {
      this.touched.push(field);
    }
  }

  get json(): any {
    return {
      touched: this.touched,
      propertyTerm: this.propertyTerm,
      oasDocId: this.oasDocId,
      topLevelAsbiepId: this.topLevelAsbiepId,
      oasResourceId: this.oasResourceId,
      oasOperationId: this.oasOperationId,
      resourceName: this.resourceName,
      operationId: this.operationId,
      verb: this.verb,
      arrayIndicator: this.arrayIndicator,
      suppressRootIndicator: this.suppressRootIndicator,
      messageBody: this.messageBody,
      tagName: this.tagName,
      httpStatusCode: this.httpStatusCode,
      securityOverridden: this.securityOverridden,
      securityRequirements: this.securityRequirements,
      errorResponseBodyType: this.errorResponseBodyType,
      confirmMessageTopLevelAsbiepId: this.confirmMessageTopLevelAsbiepId
    };
  }

  get resourceName(): string {
    return this._resourceName;
  }

  set resourceName(value: string) {
    this._resourceName = value;
    this.listeners.forEach(e => e.onChange(this, 'resourceName', value));
  }

  get operationId(): string {
    return this._operationId;
  }

  set operationId(value: string) {
    this._operationId = value;
    this.listeners.forEach(e => e.onChange(this, 'operationId', value));
  }

  get tagName(): string {
    return this._tagName;
  }

  set tagName(value: string) {
    this._tagName = value;
  }

  get verb(): string {
    return this._verb;
  }

  set verb(value: string) {
    this._verb = value;
  }

  get arrayIndicator(): boolean {
    return this._arrayIndicator;
  }

  set arrayIndicator(arrayIndicator: boolean) {
    this._arrayIndicator = arrayIndicator;
  }

  get suppressRootIndicator(): boolean {
    return this._suppressRootIndicator;
  }

  set suppressRootIndicator(arrayIndicator: boolean) {
    this._suppressRootIndicator = arrayIndicator;
  }

  get messageBody(): string {
    return this._messageBody;
  }

  set messageBody(messageBody: string) {
    this._messageBody = messageBody;
  }

  get securityOverridden(): boolean {
    return this._securityOverridden;
  }

  set securityOverridden(securityOverridden: boolean) {
    this._securityOverridden = securityOverridden;
  }

  get securityRequirements(): OasSecurityRequirement[] {
    return this._securityRequirements;
  }

  set securityRequirements(securityRequirements: OasSecurityRequirement[]) {
    this._securityRequirements = securityRequirements || [];
  }

  get hashCode(): number {
    return hashCode4Array([this.oasDocId, this.topLevelAsbiepId, this.oasResourceId, this.oasOperationId,
      this.verb, this.messageBody, this.resourceName, this.operationId, this.tagName,
      this.arrayIndicator, this.suppressRootIndicator, this.securityOverridden,
      JSON.stringify(this.securityRequirements || []),
      this.errorResponseBodyType, this.confirmMessageTopLevelAsbiepId]);
  }

  reset(): void {
    this.$hashCode = this.hashCode;
  }

  get isChanged(): boolean {
    return this.isNew || this.$hashCode !== this.hashCode;
  }
}

export class AssignBieForOasDoc {
  oasRequest: boolean;
  oasDocId: number;
  topLevelAsbiepId: number;
  propertyTerm: string;
  verb: string;
  required: boolean;
  arrayIndicator: boolean;
  suppressRootIndicator: boolean;
  messageBody: string;
  tagName: string;
  // Issue #1732: the frontend owns operationId and sends it on Add; the backend just stores it.
  operationId: string;
}

// operationId + resource-path naming (issue #1732) is the single source of truth in
// oas-operation-validation.ts (buildOperationId / recomputeOperationId / operationName /
// resourcePathLeaf / buildResourcePath / applyResourceArrayMarker) so the rule can never drift
// between the two OpenAPI editors and the two Add dialogs. Import them from there, not here.

// Issue #1730: payload to add an API operation (endpoint) that does NOT reference a BIE.
export class AddOperationForOasDoc {
  oasDocId: number;
  verb: string;
  resourceName: string;
  operationId: string;
  tagName: string;
  messageBody: string;        // 'Request' | 'Response'
  httpStatusCode: number;     // only applies when messageBody === 'Response'
  summary: string;
  description: string;
}

export class BieForOasDocUpdateRequest {
  oasDocId: number;
  bieForOasDocList: BieForOasDoc[];

  constructor() {
    this.bieForOasDocList = [];
  }

  get json(): any {
    return {
      oasDocId: this.oasDocId,
      bieForOasDocList: this.bieForOasDocList.map(e => e.json)
    };
  }
}

export class BieForOasDocDeleteRequest {
  oasDocId: number;
  bieForOasDocList: BieForOasDoc[];

  constructor() {
    this.bieForOasDocList = [];
  }

  get json(): any {
    return {
      oasDocId: this.oasDocId,
      bieForOasDocList: this.bieForOasDocList.map(e => e.json)
    };
  }
}

export class ReusedBIEViolationCheck {
  errorMessages: string[];
}

export class OasTag {
  oasTagId: number;
  guid: string;
  name: string;
  lastUpdateTimestamp: Date;
  createdBy: ScoreUser;
  lastUpdatedBy: ScoreUser;
  used: boolean;
}

export class AssignedOasTag {
  assignedOasTagId: number;
  bieId: number;
  oasTagId: number;
  guid: string;
  name: string;
  lastUpdateTimestamp: Date;
  createdBy: ScoreUser;
  lastUpdatedBy: ScoreUser;
}

export class PostAssignOasTag {
  biesToAssign: number[];
  oasTagId: number;
}
