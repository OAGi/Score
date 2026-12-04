package org.oagi.score.gateway.http.api.message_management.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.mail.controller.payload.OwnershipTransferRequestSubject;
import org.oagi.score.gateway.http.api.mail.controller.payload.OwnershipTransferRequestSubject.Type;
import org.oagi.score.gateway.http.api.message_management.repository.MessageCommandRepository;
import org.oagi.score.gateway.http.common.model.ScoreRole;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigInteger;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageCommandServiceTest {

    private static final ScoreUser REQUESTER = new ScoreUser(new UserId(BigInteger.ONE), "asker", "Asker",
            "asker@example.com", true, List.of(ScoreRole.END_USER));
    private static final ScoreUser OWNER = new ScoreUser(new UserId(BigInteger.TWO), "owner", "Owner",
            "owner@example.com", true, List.of(ScoreRole.END_USER));

    private final MessageCommandRepository repository = mock(MessageCommandRepository.class);

    private MessageCommandService service(String webBaseUrl) {
        RepositoryFactory repositoryFactory = mock(RepositoryFactory.class);
        when(repositoryFactory.messageCommandRepository(any())).thenReturn(repository);
        when(repository.createMessages(any(), any(), any(), any())).thenReturn(Map.of());
        MessageCommandService service = new MessageCommandService();
        ReflectionTestUtils.setField(service, "repositoryFactory", repositoryFactory);
        ReflectionTestUtils.setField(service, "sessionService", mock(SessionService.class));
        ReflectionTestUtils.setField(service, "simpMessagingTemplate", mock(SimpMessagingTemplate.class));
        ReflectionTestUtils.setField(service, "webBaseUrl", webBaseUrl);
        ReflectionTestUtils.setField(service, "githubWebBaseUrl", "");
        return service;
    }

    private static final OwnershipTransferRequestSubject BIE = new OwnershipTransferRequestSubject(Type.BIE, "Order [x]",
            "/profile_bie/7", "OAGIS", null, null, null, null, null);

    private String sentBody(String webBaseUrl) {
        service(webBaseUrl).sendOwnershipTransferRequest(REQUESTER, OWNER, BIE, "tok-1", Duration.ofDays(3)).join();
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(repository).createMessages(eq(List.<UserId>of(OWNER.userId())), eq("Request for BIE Ownership Transfer"),
                body.capture(), eq("text/markdown"));
        return body.getValue();
    }

    @Test
    void theMessageSaysWhatTheMailSaysInTheSameOrder() {
        String body = sentBody("https://score.example.com/");

        assertThat(body).startsWith("Hello owner \\(Owner\\),\n\n**asker \\(Asker\\)** requests the ownership transfer of the BIE below.");
        assertThat(body).contains("valid for **3 days**, until **")
                .contains("has to send a new request.")
                .contains("- **BIE**: [Order \\[x\\]](https://score.example.com/profile_bie/7)\n- **Library**: OAGIS\n");
        assertThat(body).endsWith("[Accept the ownership transfer request](https://score.example.com/profile_bie/7/accept-ownership-transfer-request?q=tok-1)");
    }

    @Test
    void aUserIsTheLoginIdWithTheNameInParenthesesWhenThereIsOne() {
        ScoreUser asker = new ScoreUser(new UserId(BigInteger.ONE), "alice", "Alice Kim", "a@example.com", true, List.of());
        ScoreUser owner = new ScoreUser(new UserId(BigInteger.TWO), "bob", " ", "b@example.com", true, List.of());
        service("https://score.example.com").sendOwnershipTransferRequest(asker, owner, BIE, "tok", Duration.ofDays(1)).join();
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(repository).createMessages(any(), any(), body.capture(), any());

        assertThat(body.getValue()).startsWith("Hello bob,\n\n**alice \\(Alice Kim\\)** requests");
    }

    @Test
    void aDetailWithoutAValueIsLeftOut() {
        service("https://score.example.com").sendOwnershipTransferRequest(REQUESTER, OWNER,
                new OwnershipTransferRequestSubject(Type.CORE_COMPONENT, "Party", "/core_component/acc/9", null, "10.12",
                        null, null, null, "ACC"), "tok", Duration.ofDays(1)).join();
        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(repository).createMessages(any(), subject.capture(), body.capture(), any());

        assertThat(subject.getValue()).isEqualTo("Request for Core Component Ownership Transfer");
        assertThat(body.getValue()).contains("- **Core Component**: [Party]").contains("- **Type**: ACC")
                .contains("- **Release**: 10.12").doesNotContain("Library");
    }

    @Test
    void aBiePackageListsItsVersion() {
        service("https://score.example.com").sendOwnershipTransferRequest(REQUESTER, OWNER,
                new OwnershipTransferRequestSubject(Type.BIE_PACKAGE, "Orders", "/bie_package/5", null, null, null,
                        "2026.1", "Spring", null), "tok", Duration.ofDays(1)).join();
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(repository).createMessages(any(), eq("Request for BIE Package Ownership Transfer"), body.capture(), any());

        assertThat(body.getValue()).contains("ownership transfer of the BIE Package below")
                .contains("- **Package Name**: [Orders](https://score.example.com/bie_package/5)\n- **Version ID**: 2026.1\n- **Version Name**: Spring\n");
    }

    @Test
    void theLinkStartsAtTheRootWhenTheAddressOfTheWebApplicationIsNotSet() {
        assertThat(sentBody("")).contains("(/profile_bie/7/accept-ownership-transfer-request?q=tok-1)");
    }
}
