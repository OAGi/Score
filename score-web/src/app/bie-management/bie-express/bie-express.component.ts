import { afterNextRender, ChangeDetectionStrategy, Component, effect, ElementRef, inject, OnInit, signal, viewChild } from '@angular/core';
import { HttpParams } from '@angular/common/http';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { SelectionModel } from '@angular/cdk/collections';
import { tap } from 'rxjs/operators';
import { BieListEntry } from '../bie-list/domain/bie-list';
import { BieExpressService } from './domain/bie-express.service';
import { BieListService } from '../bie-list/domain/bie-list.service';
import { bieLinkQuery, BIE_FILTERS as F, BIE_TABLE } from '../bie-list/domain/bie.table';
import { BieExpressOption } from './domain/generate-expression';
import { MetaHeaderDialogComponent } from './meta-header-dialog/meta-header-dialog.component';
import { PaginationResponseDialogComponent } from './pagination-response-dialog/pagination-response-dialog.component';
import { saveAsBlobResponse, PastTensePipe } from '../../common/utility';
import { ReleaseSummary } from '../../release-management/domain/release';
import { ReleaseChoice } from '../../release-management/domain/release-choice';
import { ReleaseService } from '../../release-management/domain/release.service';
import { AuthService } from '../../authentication/auth.service';
import { WebPageInfoService } from '../../basis/basis.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../common/score-table';
import { LibrarySummary } from '../../library-management/domain/library';
import { LibraryChoice } from '../../library-management/domain/library-choice';
import { LibraryService } from '../../library-management/domain/library.service';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { TitleWithLibrarySelector } from '../../common/title-with-library-selector/title-with-library-selector';
import { MatCard, MatCardContent } from '@angular/material/card';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { BranchSelectorComponent } from '../../common/branch-selector/branch-selector.component';
import { MatDivider } from '@angular/material/list';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { NgStyle, DatePipe } from '@angular/common';
import { MatTooltip } from '@angular/material/tooltip';
import { MatMenuTrigger, MatMenu, MatMenuItem } from '@angular/material/menu';
import { MatIcon } from '@angular/material/icon';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { BieCompactRowComponent } from '../bie-compact-row/bie-compact-row.component';
import { MatCheckbox } from '@angular/material/checkbox';
import { FormsModule } from '@angular/forms';
import { MatRadioGroup, MatRadioButton } from '@angular/material/radio';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatButton } from '@angular/material/button';
import { TranslatePipe } from '@ngx-translate/core';

const BIE_EXPRESS_TABLE = defineTable({
  ...BIE_TABLE,
  filters: [F.states, F.businessContext, F.version, F.remark, F.deprecated, F.owner, F.updater, F.updatedDate,
    // The branch is chosen beside the search box; it is part of the query.
    { type: 'text', key: 'releaseIds', label: 'Branch', hidden: true }],
});

/** What the list always applies, and so what decides which branches are offered; not what the user searches by. The Meta Header and the Pagination Response are left out: they are included in another BIE. */
const FIXED_LIST_PARAMS = { access: 'CanView', excludePropertyTerms: ['Meta Header', 'Pagination Response'].join(',') };

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, TitleWithLibrarySelector, MatCard, ScoreTableViewComponent_1, BranchSelectorComponent, MatDivider, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, NgStyle, MatTooltip, MatMenuTrigger, MatIcon, MatMenu, MatMenuItem, ScoreCompactDefDirective, BieCompactRowComponent, MatCardContent, MatCheckbox, FormsModule, MatRadioGroup, MatRadioButton, MatFormField, MatLabel, MatSelect, MatOption, MatButton, TranslatePipe, DatePipe, PastTensePipe],
  selector: 'score-bie-express',
  styleUrl: './bie-express.component.css',
  templateUrl: './bie-express.component.html'
})
export class BieExpressComponent implements OnInit {
  private service = inject(BieExpressService);
  private bieListService = inject(BieListService);
  private releaseService = inject(ReleaseService);
  private libraryService = inject(LibraryService);
  private auth = inject(AuthService);
  private dialog = inject(MatDialog);
  webPageInfo = inject(WebPageInfoService);

