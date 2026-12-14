package org.ost.platform.audit.dto;

import org.ost.platform.audit.api.AuditableSnapshot;

/** Snapshot payload together with the audit version it was recorded at. */
public record AuditSnapshotContentDto<T extends AuditableSnapshot>(T snapshotData, int version) {}
