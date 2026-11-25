import { Injectable, inject } from '@angular/core';
import {HttpClient, HttpParams} from '@angular/common/http';
import {Observable} from 'rxjs';
import {MessageDetails, MessageListEntry} from './messageDetails';
import {map} from 'rxjs/operators';
import {PageResponse} from '../../basis/basis';

@Injectable({providedIn: 'root'})
export class MessageService {
  private http = inject(HttpClient);

  getCountOfUnreadMessages(): Observable<number> {
    return this.http.get<number>('/api/messages/count-of-unread');
  }

  getMessage(messageId: number): Observable<MessageDetails> {
    return this.http.get<MessageDetails>('/api/messages/' + messageId)
        .pipe(map((resp: MessageDetails) => {
          resp.created.when = new Date(resp.created.when);
          return resp;
        }));
  }

  discard(messageId: number): Observable<any> {
    return this.http.delete('/api/messages/' + messageId);
  }

  getMessageList(params: HttpParams): Observable<PageResponse<MessageListEntry>> {
    return this.http.get<PageResponse<MessageListEntry>>('/api/messages', {params}).pipe(
        map((res: PageResponse<MessageListEntry>) => ({
          ...res,
          list: res.list.map(elm => ({
            ...elm,
            created: {
              ...elm.created,
              when: new Date(elm.created.when),
            }
          }))
        }))
    );
  }

  delete(...messageIdList): Observable<any> {
    if (messageIdList.length === 1) {
      return this.http.delete('/api/messages/' + messageIdList[0]);
    } else {
      return this.http.delete<any>('/api/messages', {
        body: {
          messageIdList
        }
      });
    }
  }
}
