import { ScoreUser } from '../../authentication/domain/auth';
import { Comment } from './core-component-node';

/** What a comment panel shows: the comments of one reference. */
export interface CommentThread {
  comments: Comment[];
  commentReference: string;
}

/** Shows a comment that another user has posted, if the panel is showing the thread that it was posted to. */
export function receiveCommentEvent(thread: CommentThread | undefined, evt: any): void {
  const { reference, commentId, prevCommentId, text, actor, timestamp } = evt.properties;
  if (!thread?.commentReference || reference?.toUpperCase() !== thread.commentReference.toUpperCase()) {
    return;
  }
  // The comment may already have come with the list that was loaded.
  if (thread.comments.some(e => e.commentId === commentId)) {
    return;
  }

  const comment = new Comment();
  comment.commentId = commentId;
  comment.prevCommentId = prevCommentId;
  comment.text = text;
  comment.created = { who: { loginId: actor } as ScoreUser, when: timestamp };
  comment.timestamp = timestamp;
  comment.isNew = true;

  if (comment.prevCommentId) {
    const idx = thread.comments.findIndex(e => e.commentId === comment.prevCommentId);
    const childrenCnt = thread.comments.filter(e => e.prevCommentId === comment.prevCommentId).length;
    thread.comments.splice(idx + childrenCnt + 1, 0, comment);
  } else {
    thread.comments.push(comment);
  }
}
