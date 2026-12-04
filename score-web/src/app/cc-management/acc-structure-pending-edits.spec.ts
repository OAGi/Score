import { readFileSync } from 'node:fs';
import { join } from 'node:path';

/**
 * The actions that change the structure of an ACC reload the page, which would drop edits that are not saved yet,
 * so their menu items wait until there is nothing to update.
 */
describe.each([
  ['acc-detail', ['setBaseAcc', 'discardBaseAcc', 'createExtensionComponent', 'appendAssociation', 'refactor',
    'ungroup', 'onClickDiscard']],
  ['extension-detail', ['appendAssociation', 'onClickDiscard']],
])('%s structure menu items', (page, actions) => {
  const html = readFileSync(
    join(process.cwd(), `src/app/cc-management/${page}/${page}.component.html`), 'utf8');

  it.each(actions)('%s is disabled while there are unsaved edits', (action) => {
    const buttons = html.split('<button').filter(button => button.includes(`(click)="${action}(`));

    expect(buttons.length).toBeGreaterThan(0);
    for (const button of buttons) {
      const attributes = button.substring(0, button.indexOf('<span'));
      expect(attributes).toMatch(/\[disabled\]="[^"]*isChanged"/);
      expect(attributes).toContain('[matTooltipDisabled]="!isChanged"');
    }
  });
});
