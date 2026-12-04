import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import { Location } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { TenantListService } from '../domain/tenant-list.service';
import { MatSnackBar } from '@angular/material/snack-bar';
import { DetailPageComponent } from '../../common/detail-page/detail-page.component';
import { DetailCardComponent } from '../../common/detail-card/detail-card.component';
import { MatFormField, MatLabel } from '@angular/material/form-field';
import { MatInput } from '@angular/material/input';
import { FormsModule } from '@angular/forms';
import { MatButton } from '@angular/material/button';

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [DetailPageComponent, DetailCardComponent, MatFormField, MatLabel, MatInput, FormsModule, MatButton],
  selector: 'score-tenant-create-component',
  templateUrl: './tenant-create.component.html'
})
export class TenantCreateComponent implements OnInit {
  private service = inject(TenantListService);
  private location = inject(Location);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private snackBar = inject(MatSnackBar);

  title = 'Create Tenant';
  name;
  HTTP_CONFLICT = 409;

  ngOnInit() {
    this.name = '';
  }

  isDisabled(name: string) {
    return name === undefined || name === '';
  }

  back() {
    this.location.back();
  }

  create() {
    this.service.createTenant(this.name).subscribe(_ => {
      this.snackBar.open('Created', '', {
        duration: 3000,
      });
      this.router.navigateByUrl('/tenant');
    }, error => {
      if (error.status === this.HTTP_CONFLICT) {
        this.snackBar.open(`Tenant with name ${this.name} already exists!`, '', {
          duration: 3000,
        });
      } else {
        this.snackBar.open(`There is a problem with creation of tenant with name ${this.name}`, '', {
          duration: 3000,
        });
      }
    });
  }

}
