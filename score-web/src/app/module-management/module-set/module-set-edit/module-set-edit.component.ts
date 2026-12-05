import { Location } from '@angular/common';
import { Component, HostListener, OnInit, ViewChild, inject, ChangeDetectionStrategy } from '@angular/core';
import { MatDialog, MatDialogConfig } from '@angular/material/dialog';
import { MatPaginator } from '@angular/material/paginator';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatSort } from '@angular/material/sort';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { finalize, switchMap } from 'rxjs/operators';
import { AuthService } from '../../../authentication/auth.service';
import { ConfirmDialogService } from '../../../common/confirm-dialog/confirm-dialog.service';
import { hashCode } from '../../../common/utility';
import { ModuleElement, ModuleSet, ModuleSetMetadata, Tile } from '../../domain/module';
import { moduleNameError } from '../../domain/module-name';
import { ModuleService } from '../../domain/module.service';
import { ModuleAddDialogComponent } from './module-add-dialog/module-add-dialog.component';
import { ModuleEditDialogComponent } from './module-edit-dialog/module-edit-dialog.component';
import { UserToken } from '../../../authentication/domain/auth';
import { forkJoin } from 'rxjs';
import { Title } from '@angular/platform-browser';
import { setAppTitleIfPresent } from '../../../common/app-title.strategy';
import { DetailPageComponent } from '../../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../../common/detail-card/detail-card.component';
import { MatFormField, MatHint, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatButton } from '@angular/material/button';
import { MatCard, MatCardContent } from '@angular/material/card';
import { MatToolbar } from '@angular/material/toolbar';
import { ModuleFinderComponent } from '../../module-finder/module-finder.component';
import { ModuleSetListComponent } from '../module-set-list/module-set-list.component';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, ModuleFinderComponent, MatFormField, MatHint, MatLabel, MatInput, FormsModule, MatButton, MatCard, MatToolbar, MatCardContent],
  selector: 'score-module-set-edit',
  styleUrl: './module-set-edit.component.css',
  templateUrl: './module-set-edit.component.html'
})
export class ModuleSetEditComponent implements OnInit {
  private service = inject(ModuleService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);
  private dialog = inject(MatDialog);
  private auth = inject(AuthService);
  private confirmDialogService = inject(ConfirmDialogService);
  private titleService = inject(Title);

  title;
  isUpdating: boolean;
  moduleSet: ModuleSet = new ModuleSet();
  moduleSetMetadata: ModuleSetMetadata = new ModuleSetMetadata();
  tiles: Tile[] = [];
  rootElement: ModuleElement;
  @ViewChild(MatSort, { static: true }) sort: MatSort;
  @ViewChild(MatPaginator, { static: true }) paginator: MatPaginator;
  private $hashCode: string;

  constructor() {
    this.title = (this.roles.includes('developer')) ? 'Edit Module Set' : 'View Module Set';
  }

  get nameError(): string | null {
    return moduleNameError(this.moduleSet?.name?.trim(), 'Module Set');
  }

  get canUpdate(): boolean {
    if (this.moduleSet && (!this.moduleSet.name?.trim() || this.nameError)) {
      return false;
    }
    return hashCode(this.moduleSet) !== this.$hashCode;
  }

  ngOnInit(): void {
    this.isUpdating = true;
    this.route.paramMap.pipe(
      switchMap((params: ParamMap) => {
        const moduleSetId = Number(params.get('moduleSetId'));
        return forkJoin([
          this.service.getModuleSet(moduleSetId),
          this.service.getModuleSetMetadata(moduleSetId)
        ]);
      }))
      .subscribe(([moduleSet, moduleSetMetadata]) => {
        if (!moduleSet) {
          this.redirectToModuleSetList();
          return;
        }

        this.init(moduleSet);
        this.service.getModules(this.moduleSet.moduleSetId).subscribe(resp => {
          this.rootElement = resp as ModuleElement;
          this.tiles.push({ elements: this.rootElement.children, current: undefined });
          if (this.rootElement.children && this.rootElement.children.length > 0) {
            this.onClickElement(this.tiles[0], this.tiles[0].elements[0]);
          }
        });
        this.moduleSetMetadata = moduleSetMetadata;
        this.isUpdating = false;
      }, error => {
        this.isUpdating = false;

        if (error.status === 404) {
          this.redirectToModuleSetList();
          return;
        }

        this.snackBar.open('Something\'s wrong.', '', {
          duration: 3000,
        });
      });
  }

  get userToken(): UserToken {
    return this.auth.getUserToken();
  }

  get roles(): string[] {
    const userToken = this.userToken;
    return (userToken) ? userToken.roles : [];
  }

  init(moduleSet: ModuleSet) {
    this.moduleSet = moduleSet;
    setAppTitleIfPresent(this.titleService, this.moduleSet.name, 'Module Set');
    this.$hashCode = hashCode(this.moduleSet);
  }

  private redirectToModuleSetList() {
    this.isUpdating = false;
    this.snackBar.open('The requested module set is unavailable.', '', {
      duration: 3000,
    });
    this.router.navigateByUrl('/module_management/module_set');
  }

