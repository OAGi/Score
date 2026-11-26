package org.oagi.score.gateway.http.api.message_management.service;

import org.oagi.score.gateway.http.common.model.SpellingCorrectedResult;
import org.oagi.score.gateway.http.common.filter.SpellingCorrectingSearch;
import org.oagi.score.gateway.http.api.cc_management.service.ComponentWordDictionary;
import org.oagi.score.gateway.http.configuration.websocket.WebSocketAuthorizationInterceptor;
import org.oagi.score.gateway.http.api.message_management.model.MessageDetailsRecord;
import org.oagi.score.gateway.http.api.message_management.model.MessageId;
import org.oagi.score.gateway.http.api.message_management.model.MessageListEntryRecord;
import org.oagi.score.gateway.http.api.message_management.repository.MessageQueryRepository;
import org.oagi.score.gateway.http.api.message_management.repository.criteria.MessageListFilterCriteria;
import org.oagi.score.gateway.http.common.model.PageRequest;
import org.oagi.score.gateway.http.common.model.ResultAndCount;
import org.oagi.score.gateway.http.common.model.ScoreUser;
import org.oagi.score.gateway.http.common.repository.jooq.RepositoryFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class MessageQueryService {

    private final SpellingCorrectingSearch spellingCorrectingSearch = new SpellingCorrectingSearch();

    @Autowired
    private ComponentWordDictionary componentWordDictionary;

    @Autowired
    private RepositoryFactory repositoryFactory;

    private MessageQueryRepository query(ScoreUser requester) {
        return repositoryFactory.messageQueryRepository(requester);
    }

    @Autowired
    private SimpMessagingTemplate simpMessagingTemplate;

    public int countOfUnreadMessages(ScoreUser requester) {
        return query(requester).getCountOfUnreadMessages(
                requester.userId(), Collections.emptyList());
    }

    // Reading a message marks it as read, so this cannot run in the read-only transaction of the class.
    @Transactional
    public MessageDetailsRecord getMessageDetails(ScoreUser requester, MessageId messageId) {

        MessageDetailsRecord messageDetails = query(requester).getMessageDetails(
                requester.userId(), messageId);

        Map<String, String> properties = new HashMap();
        properties.put("messageId", messageId.toString());
        simpMessagingTemplate.convertAndSend(WebSocketAuthorizationInterceptor.messageTopicOf(requester.username()), properties);

        return messageDetails;
    }

    public ResultAndCount<MessageListEntryRecord> getMessageList(
            ScoreUser requester, MessageListFilterCriteria filterCriteria, PageRequest pageRequest) {

        if (requester == null) {
            return new ResultAndCount<>(Collections.emptyList(), 0);
        }

        return query(requester).getMessageList(
                requester.userId(), filterCriteria, pageRequest);
    }

    /**
     * Like {@link #getMessageList}, but when the subject search finds nothing, the list is searched again with its
     * spelling corrected, see {@link SpellingCorrectingSearch}.
     */
    public SpellingCorrectedResult<MessageListEntryRecord> getMessageListCorrectingSpelling(
            ScoreUser requester, MessageListFilterCriteria filterCriteria, PageRequest pageRequest) {

        return spellingCorrectingSearch.search(
                getMessageList(requester, filterCriteria, pageRequest), filterCriteria.subject(),
                term -> getMessageList(requester, filterCriteria.withSubject(term), pageRequest),
                () -> query(requester).getDistinctMessageSubjectList(),
                () -> componentWordDictionary.get(requester));
    }
}
