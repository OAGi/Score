import { of, Subject } from 'rxjs';
import { CommentControl, commentTopic } from './comment-component';

/** A comment, reply or edit with nothing but white space is not posted. */
describe('CommentControl blank text', () => {
  const create = () => {
    const service = { postComment: vi.fn(() => of(null)), getComments: () => of([]), editComment: vi.fn(() => of(null)) };
    const control = new CommentControl({} as never, service as never);
    control.commentReference = 'ACC-1';
    return { control: control as CommentControl, service };
  };

  it.each([null, undefined, '', '   ', '\n\t'])('hasText is false for %j', text => {
    expect(create().control.hasText(text)).toBe(false);
  });

  it('posts nothing for a blank comment', () => {
    const { control, service } = create();
    control.commentMessage = '   ';
    control.addComment();
    expect(service.postComment).not.toHaveBeenCalled();
  });

  it('posts nothing for an untouched comment box or a blank reply', () => {
    const { control, service } = create();
    control.addComment();
    control.replyMessage = ' ';
    control.addComment({ commentId: 1 } as never);
    expect(service.postComment).not.toHaveBeenCalled();
  });

  it('posts a comment with text', () => {
    const { control, service } = create();
    control.commentMessage = 'hello';
    control.addComment();
    expect(service.postComment).toHaveBeenCalledWith('ACC-1', 'hello', null);
  });

  it('does not save an edit that is blank', () => {
    const { control, service } = create();
    control.editComment({ commentId: 1, textTemp: '  ' } as never);
    expect(service.editComment).not.toHaveBeenCalled();
  });
});

/** An outside click closes the drawer without closeCommentSlide(), so the next reference must start clean. */
describe('CommentControl reopened after an outside click', () => {
  it('drops the reply and the draft of the reference that was open before', () => {
    const sidenav = { opened: false, open: vi.fn(), close: vi.fn() };
    const control = new CommentControl(sidenav as never, { getComments: () => of([]) } as never);
    control.commentMessage = 'draft';
    control.openReply({ commentId: 1 } as never);
    control.replyMessage = 'reply draft';

    control.toggleCommentSlide('ACC', { type: 'ACC', manifestId: 2 } as never);

    expect(control.commentReference).toBe('ACC-2');
    expect(control.replyOpened).toBe(false);
    expect([control.commentMessage, control.replyCommentId, control.replyMessage]).toEqual([null, null, null]);
    expect(sidenav.open).toHaveBeenCalled();
  });
});

/** The comments that other users post to the thread of a child node while its panel is open. */
describe('CommentControl live comments of a child node', () => {
  const event = (reference: string, commentId: number, actor = 'bob') => ({
    body: JSON.stringify({ action: 'AddComment', properties: { reference, commentId, text: 'hi', actor, timestamp: 1 } })
  });

  const create = (pageTopic = '/topic/acc/1') => {
    const topics = new Map<string, Subject<{ body: string }>>();
    const unsubscribed: string[] = [];
    const closedStart = new Subject<void>();
    const sidenav = { opened: false, open: vi.fn(() => sidenav.opened = true), close: vi.fn(() => sidenav.opened = false), closedStart };
    const watch = vi.fn((destination: string) => {
      const subject = new Subject<{ body: string }>();
      topics.set(destination, subject);
      return new (class {
        subscribe(next: (m: { body: string }) => void) {
          const subscription = subject.subscribe(next);
          return { unsubscribe: () => { unsubscribed.push(destination); subscription.unsubscribe(); } };
        }
      })();
    });
    const control = new CommentControl(sidenav as never, { getComments: () => of([]) } as never,
      { watch: watch as never, pageTopic: () => pageTopic, currentUser: () => 'alice' });
    return { control, topics, watch, sidenav, unsubscribed, closedStart };
  };

  it('names the topic as the server does', () => {
    expect(commentTopic('BCCP-12')).toBe('/topic/bccp/12');
    expect(commentTopic('DT_SC-5')).toBe('/topic/dt_sc/5');
    expect(commentTopic('ASCC-7')).toBe('/topic/ascc/7');
  });

  it('shows a comment of another user in the open panel of a child node', () => {
    const { control, topics, watch } = create();
    control.toggleCommentSlide('BCCP', { type: 'BCCP', bccp: { manifestId: 7 } } as never);

    expect(watch).toHaveBeenCalledWith('/topic/bccp/7');
    topics.get('/topic/bccp/7').next(event('BCCP-7', 100));
    expect(control.comments.map(c => c.commentId)).toEqual([100]);
    expect(control.comments[0].isNew).toBe(true);
  });

  it('shows a comment once, and not the one of the user or of another thread', () => {
    const { control, topics } = create();
    control.toggleCommentSlide('BCCP', { type: 'BCCP', bccp: { manifestId: 7 } } as never);

    const topic = topics.get('/topic/bccp/7');
    topic.next(event('BCCP-7', 100));
    topic.next(event('BCCP-7', 100));
    topic.next(event('BCCP-7', 101, 'alice'));
    topic.next(event('BCCP-8', 102));
    expect(control.comments.map(c => c.commentId)).toEqual([100]);
  });

  it('does not subscribe to the thread of the root component, which the page handles', () => {
    const { control, watch } = create('/topic/acc/1');
    control.toggleCommentSlide('ACC', { type: 'ACC', manifestId: 1 } as never);

    expect(watch).not.toHaveBeenCalled();
  });

  it('stops listening when the panel is closed, also by a click outside of it', () => {
    const { control, sidenav, unsubscribed, closedStart } = create();
    control.toggleCommentSlide('BCCP', { type: 'BCCP', bccp: { manifestId: 7 } } as never);
    control.toggleCommentSlide('BCCP', { type: 'BCCP', bccp: { manifestId: 7 } } as never);
    expect(sidenav.close).toHaveBeenCalled();
    expect(unsubscribed).toEqual(['/topic/bccp/7']);

    control.toggleCommentSlide('ASCCP', { type: 'ASCCP', asccp: { manifestId: 3 } } as never);
    closedStart.next();
    expect(unsubscribed).toEqual(['/topic/bccp/7', '/topic/asccp/3']);
  });

  it('stops listening when the page is left', () => {
    const { control, unsubscribed } = create();
    control.toggleCommentSlide('DT_SC', { type: 'DT_SC', manifestId: 9 } as never);
    control.stopWatching();

    expect(unsubscribed).toEqual(['/topic/dt_sc/9']);
  });
});
