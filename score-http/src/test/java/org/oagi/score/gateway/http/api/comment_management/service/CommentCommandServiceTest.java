package org.oagi.score.gateway.http.api.comment_management.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.oagi.score.gateway.http.api.comment_management.model.CommentId;
import org.oagi.score.gateway.http.api.comment_management.model.CommentRecord;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.model.event.CcEvent;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CommentCommandServiceTest {

    @Test
    void tellsWhichThreadANewCommentIsOf() {
        RepositoryFactory repositories = mock(RepositoryFactory.class, RETURNS_DEEP_STUBS);
        SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
        ScoreUser requester = mock(ScoreUser.class);
        CommentId commentId = new CommentId(BigInteger.ONE);
        when(repositories.commentCommandRepository(requester).create("ACC-7", "hello", null)).thenReturn(commentId);
        CommentRecord comment = mock(CommentRecord.class, RETURNS_DEEP_STUBS);
        when(repositories.commentQueryRepository(requester).getCommentByCommentId(commentId)).thenReturn(comment);
        CommentCommandService service = new CommentCommandService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositories);
        ReflectionTestUtils.setField(service, "simpMessagingTemplate", messaging);

        service.postComments(requester, "ACC-7", "hello", null);

        ArgumentCaptor<CcEvent> event = ArgumentCaptor.forClass(CcEvent.class);
        verify(messaging).convertAndSend(eq("/topic/acc/7"), event.capture());
        assertThat(event.getValue().getProperties()).containsEntry("reference", "ACC-7");
    }
}
