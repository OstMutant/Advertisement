package org.ost.marketplace.fixture;

import java.util.List;

/** Stand-in for JacksonConfig: references RegisteredSnapshotFixture the way the real config registers subtype classes. */
public class SnapshotRegistrarFixture {

    public List<Class<?>> registeredSubtypes() {
        return List.of(RegisteredSnapshotFixture.class);
    }
}
