import { CdkDragDrop, moveItemInArray, transferArrayItem, CdkDropList, CdkDrag, CdkDragPlaceholder } from '@angular/cdk/drag-drop';
import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { faAngleDoubleLeft, faAngleDoubleRight, faSort } from '@fortawesome/free-solid-svg-icons';
import { forkJoin, ReplaySubject } from 'rxjs';
import { finalize, switchMap } from 'rxjs/operators';
import { AuthService } from '../../authentication/auth.service';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { ReleaseService } from '../domain/release.service';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import {
  AssignableList,
  AssignableMap,
  AssignableNode,
  ReleaseDetails,
  ReleaseValidationRequest,
  ReleaseValidationResponse,
  ValidationMessage
} from '../domain/release';
import { AccountListService } from '../../account-management/domain/account-list.service';
import { NamespaceDetails } from '../../namespace-management/domain/namespace';
import { filter, hashCode, DateAgoPipe, SeparatePipe } from '../../common/utility';
import { WebPageInfoService } from '../../basis/basis.service';
import { BasePageComponent } from '../../common/base-page/base-page.component';
import { MatCard, MatCardContent } from '@angular/material/card';
import { SearchBarComponent } from '../../common/search-bar/search-bar.component';
import { MatFormField, MatLabel, MatError } from '@angular/material/form-field';
import { MatSelect } from '@angular/material/select';
import { MatOption } from '@angular/material/autocomplete';
import { MatSelectSearchComponent } from 'ngx-mat-select-search';
import { FaIconComponent } from '@fortawesome/angular-fontawesome';
import { MatTooltip } from '@angular/material/tooltip';
import { NgStyle, AsyncPipe } from '@angular/common';
import { MatButton } from '@angular/material/button';
import { Subscription } from 'rxjs';
import { matchesName, rankByName, searchedDen } from '../../common/list-search/name-search';
import { SpellingCorrectionService } from '../../common/list-search/spelling-correction';
import { CorrectedQueryComponent, QueryCorrection } from '../../common/list-search/corrected-query.component';

export const RELEASE_ASSIGN_TYPE_OPTIONS: { value: string, label: string }[] = [
  { value: 'ACC', label: 'ACC' },
  { value: 'ASCCP', label: 'ASCCP' },
  { value: 'BCCP', label: 'BCCP' },
  { value: 'DT', label: 'DT' },
  { value: 'CODE_LIST', label: 'Code List' },
  { value: 'AGENCY_ID_LIST', label: 'Agency ID List' },
];

/** The states that a developer's component may have on this screen. */
export const RELEASE_ASSIGN_STATE_OPTIONS: string[] = ['WIP', 'Draft', 'Candidate', 'Deleted'];
/** A deleted component is not worth assigning to a release, so it is left out until the State filter asks for it. */
export const RELEASE_ASSIGN_DEFAULT_STATES: string[] = ['WIP', 'Draft', 'Candidate'];

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [CorrectedQueryComponent, BasePageComponent, MatCard, SearchBarComponent, MatCardContent, MatFormField, MatLabel, MatSelect, FormsModule, MatOption, MatSelectSearchComponent, ReactiveFormsModule, FaIconComponent, MatTooltip, CdkDropList, CdkDrag, CdkDragPlaceholder, RouterLink, NgStyle, MatError, MatButton, AsyncPipe, DateAgoPipe, SeparatePipe],
  selector: 'score-release-list',
  styleUrl: './release-assign.component.css',
  templateUrl: './release-assign.component.html'
})
export class ReleaseAssignComponent implements OnInit {
  private service = inject(ReleaseService);
  private accountService = inject(AccountListService);
  private snackBar = inject(MatSnackBar);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private auth = inject(AuthService);
  private confirmDialogService = inject(ConfirmDialogService);
  webPageInfo = inject(WebPageInfoService);

  faAngleDoubleLeft = faAngleDoubleLeft;
  faAngleDoubleRight = faAngleDoubleRight;
  faSort = faSort;
  title = 'Releases Assign';
  $hashCode: string;
  typeList = RELEASE_ASSIGN_TYPE_OPTIONS;
  stateList = RELEASE_ASSIGN_STATE_OPTIONS;
  loginIdList: string[] = [];
  loginIdListFilterCtrl: FormControl = new FormControl();
  filteredLoginIdList: ReplaySubject<string[]> = new ReplaySubject<string[]>(1);

  releaseDetail = new ReleaseDetails();
  namespace: NamespaceDetails;
  isLoading = false;
  itemsMap: AssignableMap;
  itemsList = new AssignableList();

  filter = {
    den: '',
    type: [],
    state: [...RELEASE_ASSIGN_DEFAULT_STATES],
    owner: []
  };

  isValidated = false;

