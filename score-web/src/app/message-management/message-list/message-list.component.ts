import { ChangeDetectionStrategy, Component, inject, viewChild } from '@angular/core';
import { SelectionModel } from '@angular/cdk/collections';
import { HttpParams } from '@angular/common/http';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MessageListEntry } from '../domain/messageDetails';
import { MessageService } from '../domain/message.service';
import { ConfirmDialogService } from '../../common/confirm-dialog/confirm-dialog.service';
import { createTableColumns, defineTable, ScoreTableViewComponent } from '../../common/score-table';
import { CompactRecord, memoizeRow } from '../../common/record-compact-row';
import { ListPageComponent } from '../../common/list-page/list-page.component';
import { ResponsiveButtonComponent } from '../../common/responsive-button/responsive-button.component';
import { ScoreTableViewComponent as ScoreTableViewComponent_1 } from '../../common/score-table/score-table-view.component';
import { MatColumnDef, MatCellDef, MatCell } from '@angular/material/table';
import { ScoreColumnDefDirective, ScoreCellDefDirective, ScoreCellDirective } from '../../common/score-table/score-column-def.directive';
import { RouterLink } from '@angular/router';
import { ScoreCompactDefDirective } from '../../common/score-table/score-compact-def.directive';
import { RecordCompactRowComponent } from '../../common/record-compact-row/record-compact-row.component';
import { DatePipe } from '@angular/common';

const MESSAGE_TABLE = defineTable({
  storageKey: 'TableColumns-MessagePage',
  columns: [
    { id: 'subject', label: 'Subject', width: 0, sortable: true },
    { id: 'timestamp', label: 'Created On', header: 'Created on', width: 160, sortable: true },
  ],
  defaultSort: { active: 'timestamp', direction: 'desc' },
  search: { key: 'subject', placeholder: 'Search by Subject' },
  filters: [
    // The URL has always called the senders `senderUsernameList`, the endpoint `senderLoginIds`.
    { type: 'updater', key: 'senderUsernameList', httpParam: 'senderLoginIds', label: 'Sender' },
    { type: 'dateRange', key: 'createdDate', label: 'Created', httpParam: 'createdOn' },
  ],
});

@Component({
  changeDetection: ChangeDetectionStrategy.Eager,
  imports: [ListPageComponent, ResponsiveButtonComponent, ScoreTableViewComponent_1, MatColumnDef, ScoreColumnDefDirective, MatCellDef, ScoreCellDefDirective, MatCell, ScoreCellDirective, RouterLink, ScoreCompactDefDirective, RecordCompactRowComponent, DatePipe],
  selector: 'score-message-list',
  styleUrl: './message-list.component.css',
  templateUrl: './message-list.component.html'
})
export class MessageListComponent {
  private service = inject(MessageService);
  private confirmDialogService = inject(ConfirmDialogService);
  private snackBar = inject(MatSnackBar);

  /** What the compact row shows of a message: made once for a row. */
  readonly compactRecord = memoizeRow((message: MessageListEntry): CompactRecord => ({
    title: message.subject,
    titleStrong: !message.read,
    titleMuted: message.read,
    link: '/message/' + message.messageId,
    updated: message.created ? { when: message.created.when, by: message.created.who?.loginId, label: 'Created' } : undefined
  }));

  readonly columns = createTableColumns(MESSAGE_TABLE);
  readonly view = viewChild.required<ScoreTableViewComponent<MessageListEntry>>(ScoreTableViewComponent);
  selection = new SelectionModel<number>(true, []);

  readonly load = (params: HttpParams) => this.service.getMessageList(params);
  readonly rowKey = (row: MessageListEntry) => row.messageId;

  discard() {
    const messageIds = this.selection.selected;
    const dialogConfig = this.confirmDialogService.newConfig();
    dialogConfig.data.header = 'Discard ' + (messageIds.length > 1 ? 'Messages' : 'Message') + '?';
    dialogConfig.data.content = [
      'Are you sure you want to discard selected ' + (messageIds.length > 1 ? 'messages' : 'message') + '?',
      'The ' + (messageIds.length > 1 ? 'messages' : 'message') + ' will be permanently removed.'
    ];
    dialogConfig.data.action = 'Discard';

    this.confirmDialogService.open(dialogConfig).afterClosed()
      .subscribe(result => {
        if (result) {
          this.service.delete(...messageIds).subscribe(_ => {
            this.snackBar.open('Discarded', '', {
              duration: 3000,
            });
            this.selection.clear();
            this.view().reload();
          });
        }
      });
  }
}
