import { of } from 'rxjs';
import { AccountCreateComponent } from './account-create.component';

describe('AccountCreateComponent', () => {
  it('should be defined', () => {
    expect(AccountCreateComponent).toBeTruthy();
  });

  it.each([
    ['OAGIS', false],
    [' Oagis ', false],
    ['   ', false],
    ['oagis2', true],
  ])('enables Create for the Login ID "%s": %s', (loginId, enabled) => {
    const component = Object.create(AccountCreateComponent.prototype) as any;
    component.service = { getAccountNames: () => of(['oagis']) };
    component.snackBar = { open: vi.fn() };

    component.changeLogin(loginId);

    expect(component.enable).toBe(enabled);
  });
});