  private readonly spellingCorrection = inject(SpellingCorrectionService);
  /** Set when the lists are of another DEN than the searched one. */
  denCorrection: QueryCorrection | null = null;
  private filtering?: Subscription;
  /** The lists are in the order of a DEN search, the closest first. */
  private ranked = false;

  ngOnInit() {
    this.isLoading = true;
    this.route.paramMap.pipe(
      switchMap((params: ParamMap) => {
        const releaseId = params.get('id');
        return forkJoin([
          this.service.getReleaseDetail(releaseId),
          this.service.getReleaseAssignable(releaseId),
          this.accountService.getAccountNames()
        ]);
        }
      )).subscribe(([resp, map, accounts]) => {
      this.releaseDetail = resp;
      this.$hashCode = hashCode(this.releaseDetail);

      this.itemsMap = map;
      this.itemsList = this.mapToList(this.itemsMap);
      this.filterList();

      this.loginIdList = accounts;
      this.loginIdListFilterCtrl.valueChanges
        .subscribe(() => filter(this.loginIdListFilterCtrl, this.filteredLoginIdList, this.loginIdList));
      this.filteredLoginIdList.next(this.loginIdList);

      this.isLoading = false;
    }, err => {
      this.isLoading = false;
      this.snackBar.open(err.status === 403 ? 'You do not have access permission.'
        : (err.status === 404 ? 'The requested release is unavailable.' : 'Something\'s wrong.'), '', { duration: 3000 });
      this.router.navigateByUrl('/release');
    });
  }

  isDisabled() {
    return this.releaseDetail.state === 'Published';
  }

  get isChanged() {
    return this.$hashCode !== hashCode(this.releaseDetail);
  }

  mapToList(map: AssignableMap): AssignableList {
    const list = new AssignableList();
    for (const key of Array.from(Object.keys(map.assignableAccManifestMap))) {
      const node = map.assignableAccManifestMap[key] as AssignableNode;
      node.visible = true;
      list.assignableList.push(node);
    }

    for (const key of Array.from(Object.keys(map.assignableAsccpManifestMap))) {
      const node = map.assignableAsccpManifestMap[key] as AssignableNode;
      node.visible = true;
      list.assignableList.push(node);
    }

    for (const key of Array.from(Object.keys(map.assignableBccpManifestMap))) {
      const node = map.assignableBccpManifestMap[key] as AssignableNode;
      node.visible = true;
      list.assignableList.push(node);
    }

    for (const key of Array.from(Object.keys(map.assignableCodeListManifestMap))) {
      const node = map.assignableCodeListManifestMap[key] as AssignableNode;
      node.visible = true;
      list.assignableList.push(node);
    }

    for (const key of Array.from(Object.keys(map.assignableAgencyIdListManifestMap))) {
      const node = map.assignableAgencyIdListManifestMap[key] as AssignableNode;
      node.visible = true;
      list.assignableList.push(node);
    }

    for (const key of Array.from(Object.keys(map.assignableDtManifestMap))) {
      const node = map.assignableDtManifestMap[key] as AssignableNode;
      node.visible = true;
      list.assignableList.push(node);
    }
    list.assignableList.sort(this._sort);
    list.assignedList.sort(this._sort);
    return list;
  }

  _sort(a: AssignableNode, b: AssignableNode): number {
    const sortStateOrder = ['Candidate', 'Draft', 'WIP', 'Deleted'];
    const sortTypeOrder = ['ACC', 'ASCCP', 'BCCP', 'DT', 'CODE_LIST', 'AGENCY_ID_LIST'];
    if (sortStateOrder.indexOf(a.state) > sortStateOrder.indexOf(b.state)) {
      return 1;
    } else if (sortStateOrder.indexOf(a.state) < sortStateOrder.indexOf(b.state)) {
      return -1;
    } else {
      if (sortTypeOrder.indexOf(a.type) > sortTypeOrder.indexOf(b.type)) {
        return 1;
      } else {
        return -1;
      }
    }
  }

  classList(node: AssignableNode): string[] {
    const classList = ['drop-box-item'];
    if (node.state !== 'Candidate') {
      classList.push('disabled');
    }
    return classList;
  }

  drop(event: CdkDragDrop<AssignableNode[]>) {
    if (event.previousContainer === event.container) {
      moveItemInArray(event.container.data, event.previousIndex, event.currentIndex);
    } else {
      transferArrayItem(event.previousContainer.data,
        event.container.data,
        event.previousIndex,
        event.currentIndex);

      this.isValidated = false;
    }
  }

  assignAll() {
    const isMovable = (node: AssignableNode) => node.state === 'Candidate' && node.visible;
    const moved = this.itemsList.assignableList.filter(isMovable);
    if (moved.length === 0) {
      return;
    }

    this.itemsList.assignableList = this.itemsList.assignableList.filter(node => !isMovable(node));
    this.itemsList.assignedList = [...moved, ...this.itemsList.assignedList];
    this.isValidated = false;
  }

