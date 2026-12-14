package org.ost.marketplace.ui.views.utils;

import com.vaadin.flow.component.html.Span;
import lombok.NoArgsConstructor;
import lombok.NonNull;

import static lombok.AccessLevel.PRIVATE;

/** Builds the badge that marks an entry created through the REST API. */
@NoArgsConstructor(access = PRIVATE)
public final class CreationChannelBadgeUtil {

    public static Span build(@NonNull String label) {
        Span badge = new Span(label);
        badge.addClassName("creation-channel-badge");
        return badge;
    }
}
