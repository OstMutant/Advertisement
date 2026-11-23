package org.ost.marketplace.ui.views.main.tabs.timeline.query;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.ost.marketplace.ui.query.sort.SortFieldMeta;
import org.ost.platform.audit.dto.AuditTimelineItemDto;

import static org.ost.marketplace.services.i18n.I18nKey.TIMELINE_SORT_CREATED_AT;

/** Sort field metadata for the audit timeline; the only sortable column is createdAt. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class TimelineSortMeta {

    public static final SortFieldMeta CREATED_AT = SortFieldMeta.of(AuditTimelineItemDto.Fields.createdAt, TIMELINE_SORT_CREATED_AT);
}
