package org.oagi.score.gateway.http.api.message_management.service;

import org.oagi.score.gateway.http.common.util.ValidityText;
import org.oagi.score.gateway.http.configuration.WebBaseUrl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.oagi.score.gateway.http.configuration.websocket.WebSocketAuthorizationInterceptor;
import org.oagi.score.gateway.http.api.account_management.model.UserId;
import org.oagi.score.gateway.http.api.message_management.model.MessageId;
import org.oagi.score.gateway.http.api.mail.controller.payload.OwnershipTransferRequestSubject;
import org.oagi.score.gateway.http.api.message_management.repository.MessageCommandRepository;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.oagi.score.gateway.http.configuration.security.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Service
@Transactional
public class MessageCommandService {

    @Autowired
    private RepositoryFactory repositoryFactory;

    private MessageCommandRepository command(ScoreUser requester) {
        return repositoryFactory.messageCommandRepository(requester);
    }

    @Autowired
    private SessionService sessionService;

    @Autowired
    private SimpMessagingTemplate simpMessagingTemplate;

    @Value("${score.web-base-url:}")
    private String webBaseUrl;

    @Value("${score.integration.github.web-base-url:}")
    private String githubWebBaseUrl;

    private static final Logger logger = LoggerFactory.getLogger(MessageCommandService.class);

    private final Clock clock = Clock.systemDefaultZone();

    /**
     * Leaves the request to transfer the ownership of something in the messages of its owner, as the mail of the request says it
     * and with the same link (the same token), since the owner may not read the mail. It is independent of the mail: the caller
     * sends either, or both at once. It does not fail the caller: a failure is logged.
     */
    public CompletableFuture<Map<UserId, MessageId>> sendOwnershipTransferRequest(
            ScoreUser requester, ScoreUser owner, OwnershipTransferRequestSubject subject,
            String requestToken, Duration validFor) {
        // Without the address of the web application, a link that starts at the root still works inside the application.
        String subjectLink = WebBaseUrl.resolve(webBaseUrl, githubWebBaseUrl) + subject.path();
        String link = subjectLink + "/accept-ownership-transfer-request?q=" + requestToken;
        String sender = "**" + escapeMarkdown(label(requester)) + "**";
        String noun = switch (subject.type()) {
            case BIE -> "BIE";
            case BIE_PACKAGE -> "BIE Package";
            case CORE_COMPONENT -> "core component";
        };

        // The details, as the mail lists them: the name that links to the page, then the rest.
        Map<String, String> details = new LinkedHashMap<>();
        switch (subject.type()) {
            case BIE -> {
                details.put("Library", subject.library());
                details.put("Release", subject.release());
            }
            case BIE_PACKAGE -> {
                details.put("Version ID", subject.versionId());
                details.put("Version Name", subject.versionName());
            }
            case CORE_COMPONENT -> {
                details.put("Type", subject.coreComponentType());
                details.put("Library", subject.library());
                details.put("Release", subject.release());
            }
        }
        String nameLabel = switch (subject.type()) {
            case BIE -> "BIE";
            case BIE_PACKAGE -> "Package Name";
            case CORE_COMPONENT -> "Core Component";
        };

        StringBuilder body = new StringBuilder();
        body.append("Hello ").append(escapeMarkdown(label(owner))).append(",\n\n")
                .append(sender).append(" requests the ownership transfer of the ").append(noun)
                .append(" below. Click the link below to accept this request.\n\n")
                .append("This request is valid for **").append(ValidityText.describe(validFor)).append("**, until **")
                .append(ValidityText.until(clock.instant(), validFor, clock.getZone())).append("**. After that, the link expires and ")
                .append(sender).append(" has to send a new request.\n\n")
                .append("- **").append(nameLabel).append("**: [").append(escapeMarkdown(subject.name()))
                .append("](").append(subjectLink).append(")\n");
        details.forEach((label, value) -> {
            if (value != null && !value.isBlank()) {
                body.append("- **").append(label).append("**: ").append(escapeMarkdown(value)).append("\n");
            }
        });
        body.append("\n[Accept the ownership transfer request](").append(link).append(")");

        return asyncSendMessage(requester, List.of(owner.userId()),
                "Request for " + titleCase(noun) + " Ownership Transfer", body.toString(), "text/markdown")
                .whenComplete((ids, failure) -> {
                    if (failure != null) {
                        logger.warn("The ownership transfer request was not left in the messages of {}: {}",
                                owner.username(), failure.getMessage(), failure);
                    }
                });
    }

    /** The login ID, followed by the name in parentheses when the user has one: {@code alice (Alice Kim)}. */
    private static String label(ScoreUser user) {
        String name = user.name();
        return (name == null || name.isBlank()) ? user.username() : user.username() + " (" + name.trim() + ")";
    }

    private static String titleCase(String text) {
        return Arrays.stream(text.split(" ")).map(word -> word.isEmpty() ? word
                        : Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(Collectors.joining(" "));
    }

    private static String escapeMarkdown(String text) {
        return text == null ? "" : text.replaceAll("([\\\\`*_\\[\\]<>()])", "\\\\$1");
    }

    @Async
    @Transactional
    public CompletableFuture<Map<UserId, MessageId>> asyncSendMessage(ScoreUser requester,
                                                                      Collection<UserId> recipientIdList,
                                                                      String subject,
                                                                      String body,
                                                                      String bodyContentType) {
        return CompletableFuture.supplyAsync(() -> {
            Map<UserId, MessageId> messageIdMap = command(requester).createMessages(
                    recipientIdList, subject, body, bodyContentType);
            for (Map.Entry<UserId, MessageId> resp : messageIdMap.entrySet()) {
                Map<String, String> properties = new HashMap();
                properties.put("messageId", resp.getValue().toString());

                ScoreUser recipient = sessionService.getScoreUserByUserId(resp.getKey());
                simpMessagingTemplate.convertAndSend(WebSocketAuthorizationInterceptor.messageTopicOf(recipient.username()), properties);
            }
            return messageIdMap;
        });
    }

    public boolean discard(ScoreUser requester, MessageId messageId) {

        return discard(requester, Arrays.asList(messageId)) == 1;
    }

    public int discard(ScoreUser requester, Collection<MessageId> messageIdList) {
        if (messageIdList == null || messageIdList.isEmpty()) {
            return 0;
        }

        int numOfDeletedRecords = command(requester).deleteMessages(messageIdList);

        Map<String, String> properties = new HashMap();
        if (messageIdList.size() == 1) {
            properties.put("messageId", messageIdList.iterator().next().toString());
        } else {
            properties.put("messageIdList", messageIdList.stream()
                    .map(e -> e.toString()).collect(Collectors.joining(", ")));
        }
        simpMessagingTemplate.convertAndSend(WebSocketAuthorizationInterceptor.messageTopicOf(requester.username()), properties);

        return numOfDeletedRecords;
    }
}
