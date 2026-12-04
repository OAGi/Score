import { receiveCommentEvent } from './receive-comment-event';

describe('receiveCommentEvent', () => {
  const event = (commentId: number, prevCommentId: number = null, reference = 'ACC-1') =>
    ({ properties: { reference, commentId, prevCommentId, text: 'hello', actor: 'other', timestamp: '2026-11-26T10:00:00' } });
  const thread = (...comments: any[]) => ({ commentReference: 'ACC-1', comments });

  it('adds a new comment, marked as new, with who posted it', () => {
    const shown = thread();

    receiveCommentEvent(shown, event(5, null, 'acc-1'));

    expect(shown.comments).toHaveLength(1);
    expect(shown.comments[0].created.who.loginId).toBe('other');
    expect(shown.comments[0].isNew).toBe(true);
  });

  it('puts a reply after the earlier replies of its comment', () => {
    const shown = thread({ commentId: 1 }, { commentId: 2, prevCommentId: 1 }, { commentId: 3 });

    receiveCommentEvent(shown, event(4, 1));

    expect(shown.comments.map(e => e.commentId)).toEqual([1, 2, 4, 3]);
  });

  it('does not add a comment that the list already has', () => {
    const shown = thread({ commentId: 5 });

    receiveCommentEvent(shown, event(5));

    expect(shown.comments).toHaveLength(1);
  });

  it.each(['ASCC-1', null])('ignores a comment of another thread while the panel shows %s', commentReference => {
    const shown = { commentReference, comments: [] as any[] };

    receiveCommentEvent(shown, event(5));

    expect(shown.comments).toEqual([]);
  });
});
