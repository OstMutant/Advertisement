package org.ost.marketplace.ui.views.main.tabs.users.query;

import com.vaadin.flow.spring.annotation.UIScope;
import lombok.RequiredArgsConstructor;
import org.ost.platform.user.dto.UserFilterDto;
import org.ost.marketplace.ui.query.sort.CustomSort;
import org.ost.marketplace.ui.mappers.UserFilterMapper;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.query.filter.ValidationService;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.marketplace.ui.query.filter.FilterProcessor;
import org.ost.marketplace.ui.query.sort.SortProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import org.springframework.data.domain.Sort;

/** Wires the user filter, sort and status-bar beans; the default sort is most recently updated first. */
@Configuration
@RequiredArgsConstructor
public class UserQueryConfig {

    private final UserFilterMapper filterMapper;
    private final ValidationService<UserFilterDto> validationService;
    private final I18nService i18nService;

    @Bean
    @UIScope
    public FilterProcessor<UserFilterDto> userFilterProcessor() {
        return new FilterProcessor<>(filterMapper, validationService, UserFilterDto.empty());
    }

    @Bean("userSortProcessor")
    @UIScope
    public SortProcessor userSortProcessor() {
        return new SortProcessor(new CustomSort(Sort.by(
                Sort.Order.desc("updatedAt"),
                Sort.Order.desc("createdAt")
        )));
    }

    @Bean
    @Scope("prototype")
    public QueryStatusBar<UserFilterDto> userQueryStatusBar(UserQueryBlock queryBlock) {
        return new QueryStatusBar<>(i18nService, queryBlock, QueryStatusBar.Labels.defaults());
    }
}