  unassignAll() {
    const isMovable = (node: AssignableNode) => node.state === 'Candidate' && node.visible;
    const moved = this.itemsList.assignedList.filter(isMovable);
    if (moved.length === 0) {
      return;
    }

    this.itemsList.assignedList = this.itemsList.assignedList.filter(node => !isMovable(node));
    this.itemsList.assignableList = [...moved, ...this.itemsList.assignableList];
    this.isValidated = false;
  }

  sortList(list: AssignableNode[]) {
    list.sort(this._sort);
  }

  filterList() {
    const term = this.filter.den.trim();
    const nodes = () => [...this.itemsList.assignableList, ...this.itemsList.assignedList];
    this.filtering?.unsubscribe();
    this.filtering = this.spellingCorrection.search(term,
      den => nodes().filter(node => this.isVisible(node, den)),
      found => found.length === 0,
      () => nodes().map(node => node.den)
    ).subscribe(({ result, correctedQuery }) => {
      const visible = new Set(result);
      nodes().forEach(node => node.visible = visible.has(node));
      this.denCorrection = correctedQuery ? { requested: term, shown: correctedQuery } : null;
      this.orderBySearch(correctedQuery ?? term);
    });
  }

  /** The closest DENs first while a DEN is searched, and the usual order again once it is erased. */
  private orderBySearch(den: string) {
    if (!den && !this.ranked) {
      return;
    }
    this.ranked = !!den;
    // The arrays stay the same ones, which the drop lists hold.
    for (const list of [this.itemsList.assignableList, this.itemsList.assignedList]) {
      this.sortList(list);
      if (den) {
        list.splice(0, list.length, ...rankByName(den, list, node => searchedDen(node.den)));
      }
    }
  }

  isVisible(node: AssignableNode, den: string = this.filter.den) {
    if (!matchesName(den, node.den)) {
      return false;
    }
    if (this.filter.type.length > 0) {
      if (this.filter.type.indexOf(node.type) === -1) {
        return false;
      }
    }
    if (this.filter.state.length > 0) {
      if (this.filter.state.indexOf(node.state) === -1) {
        return false;
      }
    }
    if (this.filter.owner.length > 0) {
      if (this.filter.owner.indexOf(node.ownerUsername) === -1) {
        return false;
      }
    }
    return true;
  }

  onChange(property?: string, source?) {
  }

  count(list: AssignableNode[]) {
    return list.filter(e => e.visible).length;
  }

  validate() {
    const request = new ReleaseValidationRequest();
    this.itemsList.assignedList.forEach(node => {
      switch (node.type) {
        case 'ACC':
          request.assignedAccComponentManifestIds.push(node.manifestId);
          break;
        case 'ASCCP':
          request.assignedAsccpComponentManifestIds.push(node.manifestId);
          break;
        case 'BCCP':
          request.assignedBccpComponentManifestIds.push(node.manifestId);
          break;
        case 'CODE_LIST':
          request.assignedCodeListComponentManifestIds.push(node.manifestId);
          break;
        case 'AGENCY_ID_LIST':
          request.assignedAgencyIdListComponentManifestIds.push(node.manifestId);
          break;
        case 'DT':
          request.assignedDtComponentManifestIds.push(node.manifestId);
          break;
      }
    });

    // reset error messages
    this.itemsList.assignedList.forEach(e => {
      e.errors = [];
    });
    this.itemsList.assignableList.forEach(e => {
      e.errors = [];
    });

    const levelCount = (map: Map<number, ValidationMessage[]>, level: string) => {
      let count = 0;
      Object.values(map).forEach(e => {
        count += e.filter(ee => ee.level === level).length;
      });
      return count;
    };

    this.isLoading = true;
    this.service.validate(this.releaseDetail.releaseId, request).pipe(finalize(() => {
      this.isLoading = false;
    })).subscribe(resp => {
      const map: ReleaseValidationResponse = resp;
      let errorCount = 0;
      if (Object.getOwnPropertyNames(map.statusMapForAcc).length > 0) {
        this.addErrorsToNode(map.statusMapForAcc, 'ACC');
        errorCount += levelCount(map.statusMapForAcc, 'Error');
      }
      if (Object.getOwnPropertyNames(map.statusMapForAsccp).length > 0) {
        this.addErrorsToNode(map.statusMapForAsccp, 'ASCCP');
        errorCount += levelCount(map.statusMapForAsccp, 'Error');
      }
      if (Object.getOwnPropertyNames(map.statusMapForBccp).length > 0) {
        this.addErrorsToNode(map.statusMapForBccp, 'BCCP');
        errorCount += levelCount(map.statusMapForBccp, 'Error');
      }
      if (Object.getOwnPropertyNames(map.statusMapForCodeList).length > 0) {
        this.addErrorsToNode(map.statusMapForCodeList, 'CODE_LIST');
        errorCount += levelCount(map.statusMapForCodeList, 'Error');
      }
      if (Object.getOwnPropertyNames(map.statusMapForAgencyIdList).length > 0) {
        this.addErrorsToNode(map.statusMapForAgencyIdList, 'AGENCY_ID_LIST');
        errorCount += levelCount(map.statusMapForAgencyIdList, 'Error');
      }
      if (Object.getOwnPropertyNames(map.statusMapForDt).length > 0) {
        this.addErrorsToNode(map.statusMapForDt, 'DT');
        errorCount += levelCount(map.statusMapForDt, 'Error');
      }
      if (map.succeed) {
        this.snackBar.open('All components are valid.', '', {
          duration: 3000,
        });
      } else {
        const message = (errorCount > 1) ? ('There are ' + errorCount + ' errors. Please review components.') :
          ('There is ' + errorCount + ' error. Please review the component.');
        this.snackBar.open(message, '', {
          duration: 3000,
        });
      }

      this.isValidated = map.succeed;
    });
  }