  readonly libraryChoice = new LibraryChoice(this.auth);
  readonly releaseChoice = new ReleaseChoice(this.auth, 'BIE');
  readonly columns = createTableColumns(BIE_EXPRESS_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<BieListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<number>(true, []);

  /** The list is of a library and a branch: it waits for them, and loads again when another one is chosen. */
  readonly ready = signal(false);
  readonly extraParams = signal<Record<string, string>>({});
  /** While the expressions are being generated. */
  readonly busy = signal(false);

  businessContextSelection = {};

  option: BieExpressOption;
  jsonSchemaVersions: string[] = ['2020-12', 'Draft-04'];
  openApiVersions: string[] = ['3.1', '3.0'];
  openApiFormats: string[] = ['YAML', 'JSON'];
  odfFormats: string[] = ['ODS', 'FODS', 'XLSX'];
  previousPackageOption: string;

  readonly load = (params: HttpParams) => this.bieListService.getBieListPage(params).pipe(
    tap({
      next: resp => resp.list.forEach((elm: BieListEntry) => {
        // Keep the Business Context the user chose while it is still one of the BIE's Business Contexts.
        const chosen = this.businessContextSelection[elm.topLevelAsbiepId];
        if (!chosen || !elm.businessContextList.some(bc => bc.businessContextId === chosen.businessContextId)) {
          this.businessContextSelection[elm.topLevelAsbiepId] = elm.businessContextList[0];
        }
      }),
      error: () => this.businessContextSelection = {}
    })
  );
  readonly rowKey = (row: BieListEntry) => row.topLevelAsbiepId;

  /** Whether any part (even 1px) of the desktop inline Generate button is currently visible in the viewport. */
  private readonly desktopGenerateBtn = viewChild('desktopGenerateBtn', { read: ElementRef });
  readonly desktopGenerateVisible = signal(false);

  constructor() {
    afterNextRender(() => this.start());
    effect(onCleanup => {
      const btn = this.desktopGenerateBtn()?.nativeElement as HTMLElement | undefined;
      if (!btn || typeof IntersectionObserver === 'undefined') {
        this.desktopGenerateVisible.set(false);
        return;
      }
      const observer = new IntersectionObserver(([entry]) => this.desktopGenerateVisible.set(entry.isIntersecting), { threshold: 0 });
      observer.observe(btn);
      onCleanup(() => observer.disconnect());
    });
  }

  ngOnInit() {
    this.option = new BieExpressOption();
    this.option.bieDefinition = true;
    this.option.expressionOption = 'XML';
    // Default JSON Schema expression version is '2020-12'.
    this.option.expressionVersion = '2020-12';
    this.option.separateFileReferencesForReusedSchemas = false;
    this.option.packageOption = 'ALL';
    // Default OpenAPI expression format is 'YAML'.
    this.option.openAPIExpressionFormat = 'YAML';
    // Default ODF expression format is 'ODS'.
    this.option.odfExpressionFormat = 'ODS';
  }

  /** Once the table view has the query of the URL: the library and the branch that it asks for. */
  private start() {
    const requestedReleaseId = Number(this.view().filterValue('releaseIds') || 0);
    this.libraryService.getLibrarySummaryList().subscribe(libraries => {
      this.libraryChoice.init(libraries);
      this.applyLibrary();
      this.releaseService.getReleaseSummaryListWithCount('bies', this.libraryChoice.library?.libraryId, ['Published'], { filter: FIXED_LIST_PARAMS, dropEmpty: true }).subscribe(releases => {
        this.releaseChoice.init(releases.filter(e => !e.workingRelease), requestedReleaseId);
        this.applyRelease();
        this.ready.set(true);
      });
    });
  }

  /** Only what the user can view, but the Meta Header and the Pagination Response, which are included in another BIE. */
  private applyLibrary() {
    this.extraParams.set({ libraryId: '' + this.libraryChoice.library?.libraryId, ...FIXED_LIST_PARAMS });
  }

  private applyRelease() {
    this.view().setFilter('releaseIds', '' + (this.releaseChoice.release?.releaseId || 0));
  }

  onBranchChange(release: ReleaseSummary) {
    this.releaseChoice.choose(release);
    this.applyRelease();
    this.selection.clear();
    this.view().onSearch();
  }

  onLibraryChange(library: LibrarySummary) {
    this.libraryChoice.choose(library);
    this.releaseService.getReleaseSummaryListWithCount('bies', library.libraryId, ['Published'], { filter: FIXED_LIST_PARAMS, dropEmpty: true }).subscribe(releases => {
      this.releaseChoice.init(releases.filter(e => !e.workingRelease));
      this.applyRelease();
      this.selection.clear();
      this.view().onSearch();
      this.applyLibrary();
    });
  }

  /** The search part of a link to the list that shows the BIE. */
  linkQuery(extras: { [key: string]: any }): string {
    return bieLinkQuery(BIE_EXPRESS_TABLE, this.view().query, extras);
  }

  isSelected(row: BieListEntry) {
    return this.selection.isSelected(row.topLevelAsbiepId);
  }

  generate() {
    const selectedTopLevelAsbiepIds = this.selection.selected;

    // The server names the files by the configured filename expression.
    this.option.filenames = {};
    this.option.bizCtxIds = {};
    for (const selectedTopLevelAsbiepId of selectedTopLevelAsbiepIds) {
      const selectedBusinessContext = this.businessContextSelection[selectedTopLevelAsbiepId];
      this.option.bizCtxIds[selectedTopLevelAsbiepId] = selectedBusinessContext.businessContextId;
    }

    this.busy.set(true);
    this.service.generate(selectedTopLevelAsbiepIds, this.option).subscribe(resp => {
      saveAsBlobResponse(resp);

      this.busy.set(false);
    }, err => {
      this.busy.set(false);
    });
  }

  /** Whether a Meta Header or Pagination Response option, each of which forces the Package option to EACH, is on. */
  private hasPackageForcingOption(): boolean {
    return !!(this.option.metaHeaderTopLevelAsbiepId
      || this.option.paginationResponseTopLevelAsbiepId
      || this.option.metaHeaderTopLevelAsbiepIdForOpenAPI30GetTemplate
      || this.option.paginationResponseTopLevelAsbiepIdForOpenAPI30GetTemplate
      || this.option.metaHeaderTopLevelAsbiepIdForOpenAPI30PostTemplate);
  }

  toggleMetaHeaderOption(event, disabled: boolean,
                         includeMetaHeaderForJsonPropertyKey: string,
                         metaHeaderTopLevelAsbiepIdPropertyKey: string) {
    if (disabled) {
      return;
    }

    if (this.option[metaHeaderTopLevelAsbiepIdPropertyKey]) {
      this.option[includeMetaHeaderForJsonPropertyKey] = false;
      this.option[metaHeaderTopLevelAsbiepIdPropertyKey] = undefined;

      if (!this.hasPackageForcingOption()) {
        this.option.packageOption = this.previousPackageOption;
      }
    } else {
      const dialogConfig = new MatDialogConfig();
      dialogConfig.width = window.innerWidth + 'px';
      dialogConfig.data = {
        library: this.libraryChoice.library,
        release: this.releaseChoice.release
      };
      const dialogRef = this.dialog.open(MetaHeaderDialogComponent, dialogConfig);
      dialogRef.afterClosed().subscribe(selectedTopLevelAsbiepId => {
        if (selectedTopLevelAsbiepId) {
          if (!this.hasPackageForcingOption()) {
            this.previousPackageOption = this.option.packageOption;
          }
          this.option[includeMetaHeaderForJsonPropertyKey] = true;
          this.option[metaHeaderTopLevelAsbiepIdPropertyKey] = selectedTopLevelAsbiepId;

          if (includeMetaHeaderForJsonPropertyKey.includes('GetTemplate')) {
            this.option.suppressRootPropertyForOpenAPI30GetTemplate = false;
          } else if (includeMetaHeaderForJsonPropertyKey.includes('PostTemplate')) {
            this.option.suppressRootPropertyForOpenAPI30PostTemplate = false;
          }
          this.option.packageOption = 'EACH';
        } else {
          this.option[includeMetaHeaderForJsonPropertyKey] = false;
          this.option[metaHeaderTopLevelAsbiepIdPropertyKey] = undefined;
        }
      });
    }
  }

  togglePaginationResponseOption(event, disabled: boolean,
                                 includePaginationResponseForJsonPropertyKey: string,
                                 paginationResponseTopLevelAsbiepIdPropertyKey: string) {
    if (disabled) {
      return;
    }

    if (this.option[paginationResponseTopLevelAsbiepIdPropertyKey]) {
      this.option[includePaginationResponseForJsonPropertyKey] = false;
      this.option[paginationResponseTopLevelAsbiepIdPropertyKey] = undefined;

      if (!this.hasPackageForcingOption()) {
        this.option.packageOption = this.previousPackageOption;
      }
    } else {
      const dialogConfig = new MatDialogConfig();
      dialogConfig.width = window.innerWidth + 'px';
      dialogConfig.data = {
        library: this.libraryChoice.library,
        release: this.releaseChoice.release
      };
      const dialogRef = this.dialog.open(PaginationResponseDialogComponent, dialogConfig);
      dialogRef.afterClosed().subscribe(selectedTopLevelAsbiepId => {
        if (selectedTopLevelAsbiepId) {
          if (!this.hasPackageForcingOption()) {
            this.previousPackageOption = this.option.packageOption;
          }
          this.option[includePaginationResponseForJsonPropertyKey] = true;
          this.option[paginationResponseTopLevelAsbiepIdPropertyKey] = selectedTopLevelAsbiepId;

          if (includePaginationResponseForJsonPropertyKey.includes('GetTemplate')) {
            this.option.suppressRootPropertyForOpenAPI30GetTemplate = false;
          } else if (includePaginationResponseForJsonPropertyKey.includes('PostTemplate')) {
            this.option.suppressRootPropertyForOpenAPI30PostTemplate = false;
          }
          this.option.packageOption = 'EACH';
        } else {
          this.option[includePaginationResponseForJsonPropertyKey] = false;
          this.option[paginationResponseTopLevelAsbiepIdPropertyKey] = undefined;
        }
      });
    }
  }

  expressionOptionChange() {
    if (this.option.expressionOption === 'OPENAPI3') {
      if (!this.openApiVersions.includes(this.option.expressionVersion)) {
        this.option.expressionVersion = '3.1';
      }
    }

    if (this.option.expressionOption === 'ODF' || this.option.expressionOption === 'AVRO') {
      this.option.packageOption = 'EACH';
    }

    if (this.option.expressionOption === 'JSON') {
      if (!this.jsonSchemaVersions.includes(this.option.expressionVersion)) {
        this.option.expressionVersion = '2020-12';
      }
      this.onJsonSchemaVersionChange();
      if (this.option.includeMetaHeaderForJson || this.option.includePaginationResponseForJson) {
        this.option.packageOption = 'EACH';
      }
    }

    if (this.option.expressionOption !== 'XML') {
      this.option.bieCctsMetaData = false;
      this.option.includeCctsDefinitionTag = false;
      this.option.bieGuid = false;
      this.option.businessContext = false;
      this.option.bieOagiScoreMetaData = false;
      this.option.includeWhoColumns = false;
    }
    if (this.option.expressionOption !== 'XML' && this.option.expressionOption !== 'JSON') {
      this.option.basedCcMetaData = false;
    }

  }

  bieAnnotationChange() {
    if (!this.option.bieCctsMetaData) {
      this.option.includeCctsDefinitionTag = false;
    }

    if (!this.option.bieOagiScoreMetaData) {
      this.option.includeWhoColumns = false;
    }
  }

  onJsonSchemaVersionChange() {
    if (this.isSeparateFileReferencesForReusedSchemasDisabled()) {
      this.option.separateFileReferencesForReusedSchemas = false;
    }
  }

  isSeparateFileReferencesForReusedSchemasDisabled(): boolean {
    if (this.option.expressionOption === 'XML') {
      return false;
    }
    return this.option.expressionOption !== 'JSON'
      || this.option.expressionVersion === 'Draft-04';
  }

  isBasedCcMetaDataDisabled(): boolean {
    return this.option.expressionOption !== 'XML' && this.option.expressionOption !== 'JSON';
  }
}
