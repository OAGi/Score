import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { of } from 'rxjs';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { Tag } from '../domain/tag';
import { TagService } from '../domain/tag.service';
import { EditTagsDialogComponent } from './edit-tags-dialog.component';

function tag(tagId: number, name: string, description?: string): Tag {
  return Object.assign(new Tag(), { tagId, name, description, textColor: '#000000', backgroundColor: '#ffffff' });
}

describe('EditTagsDialogComponent', () => {
  let component: EditTagsDialogComponent;
  let serverTags: Tag[];

  beforeEach(() => {
    serverTags = [tag(1, 'First'), tag(2, 'Second')];
    const tagService = {
      getTags: () => of(serverTags.map(e => Object.assign(new Tag(), e))),
      create: (e: Tag) => {
        serverTags.push(tag(3, e.name));
        return of({});
      },
      update: (e: Tag) => {
        Object.assign(serverTags.find(t => t.tagId === e.tagId), { name: e.name.trim(), description: e.description });
        return of({});
      },
      discard: (e: Tag) => {
        serverTags = serverTags.filter(t => t.tagId !== e.tagId);
        return of({});
      }
    };
    const confirmDialogService = {
      newConfig: () => ({ data: {} }),
      open: () => ({ beforeClosed: () => of(true) })
    };

    TestBed.configureTestingModule({
      providers: [
        { provide: TagService, useValue: tagService },
        { provide: ConfirmDialogService, useValue: confirmDialogService },
        { provide: MatSnackBar, useValue: { open: () => undefined } },
        { provide: MatDialogRef, useValue: {} },
        { provide: MAT_DIALOG_DATA, useValue: {} }
      ]
    });
    component = TestBed.runInInjectionContext(() => new EditTagsDialogComponent());
    component.ngOnInit();
    component.tagList[0].description = 'unsaved';
  });

  it('keeps unsaved edits of the other tags when one tag is updated', () => {
    const [first, second] = component.tagList;
    second.name = ' Renamed ';

    component.update(second);

    expect(component.tagList).toEqual([first, second]);
    expect(first.description).toBe('unsaved');
    expect(second.name).toBe('Renamed');
    expect(component.loading).toBe(false);
  });

  it('keeps unsaved edits when a tag is added', () => {
    component.add(tag(undefined, 'Third'));

    expect(component.tagList.map(e => e.name)).toEqual(['First', 'Second', 'Third']);
    expect(component.tagList[0].description).toBe('unsaved');
    expect(component.loading).toBe(false);
  });

  it('keeps unsaved edits of the other tags when one tag is discarded', () => {
    component.discard(component.tagList[1]);

    expect(component.tagList.map(e => e.name)).toEqual(['First']);
    expect(component.tagList[0].description).toBe('unsaved');
    expect(component.loading).toBe(false);
  });
});
