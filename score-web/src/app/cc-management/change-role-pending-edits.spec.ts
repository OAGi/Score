import { readFileSync } from 'node:fs';
import { join } from 'node:path';

/**
 * Change DT and Change ACC reload the page, which would drop edits that are not saved yet, so the menu items wait
 * until there is nothing to update.
 */
describe.each([
  ['bccp', 'changeDt', 'BCCP'],
  ['asccp', 'changeAcc', 'ASCCP'],
])('%s detail %s menu item', (page, action, componentName) => {
  const html = readFileSync(
    join(process.cwd(), `src/app/cc-management/${page}-detail/${page}-detail.component.html`), 'utf8');
  const button = html.substring(html.indexOf(`(click)="${action}(contextMenuItem)"`));
  const attributes = button.substring(0, button.indexOf('<span'));

  it('is disabled while there are changes to update', () => {
    expect(attributes).toContain('[disabled]="!updateDisabled"');
  });

  it('says why in a tooltip', () => {
    expect(attributes).toContain(`matTooltip="You need to update the ${componentName}."`);
    expect(attributes).toContain('[matTooltipDisabled]="updateDisabled"');
  });
});
