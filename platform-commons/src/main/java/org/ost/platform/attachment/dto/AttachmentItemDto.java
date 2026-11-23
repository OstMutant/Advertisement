package org.ost.platform.attachment.dto;

/** One attachment of an entity, identified by its database id. */
public record AttachmentItemDto(Long id, String url, String filename, String contentType) {}
