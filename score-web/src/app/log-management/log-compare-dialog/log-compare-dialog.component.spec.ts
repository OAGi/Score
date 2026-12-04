import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { of } from 'rxjs';
import { LogService } from '../domain/log.service';
import { LogCompareDialogComponent } from './log-compare-dialog.component';

const sc = (guid: string, propertyTerm: string, cardinalityMax: number) => ({
  guid,
  component: 'dtsc',
  propertyTerm,
  representationTerm: 'Text',
  cardinalityMin: 0,
  cardinalityMax,
});

const dt = (...supplementaryComponents: object[]) => ({
  guid: 'dt-guid',
  component: 'dt',
  supplementaryComponents,
});

const bcc = (entityType: string, defaultValue: string | null, fixedValue: string | null) => ({
  guid: 'bcc-guid',
  // The server writes the component in lower case.
  component: 'bcc',
  toBccp: { den: 'Amount. Amount' },
  cardinalityMin: 0,
  cardinalityMax: 1,
  entityType,
  defaultValue,
  fixedValue,
});

const acc = (...associations: object[]) => ({
  guid: 'acc-guid',
  component: 'acc',
  associations,
});

describe('LogCompareDialogComponent of a Data Type', () => {
  let fixture: ComponentFixture<LogCompareDialogComponent>;

  const open = (before: object, after: object) => {
    const snapshots = new Map<number, object>([[1, before], [2, after]]);
    TestBed.configureTestingModule({
      imports: [NoopAnimationsModule],
      providers: [
        { provide: LogService, useValue: { getSnapshot: (id: number) => of(snapshots.get(id)) } },
        { provide: MatDialogRef, useValue: { close: () => undefined } },
        { provide: MAT_DIALOG_DATA, useValue: { before: 1, after: 2 } },
      ],
    });
    fixture = TestBed.createComponent(LogCompareDialogComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };


  const inputs = (el: HTMLElement, placeholder: string) =>
    Array.from(el.querySelectorAll<HTMLInputElement>(`.association-box input[placeholder="${placeholder}"]`));

  it('highlights the field of a supplementary component that was modified', () => {
    const el = open(dt(sc('sc-1', 'Language', 0), sc('sc-2', 'Name', 1)), dt(sc('sc-1', 'Language', 1), sc('sc-2', 'Name', 1)));

    const max = inputs(el, 'Cardinality Max');
    // The left column (before) comes first, then the right one (after).
    expect(max.map(input => input.value)).toEqual(['0', '1', '1', '1']);
    // Only the first supplementary component changed.
    expect(max.map(input => input.classList.contains('Modified'))).toEqual([true, false, true, false]);
    expect(inputs(el, 'Cardinality Min').some(input => input.classList.contains('Modified'))).toBe(false);
  });

  it('compares the Property Term of the supplementary component, not the one of the Data Type', () => {
    const el = open(dt(sc('sc-1', 'Language', 0)), dt(sc('sc-1', 'Language Code', 0)));

    expect(inputs(el, 'Property Term').map(input => input.classList.contains('Modified'))).toEqual([true, true]);
  });

  it('does not mark a supplementary component that has not changed, wherever it is in the list', () => {
    const el = open(dt(sc('sc-1', 'Language', 0), sc('sc-2', 'Name', 1)), dt(sc('sc-0', 'Added', 1), sc('sc-1', 'Language', 0), sc('sc-2', 'Name', 1)));

    const max = inputs(el, 'Cardinality Max');
    expect(max.some(input => input.classList.contains('Modified'))).toBe(false);
  });

  it('marks a supplementary component that was added', () => {
    const el = open(dt(), dt(sc('sc-1', 'Language', 1)));

    const cards = Array.from(el.querySelectorAll('.association-box mat-card'));
    expect(cards.map(card => card.classList.contains('Added'))).toEqual([true, true]);
  });
});

describe('LogCompareDialogComponent', () => {
  let fixture: ComponentFixture<LogCompareDialogComponent>;

  const open = (before: object, after: object) => {
    const snapshots = new Map<number, object>([[1, before], [2, after]]);
    TestBed.configureTestingModule({
      imports: [NoopAnimationsModule],
      providers: [
        { provide: LogService, useValue: { getSnapshot: (id: number) => of(snapshots.get(id)) } },
        { provide: MatDialogRef, useValue: { close: () => undefined } },
        { provide: MAT_DIALOG_DATA, useValue: { before: 1, after: 2 } },
      ],
    });
    fixture = TestBed.createComponent(LogCompareDialogComponent);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  };


  const labelsOfCards = (el: HTMLElement) =>
    Array.from(el.querySelectorAll('.association-box mat-label')).map(label => label.textContent.trim());

  it('shows the Entity Type, Default Value and Fixed Value of a BCC and highlights the changed one', () => {
    const el = open(acc(bcc('Element', null, null)), acc(bcc('Attribute', 'a', 'b')));

    const labels = labelsOfCards(el);
    expect(labels.filter(label => label === 'Entity Type').length).toBe(2);
    expect(labels.filter(label => label === 'Default Value').length).toBe(2);
    expect(labels.filter(label => label === 'Fixed Value').length).toBe(2);
    const entityTypes = Array.from(el.querySelectorAll<HTMLInputElement>('input[placeholder="Entity Type"]'));
    expect(entityTypes.map(input => input.value)).toEqual(['Element', 'Attribute']);
    expect(entityTypes.every(input => input.classList.contains('Modified'))).toBe(true);
  });

  it('shows the BCC fields also when the BCC is only in one of the revisions', () => {
    const el = open(acc(), acc(bcc('Element', null, null)));

    expect(labelsOfCards(el).filter(label => label === 'Entity Type').length).toBe(2);
  });

  it('does not show the BCC fields of an ASCC', () => {
    const ascc = { guid: 'ascc-guid', component: 'ascc', toAsccp: { den: 'Party. Party' }, cardinalityMin: 0, cardinalityMax: 1 };
    const el = open(acc(ascc), acc(ascc));

    expect(labelsOfCards(el)).not.toContain('Entity Type');
  });
});
