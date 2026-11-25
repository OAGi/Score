import { Component, OnInit, inject, ChangeDetectionStrategy } from '@angular/core';
import {Location} from '@angular/common';
import {ActivatedRoute, Router} from '@angular/router';
import {AuthService} from '../../authentication/auth.service';
import {MessageService} from '../domain/message.service';
import {MessageDetails} from '../domain/messageDetails';
import {finalize} from 'rxjs/operators';
import {MatSnackBar} from '@angular/material/snack-bar';
import {Title} from '@angular/platform-browser';
import {setAppTitleIfPresent} from '../../common/app-title.strategy';
import { BasePageComponent } from '../../common/base-page/base-page.component';
import {MatButton} from '@angular/material/button';
import {MatDivider} from '@angular/material/list';
import {MatLabel} from '@angular/material/form-field';
import {MatCard, MatCardContent} from '@angular/material/card';
import { MarkdownComponent } from 'ngx-markdown';
import {MARKDOWN_PROVIDERS} from '../../common/markdown-providers';

@Component({
    selector: 'score-message-view',
    templateUrl: './message-view.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    styleUrls: ['./message-view.component.css'],
    imports: [BasePageComponent, MatButton, MatDivider, MatLabel, MatCard, MatCardContent, MarkdownComponent],
    providers: [MARKDOWN_PROVIDERS]
})
export class MessageViewComponent implements OnInit {
  private location = inject(Location);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private auth = inject(AuthService);
  private snackBar = inject(MatSnackBar);
  private messageService = inject(MessageService);
  private titleService = inject(Title);

  loading: boolean;
  messageId: number;
  message: MessageDetails = new MessageDetails();

  ngOnInit(): void {
    this.loading = true;
    this.route.paramMap.subscribe(params => {
      this.messageId = Number(params.get('messageId'));
      this.messageService.getMessage(this.messageId).pipe(
        finalize(() => {
          this.loading = false;
        })
      ).subscribe(message => {
        this.message = message;
        setAppTitleIfPresent(this.titleService, this.message.subject, 'Message');
      }, err => {
        this.snackBar.open(err?.status === 403 ? 'You do not have access permission.'
          : 'The requested message is unavailable.', '', {duration: 3000});
        this.router.navigateByUrl('/message');
      });
    });
  }

  backToMessages() {
    this.router.navigateByUrl('/message');
  }

  discard() {
    this.loading = true;
    this.messageService.discard(this.messageId).pipe(
      finalize(() => {
        this.loading = false;
      })
    ).subscribe(_ => {
      this.snackBar.open('Discarded', '', {
        duration: 3000,
      });
      this.backToMessages();
    });
  }

}
