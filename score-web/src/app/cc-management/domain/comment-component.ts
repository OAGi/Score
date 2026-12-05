import { MatSidenav } from '@angular/material/sidenav';
import { Observable, Subscription } from 'rxjs';
import { CcAccNodeInfo, CcAsccpNodeInfo, CcBccpNodeInfo, CcDtNodeInfo, CcDtScNodeInfo, CcNodeInfo, Comment } from './core-component-node';
import { CcNodeService } from './core-component-node.service';
import { receiveCommentEvent } from './receive-comment-event';

/** What a comment panel needs to show the comments that others post to a thread that its page does not listen to. */
export interface CommentTopics {
  /** Listens to a WebSocket destination until the subscription is dropped. */
  watch(destination: string): Observable<{ body: string }>;
  /** The destination that the page itself listens to: its events are already handled by the page. */
  pageTopic(): string;
  currentUser(): string;
}

/** The WebSocket destination that the server sends the events of a comment reference to, e.g. `/topic/bccp/12`. */
export function commentTopic(reference: string): string {
  const parts = reference.split(/(?<=\D)-(?=\d)/);
  return '/topic/' + parts[0].toLowerCase() + '/' + parts[1];
}

export class CommentControl {
  private threadSubscription: Subscription;

  constructor(
    private sidenav: MatSidenav,
    private service: CcNodeService,
    private topics?: CommentTopics,
  ) {
    // An outside click closes the drawer without closeCommentSlide().
    sidenav.closedStart?.subscribe(() => this.stopWatching());
  }

  comments: Comment[] = [];
  commentMessage: string = null;
  commentReference: string = null;
  replyCommentId: number = null;
  replyMessage: string = null;
  replyOpened = false;

  /* For type casting of detail property */
  isAccDetail(detail: CcNodeInfo): boolean {
    return (detail !== undefined) && (detail.type.toUpperCase() === 'ACC');
  }

  asAccDetail(detail: CcNodeInfo): CcAccNodeInfo {
    return detail as CcAccNodeInfo;
  }

  isAsccpDetail(detail: CcNodeInfo): boolean {
    return (detail !== undefined) && (detail.type.toUpperCase() === 'ASCCP');
  }

  asAsccpDetail(detail: CcNodeInfo): CcAsccpNodeInfo {
    return detail as CcAsccpNodeInfo;
  }

  isBccpDetail(detail: CcNodeInfo): boolean {
    return (detail !== undefined) && (detail.type.toUpperCase() === 'BCCP');
  }

  asBccpDetail(detail: CcNodeInfo): CcBccpNodeInfo {
    return detail as CcBccpNodeInfo;
  }

  isDtDetail(detail: CcNodeInfo): boolean {
    return (detail !== undefined) && (detail.type.toUpperCase() === 'DT');
  }

  asDtDetail(detail: CcNodeInfo): CcDtNodeInfo {
    return detail as CcDtNodeInfo;
  }

  isDtScDetail(detail: CcNodeInfo): boolean {
    return (detail !== undefined) && (detail.type.toUpperCase() === 'DT_SC');
  }

  asDtScDetail(detail: CcNodeInfo): CcDtScNodeInfo {
    return detail as CcDtScNodeInfo;
  }

  toggleCommentSlide(type: string, detail: CcNodeInfo): void {
    if (!detail) {
      return;
    }
    switch (type.toUpperCase()) {
      case 'ACC':
        this.commentReference = type + '-' + this.asAccDetail(detail).manifestId;
        break;
      case 'ASCC':
        this.commentReference = type + '-' + this.asAsccpDetail(detail).ascc.manifestId;
        break;
      case 'ASCCP':
        this.commentReference = type + '-' + this.asAsccpDetail(detail).asccp.manifestId;
        break;
      case 'BCC':
        this.commentReference = type + '-' + this.asBccpDetail(detail).bcc.manifestId;
        break;
      case 'BCCP':
        this.commentReference = type + '-' + this.asBccpDetail(detail).bccp.manifestId;
        break;
      case 'DT':
        this.commentReference = type + '-' + this.asDtDetail(detail).manifestId;
        break;
      case 'DT_SC':
        this.commentReference = type + '-' + this.asDtScDetail(detail).manifestId;
        break;
      default:
        return;
    }

    if (this.sidenav.opened) {
      this.closeCommentSlide();
    } else {
      // An outside click closes the drawer without closeCommentSlide(), so a reply or a draft may be left over.
      this.resetInputs();
      this.watchThread(this.commentReference);
      this.service.getComments(this.commentReference).subscribe(comments => {
        this.comments = comments;
        this.sidenav.open();
      });
    }
  }

  closeCommentSlide() {
    if (!this.sidenav || !this.sidenav.opened) {
      return;
    }

    this.stopWatching();
    this.comments = [];
    this.commentReference = null;
    this.resetInputs();

    this.sidenav.close();
  }

  /**
   * Shows the comments that other users post to the open thread. The page listens to the thread of its root component,
   * so the thread of another node needs a subscription of its own, for as long as the panel is open.
   */
  private watchThread(reference: string) {
    this.stopWatching();
    if (!this.topics || commentTopic(reference).toLowerCase() === this.topics.pageTopic().toLowerCase()) {
      return;
    }
    this.threadSubscription = this.topics.watch(commentTopic(reference)).subscribe(message => {
      const data = JSON.parse(message.body);
      if (data.action === 'AddComment' && data.properties.actor !== this.topics.currentUser()) {
        receiveCommentEvent(this, data);
      }
    });
  }

  /** Stops listening to the thread of a node, when the panel is closed or the page is left. */
  stopWatching() {
    this.threadSubscription?.unsubscribe();
    this.threadSubscription = undefined;
  }

  private resetInputs() {
    this.commentMessage = null;
    this.replyCommentId = null;
    this.replyMessage = null;
    this.replyOpened = false;
  }

  openReply(comment: Comment) {
    this.replyCommentId = comment.commentId;
    this.replyMessage = null;
    this.replyOpened = true;
  }

  closeReply() {
    this.replyMessage = null;
    this.replyCommentId = null;
    this.replyOpened = false;
  }

  /** Whether the text has something besides white space; a blank comment, reply or edit is not posted. */
  hasText(text?: string | null): boolean {
    return !!text?.trim();
  }

  addComment(comment?: Comment) {
    let targetComment = null;
    let message = this.commentMessage;
    if (comment) {
      targetComment = comment.prevCommentId ? comment.prevCommentId : comment.commentId;
      message = this.replyMessage;
    }
    if (!this.hasText(message)) {
      return;
    }

    this.service.postComment(this.commentReference, message, targetComment).subscribe(_ => {
      this.service.getComments(this.commentReference).subscribe(comments => {
        this.comments = comments;
        if (this.commentReference && this.replyCommentId && this.replyMessage.length > 0) {
          this.closeReply();
        } else {
          this.commentMessage = '';
        }
      });
    });
  }

  cancelEditComment(comment: Comment) {
    comment.textTemp = comment.text;
    comment.isEditing = false;
  }

  openEditComment(comment: Comment) {
    comment.textTemp = comment.text;
    comment.isEditing = true;
  }

  editComment(comment: Comment) {
    if (!this.hasText(comment.textTemp)) {
      return;
    }
    this.service.editComment(comment.commentId, comment.textTemp).subscribe(_ => {
      comment.text = comment.textTemp;
      comment.isEditing = false;
    });
  }

  deleteComment(comment: Comment) {
    this.service.deleteComment(comment).subscribe(_ => {
      this.service.getComments(this.commentReference).subscribe(comments => {
        this.comments = comments;
      });
    });
  }
}