  addErrorsToNode(map: Map<number, ValidationMessage[]>, type: string) {
    this.itemsList.assignedList.forEach(e => {
      if (e.type === type && map.hasOwnProperty(e.manifestId)) {
        e.errors = map[e.manifestId];
      }
    });
    this.itemsList.assignableList.forEach(e => {
      if (e.type === type && map.hasOwnProperty(e.manifestId)) {
        e.errors = map[e.manifestId];
      }
    });
  }

  makeDraft() {
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Create Release Draft?';
    dialogConfig.data.content = ['Are you sure you want to make this release to \'Draft\'?'];
    dialogConfig.data.action = 'Create';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          const request = new ReleaseValidationRequest();
          this.itemsList.assignedList.forEach(node => {
            switch (node.type) {
              case 'ACC':
                request.assignedAccComponentManifestIds.push(node.manifestId);
                break;
              case 'ASCCP':
                request.assignedAsccpComponentManifestIds.push(node.manifestId);
                break;
              case 'BCCP':
                request.assignedBccpComponentManifestIds.push(node.manifestId);
                break;
              case 'CODE_LIST':
                request.assignedCodeListComponentManifestIds.push(node.manifestId);
                break;
              case 'AGENCY_ID_LIST':
                request.assignedAgencyIdListComponentManifestIds.push(node.manifestId);
                break;
              case 'DT':
                request.assignedDtComponentManifestIds.push(node.manifestId);
                break;
            }
          });

          // reset error messages
          this.itemsList.assignedList.forEach(e => {
            e.errors = [];
          });
          this.itemsList.assignableList.forEach(e => {
            e.errors = [];
          });

          this.isLoading = true;
          this.service.makeDraft(this.releaseDetail.releaseId, request).pipe(finalize(() => {
            this.isLoading = false;
          })).subscribe(resp => {
            const map: ReleaseValidationResponse = resp;
            if (Object.getOwnPropertyNames(map.statusMapForAcc).length > 0) {
              this.addErrorsToNode(map.statusMapForAcc, 'ACC');
            }
            if (Object.getOwnPropertyNames(map.statusMapForAsccp).length > 0) {
              this.addErrorsToNode(map.statusMapForAsccp, 'ASCCP');
            }
            if (Object.getOwnPropertyNames(map.statusMapForBccp).length > 0) {
              this.addErrorsToNode(map.statusMapForBccp, 'BCCP');
            }
            if (Object.getOwnPropertyNames(map.statusMapForCodeList).length > 0) {
              this.addErrorsToNode(map.statusMapForCodeList, 'CODE_LIST');
            }
            if (Object.getOwnPropertyNames(map.statusMapForAgencyIdList).length > 0) {
              this.addErrorsToNode(map.statusMapForAgencyIdList, 'AGENCY_ID_LIST');
            }
            if (Object.getOwnPropertyNames(map.statusMapForDt).length > 0) {
              this.addErrorsToNode(map.statusMapForDt, 'DT');
            }
            this.isValidated = map.succeed;

            if (this.isValidated) {
              return this.router.navigateByUrl('/release');
            } else {
              this.snackBar.open('Validation failed.', '', {
                duration: 3000,
              });
            }
          });
        }
      });
  }

  hrefLink(item: AssignableNode): string[] {
    if (item.type === 'DT') {
      return ['/data_type', String(item.manifestId)];
    }
    const arr = [];
    if (item.type === 'CODE_LIST' || item.type === 'AGENCY_ID_LIST') {
      arr.push('');
    } else {
      arr.push('/core_component');
    }
    arr.push(item.type.toLowerCase());
    arr.push(item.manifestId);
    return arr;
  }
}
