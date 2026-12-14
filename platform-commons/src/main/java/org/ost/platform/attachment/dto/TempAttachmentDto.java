package org.ost.platform.attachment.dto;

/** Upload staged under a temporary session id until the owning entity is saved. */
public record TempAttachmentDto(String tempUrl, String filename, String contentType, long size) {}
