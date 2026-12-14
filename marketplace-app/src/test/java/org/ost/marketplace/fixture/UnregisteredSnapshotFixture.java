package org.ost.marketplace.fixture;

import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.platform.core.model.EntityType;

import java.util.List;
import java.util.Optional;

/** Snapshot implementor that SnapshotSubTypesFixture does not list, standing for a snapshot type missing from the subtype list. */
public record UnregisteredSnapshotFixture(int schemaVersion) implements AuditableSnapshot {

    @Override
    public EntityType entityType() { return EntityType.USER; }

    @Override
    public Optional<String> displayName() { return Optional.empty(); }

    @Override
    public List<ChangeEntry> diff(AuditableSnapshot previous) { return List.of(); }

    @Override
    public List<ChangeEntry.FieldChange> allFields() { return List.of(); }
}
