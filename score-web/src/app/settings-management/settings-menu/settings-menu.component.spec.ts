import { TestBed } from '@angular/core/testing';
import { SettingsMenuComponent } from './settings-menu.component';
import { AuthService } from '../../authentication/auth.service';

describe('SettingsMenuComponent', () => {
  function create(active: string | null): SettingsMenuComponent {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [{ provide: AuthService, useValue: { isAdmin: () => true } }]
    });
    const component = TestBed.runInInjectionContext(() => new SettingsMenuComponent());
    component.active = active;
    return component;
  }

  it('highlights Application settings on each of its pages only', () => {
    expect(create('ApplicationSettings:smtp').applicationSettingsActive).toBe(true);
    expect(create('Preferences').applicationSettingsActive).toBe(false);
    expect(create(null).applicationSettingsActive).toBe(false);
  });

  it('lists the application-settings pages, with the mail templates under the SMTP settings', () => {
    const items = create(null).applicationSettingsItems;
    expect(items.map(i => i.key))
      .toEqual(['features', 'smtp', 'mail-templates', 'filename-expressions', 'web-page']);
    expect(items.filter(i => i.indent).map(i => i.key)).toEqual(['mail-templates']);
  });
});