  @HostListener('document:keydown', ['$event'])
  handleKeyboardEvent($event: KeyboardEvent) {
    const charCode = $event.key?.toLowerCase();

    // Handle 'Ctrl/Command+S'
    const metaOrCtrlKeyPressed = $event.metaKey || $event.ctrlKey;
    if (metaOrCtrlKeyPressed && charCode === 's') {
      $event.preventDefault();
      $event.stopPropagation();

      this.updateModuleSet();
    }
  }

  get updateDisabled(): boolean {
    return !this.roles.includes('developer') || !this.canUpdate;
  }

  updateModuleSet() {
    if (this.updateDisabled) {
      return;
    }

    this.isUpdating = true;

    this.service.updateModuleSet(this.moduleSet)
      .pipe(finalize(() => {
        this.isUpdating = false;
      }))
      .subscribe(_ => {
        this.init(this.moduleSet);
        this.snackBar.open('Updated', '', {
          duration: 3000,
        });
      });
  }

  onClickElement(tile: Tile, element: ModuleElement) {
    tile.current = element;
    const tileIndex = this.tiles.indexOf(tile) + 1;
    if (this.tiles.length > tileIndex) {
      this.tiles.splice(tileIndex, this.tiles.length - tileIndex);
    }
    if (element.directory) {
      this.tiles.push({ elements: element.children.sort(this._sort), current: undefined });
    }
  }

  _sort(e1: ModuleElement, e2: ModuleElement): number {
    // @ts-ignore
    return e2.directory - e1.directory ? e2.directory - e1.directory : e1.name > e2.name ? 1 : -1;
  }

  openAddDialog(tile: Tile) {
    const tileIndex = this.tiles.indexOf(tile);
    const dialogConfig = new MatDialogConfig();
    dialogConfig.width = window.innerWidth + 'px';

    dialogConfig.data = {
      moduleSetId: this.moduleSet.moduleSetId,
      libraryId: this.moduleSet.libraryId,
      parentModuleId: tileIndex > 0 ? this.tiles[tileIndex - 1].current.moduleId : this.rootElement.moduleId,
      parentDirName: tileIndex > 0 ? this.tiles[tileIndex - 1].current.name : this.rootElement.name
    };
    const dialogRef = this.dialog.open(ModuleAddDialogComponent, dialogConfig);
    dialogRef.afterClosed().subscribe(resp => {
      if (!resp) {
        return;
      }

      this.service.getModuleSetMetadata(this.moduleSet.moduleSetId).subscribe(moduleSetMetadata => {
        this.moduleSetMetadata = moduleSetMetadata;
      });

      if (resp === true) {
        this.service.getModules(this.moduleSet.moduleSetId).subscribe(modules => {
          this.rootElement = modules as ModuleElement;
          this.tiles = [];
          this.tiles.push({ elements: this.rootElement.children, current: undefined });
        });
      } else {
        tile.elements.push(resp);
        this.onClickElement(tile, resp);
      }
    });

  }

  openEditDialog(element: ModuleElement, tile: Tile) {
    const dialogConfig = new MatDialogConfig();
    dialogConfig.width = window.innerWidth / 2 + 'px';
    element.moduleSetId = this.moduleSet.moduleSetId;
    dialogConfig.data = {
      module: element,
      moduleSet: this.moduleSet
    };
    const buf = {
      name: element.name,
      versionNum: element.versionNum,
      namespaceUri: element.namespaceUri,
      namespaceId: element.namespaceId,
    };
    const dialogRef = this.dialog.open(ModuleEditDialogComponent, dialogConfig);
    dialogRef.afterClosed().subscribe(action => {
      switch (action) {
        case 'Discarded':
        case 'Unassigned':
          this.service.getModuleSetMetadata(this.moduleSet.moduleSetId).subscribe(moduleSetMetadata => {
            this.moduleSetMetadata = moduleSetMetadata;
          });

          const tileIndex = this.tiles.indexOf(tile);
          if (tileIndex > 0) {
            const child = this.tiles[tileIndex - 1].current.children;
            const elementIndex = child.indexOf(element);
            child.splice(elementIndex, 1);
            this.onClickElement(this.tiles[tileIndex - 1], this.tiles[tileIndex - 1].current);
          } else {
            const child = this.rootElement.children;
            const elementIndex = child.indexOf(element);
            child.splice(elementIndex, 1);
            this.tiles[0].current = undefined;
            if (element.directory) {
              this.tiles = [{ elements: this.rootElement.children, current: undefined }];
            }
          }

          this.snackBar.open(action, '', {
            duration: 3000,
          });
          break;
        case 'Updated':
          this.snackBar.open(action, '', {
            duration: 3000,
          });
          break;
        default:
          element.name = buf.name;
          element.versionNum = buf.versionNum;
          element.namespaceUri = buf.namespaceUri;
          element.namespaceId = buf.namespaceId;
          break;
      }
    });
  }
}
