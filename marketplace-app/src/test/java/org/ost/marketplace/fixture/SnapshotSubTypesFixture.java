package org.ost.marketplace.fixture;

import com.fasterxml.jackson.annotation.JsonSubTypes;

/** Stand-in for AuditableSnapshot's subtype list: names RegisteredSnapshotFixture the way the real interface lists its implementors. */
@JsonSubTypes({@JsonSubTypes.Type(value = RegisteredSnapshotFixture.class, name = "registered_fixture")})
public interface SnapshotSubTypesFixture {
}
