package org.ost.marketplace.ui.mappers;

import org.mapstruct.Mapper;
import org.ost.marketplace.ui.query.filter.FilterMapper;
import org.mapstruct.MappingTarget;
import org.ost.platform.user.dto.UserFilterDto;

/** MapStruct mapper that copies and updates user filter state. */
@Mapper(componentModel = "spring")
public interface UserFilterMapper extends FilterMapper<UserFilterDto> {

    void update(@MappingTarget UserFilterDto target, UserFilterDto source);

    UserFilterDto copy(UserFilterDto source);
}
