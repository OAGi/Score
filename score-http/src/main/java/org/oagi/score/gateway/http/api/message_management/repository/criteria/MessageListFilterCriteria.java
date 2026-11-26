package org.oagi.score.gateway.http.api.message_management.repository.criteria;

import lombok.With;
import org.oagi.score.gateway.http.common.model.DateRangeCriteria;

import java.util.Collection;

public record MessageListFilterCriteria(@With String subject,
                                        Collection<String> senderLoginIdSet,
                                        DateRangeCriteria createdTimestampRange) {

}
