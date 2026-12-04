import { MessageListComponent } from './message-list/message-list.component';
import { MessageViewComponent } from './message-view/message-view.component';
import { Routes } from '@angular/router';
import { AuthService } from '../authentication/auth.service';

export const MESSAGE_MANAGEMENT_ROUTES: Routes = [
  {
    path: 'message',
    children: [
      {
        path: '',
        component: MessageListComponent,
        canActivate: [AuthService],
        title: 'Message'
      },
      {
        path: ':messageId',
        component: MessageViewComponent,
        canActivate: [AuthService],
        title: 'Message'
      }
    ]
  }
];
