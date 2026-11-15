package org.ost.marketplace.ui.views.services.pagination;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.auth.AuthContextService;
import org.ost.marketplace.ui.views.components.PaginationBar;
import org.ost.orchestrator.services.UserProfileService;
import org.ost.orchestrator.spi.SettingsChangeHook;
import org.ost.platform.user.dto.UserSettingsDto;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToIntFunction;

/** Applies the current user's saved page size to registered pagination bars and re-applies it when settings change. */
@Component
@RequiredArgsConstructor
public class SettingsPaginationService implements SettingsChangeHook {

    private final AuthContextService authContextService;
    private final UserProfileService userProfileService;

    private final List<BindingEntry> entries = new CopyOnWriteArrayList<>();

    /** Pairs a pagination bar with one user's settings extractor and refresh callback, so settings changes re-apply the page size. */
    record BindingEntry(Long userId, PaginationBar bar, ToIntFunction<UserSettingsDto> extractor, Runnable refresh) {}

    public void register(@NonNull PaginationBar bar, @NonNull ToIntFunction<UserSettingsDto> extractor, @NonNull Runnable refresh) {
        authContextService.getCurrentUser().ifPresent(user -> {
            bar.setPageSize(extractor.applyAsInt(userProfileService.loadSettings(user.id())));
            entries.add(new BindingEntry(user.id(), bar, extractor, refresh));
            bar.addDetachListener(_ -> unregister(bar));
        });
    }

    public void unregister(@NonNull PaginationBar bar) {
        entries.removeIf(e -> e.bar() == bar);
    }

    @Override
    public void onSettingsChanged(@NonNull Long userId, @NonNull UserSettingsDto settings) {
        entries.stream()
                .filter(e -> e.userId().equals(userId))
                .forEach(e -> e.bar().getUI().ifPresent(ui -> ui.access(() -> {
                    e.bar().setPageSize(e.extractor().applyAsInt(settings));
                    e.refresh().run();
                })));
    }
}
