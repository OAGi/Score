import { TestBed } from '@angular/core/testing';
import { Clipboard } from '@angular/cdk/clipboard';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { BieDiagramDialogComponent } from './bie-diagram-dialog.component';
import { BieListService } from '../bie-list/domain/bie-list.service';
import { PlantUmlService } from '../../common/plantuml-diagram/plantuml.service';

describe('BieDiagramDialogComponent', () => {
  const samplePlantUml = '@startuml\nclass Foo {\n\t+bar: string\n}\n@enduml';

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [BieDiagramDialogComponent],
      providers: [
        provideNoopAnimations(),
        { provide: MAT_DIALOG_DATA, useValue: { topLevelAsbiepId: 42 } },
        { provide: MatDialogRef, useValue: { close: vi.fn() } },
        {
          provide: BieListService,
          useValue: {
            getPlantUml: () => of({ text: samplePlantUml, encodedText: 'encoded' }),
          },
        },
        {
          provide: PlantUmlService,
          useValue: {
            getDiagram: () => of({ body: new Blob(['<svg></svg>'], { type: 'image/svg+xml' }) }),
          },
        },
      ],
    }).compileComponents();
  });

  it('renders a close (X) button via score-dialog-page and fills the dialog width without .container', () => {
    const fixture = TestBed.createComponent(BieDiagramDialogComponent);
    fixture.detectChanges();

    const closeBtn = fixture.nativeElement.querySelector('button.dialog-close') as HTMLButtonElement | null;
    expect(closeBtn).not.toBeNull();
    expect(closeBtn?.textContent?.trim()).toBe('close');
    expect(fixture.nativeElement.querySelector('.container')).toBeNull();
  });

  it('renders PlantUML lines inside <pre> with no intervening whitespace text nodes', () => {
    const fixture = TestBed.createComponent(BieDiagramDialogComponent);
    fixture.detectChanges();

    const component = fixture.componentInstance;
    expect(component.plantUmlLines).toEqual([
      '@startuml',
      'class Foo {',
      '   +bar: string',
      '}',
      '@enduml',
    ]);

    // Switch to the PlantUML tab and verify the rendered <pre>
    const tabs = fixture.nativeElement.querySelectorAll('[role="tab"]') as NodeListOf<HTMLElement>;
    tabs[1].click();
    fixture.detectChanges();

    const pre = fixture.nativeElement.querySelector('pre.plantuml-code') as HTMLPreElement | null;
    expect(pre).not.toBeNull();
    const textNodes = Array.from(pre!.childNodes).filter(n => n.nodeType === Node.TEXT_NODE && (n.textContent ?? '').length > 0);
    expect(textNodes.length).toBe(0);

    const spans = pre!.querySelectorAll('span.plantuml-line');
    expect(spans.length).toBe(5);
    expect(spans[2].textContent).toBe('   +bar: string');
  });

  it('copies the original PlantUML text when the copy button is clicked', () => {
    const fixture = TestBed.createComponent(BieDiagramDialogComponent);
    fixture.detectChanges();

    const copySpy = vi.spyOn(TestBed.inject(Clipboard), 'copy').mockReturnValue(true);
    const snackSpy = vi.spyOn(TestBed.inject(MatSnackBar), 'open');

    const tabs = fixture.nativeElement.querySelectorAll('[role="tab"]') as NodeListOf<HTMLElement>;
    tabs[1].click();
    fixture.detectChanges();

    const copyBtn = fixture.nativeElement.querySelector('button.copy-button') as HTMLButtonElement | null;
    expect(copyBtn).not.toBeNull();
    copyBtn!.click();

    expect(copySpy).toHaveBeenCalledWith(samplePlantUml);
    expect(snackSpy).toHaveBeenCalledWith('Copied to clipboard', '', { duration: 3000 });
  });
});
