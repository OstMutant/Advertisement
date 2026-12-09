package org.ost.mcp.tools;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** Holds sentences shared by several MCP tool descriptions. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ToolDescriptions {

    public static final String TOTAL_COUNT_NOTE = "totalCount is the number of all items matching the filter, across all pages. ";
    public static final String SIGNED_IN = "The caller must be signed in or send an API key. ";
    public static final String OWN_OR_ROLE = "A signed-in caller acts only on what is their own; acting on another's by role needs an API key. ";
    public static final String MEDIA_WRITERS = "Only the advertisement's author, administrators and moderators may call it; others get HTTP 403, and an unknown advertisement HTTP 404. " + OWN_OR_ROLE;
    public static final String PAGED_RESULT = "The result has items, totalCount, page, returned, hasMore and nextPage; when hasMore is true call again with page = nextPage to continue. ";
    public static final String HIDDEN_IS_FROZEN = "A hidden review or reply cannot be changed or deleted (HTTP 409). ";
    public static final String ROLE_ONLY = "Only administrators and moderators may call it, with their API key; a sign-in pass holds no role. ";
    public static final String API_KEY_ONLY = "Needs an API key; a sign-in pass is refused. ";
    public static final String HISTORY_VISIBILITY = SIGNED_IN
            + "Administrators and moderators calling with an API key see every entry, other callers only the entries they authored. ";
    public static final String SNAPSHOT_VISIBILITY = SIGNED_IN
            + "Administrators and moderators calling with an API key can read any snapshot and get HTTP 404 for one the history does not have. Other callers can read only the snapshots in their own visible history; for any other, a non-existing one included, they get HTTP 403. ";
}
