package org.ost.marketplace.ui.views.components.overlay;

import com.vaadin.flow.data.binder.Binder;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.*;
import lombok.extern.slf4j.Slf4j;
import org.ost.marketplace.ui.dto.EditDto;
import org.ost.marketplace.ui.core.Configurable;
import org.springframework.context.annotation.Scope;

import java.util.function.BiConsumer;

/** Prototype binder over an edit DTO; a restored snapshot counts as a change even when the bound fields match. */
@Slf4j
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class OverlayFormBinder<T extends EditDto>
        implements Configurable<OverlayFormBinder<T>, OverlayFormBinder.Parameters<T>> {

    /** clazz is handed to the Vaadin Binder to derive bean properties; dto is the instance save() writes into. */
    @Value
    @lombok.Builder
    public static class Parameters<T> {
        @NonNull Class<T> clazz;
        @NonNull T        dto;
    }

    /** Persistence callback that save() invokes only after the binder validates the form. */
    @FunctionalInterface
    public interface Saver<T> {
        void save(T dto);
    }

    private Parameters<T> params;

    @Getter
    private Binder<T> binder;

    private boolean restored = false;

    @Override
    public OverlayFormBinder<T> configure(Parameters<T> p) {
        this.params = p;
        this.binder = new Binder<>(p.getClazz());
        return this;
    }

    public void readInitialValues() {
        binder.readBean(params.getDto());
    }

    public boolean hasChanges() {
        return binder.hasChanges() || restored;
    }

    public void loadRestored(@NonNull T source, @NonNull BiConsumer<T, T> applier) {
        applier.accept(source, params.getDto());
        binder.readBean(params.getDto());
        this.restored = true;
    }

    public void reload(@NonNull T source, @NonNull BiConsumer<T, T> applier) {
        applier.accept(source, params.getDto());
        binder.readBean(params.getDto());
        this.restored = false;
    }

    public boolean save(Saver<T> saver) {
        T dto = params.getDto();
        if (binder.writeBeanIfValid(dto)) {
            saver.save(dto);
            binder.readBean(dto);
            this.restored = false;
            return true;
        } else {
            return false;
        }
    }
}
