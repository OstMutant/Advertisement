package org.ost.marketplace.services.i18n;

import lombok.RequiredArgsConstructor;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.core.model.ActionType;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.promotion.model.PromotionReason;
import org.ost.platform.providerprofile.model.ProviderKind;

/** Single consolidated enum of all translation keys in the app for type-safe i18n access. */
@RequiredArgsConstructor
public enum I18nKey {
    // === Common ===
    COMMON_NOTIFICATION_ACCESS_DENIED("common.notification.access.denied"),
    COMMON_NOTIFICATION_NOT_AWAITING_MODERATION("common.notification.notAwaitingModeration"),
    COMMON_NOTIFICATION_TAXON_NOT_DELETED("common.notification.taxonNotDeleted"),
    COMMON_NOTIFICATION_TAXON_DELETED("common.notification.taxonDeleted"),
    COMMON_NOTIFICATION_LAST_ADMINISTRATOR("common.notification.lastAdministrator"),
    COMMON_NOTIFICATION_STALE_WRITE("common.notification.staleWrite"),
    COMMON_NOTIFICATION_TOO_MANY_ATTEMPTS("common.notification.tooManyAttempts"),
    COMMON_NOTIFICATION_ADVERTISEMENT_OWNER_DELETED("common.notification.advertisementOwnerDeleted"),

    // === Header ===
    HEADER_SIGNED_IN("header.signedIn"),
    HEADER_NOT_SIGNED_IN("header.notSignedIn"),
    HEADER_LOGIN("header.login"),
    HEADER_LOGOUT("header.logout"),
    HEADER_SIGNUP("header.signup"),
    HEADER_SETTINGS("header.settings"),
    HEADER_HOME("header.home"),

    // === Logout Confirm ===
    LOGOUT_CONFIRM_TEXT("logout.confirm.text"),
    LOGOUT_CONFIRM_CANCEL("logout.confirm.cancel"),

    // === Login ===
    LOGIN_EMAIL_LABEL("login.email.label"),
    LOGIN_PASSWORD_LABEL("login.password.label"),
    LOGIN_BUTTON_SUBMIT("login.button.submit"),
    LOGIN_ERROR("login.error"),
    LOGIN_ERROR_TOO_MANY_ATTEMPTS("login.error.too.many.attempts"),

    // === Signup ===
    SIGNUP_HEADER_TITLE("signup.header.title"),
    SIGNUP_NAME_LABEL("signup.name.label"),
    SIGNUP_EMAIL_LABEL("signup.email.label"),
    SIGNUP_PASSWORD_LABEL("signup.password.label"),
    SIGNUP_BUTTON_SUBMIT("signup.button.submit"),
    SIGNUP_BUTTON_CANCEL("signup.button.cancel"),
    SIGNUP_SUCCESS("signup.success"),
    SIGNUP_ERROR_EMAIL_EXISTS("signup.error.email.exists"),
    SIGNUP_ERROR_TOO_MANY_ATTEMPTS("signup.error.too.many.attempts"),
    SIGNUP_ERROR_UNAVAILABLE("signup.error.unavailable"),

    // === User Dialog ===
    USER_DIALOG_FIELD_ID_LABEL("user.dialog.field.id.label"),
    USER_DIALOG_FIELD_CREATED_LABEL("user.dialog.field.created.label"),
    USER_DIALOG_FIELD_UPDATED_LABEL("user.dialog.field.updated.label"),
    USER_DIALOG_FIELD_NAME_LABEL("user.dialog.field.name.label"),
    USER_DIALOG_FIELD_NAME_PLACEHOLDER("user.dialog.field.name.placeholder"),
    USER_DIALOG_FIELD_ROLE_LABEL("user.dialog.field.role.label"),
    USER_DIALOG_VALIDATION_NAME_REQUIRED("user.dialog.validation.name.required"),
    USER_DIALOG_VALIDATION_NAME_LENGTH("user.dialog.validation.name.length"),
    USER_DIALOG_VALIDATION_ROLE_REQUIRED("user.dialog.validation.role.required"),
    USER_DIALOG_NOTIFICATION_SUCCESS("user.dialog.notification.success"),
    USER_DIALOG_NOTIFICATION_VALIDATION_FAILED("user.dialog.notification.validation.failed"),
    USER_DIALOG_NOTIFICATION_SAVE_ERROR("user.dialog.notification.save.error"),
    USER_DIALOG_NOTIFICATION_CONFLICT("user.dialog.notification.conflict"),
    USER_DIALOG_SECTION_LABEL("user.dialog.section.label"),
    USER_DIALOG_SECTION_VIEW("user.dialog.section.view"),
    USER_DIALOG_BUTTON_SAVE("user.dialog.button.save"),
    USER_DIALOG_BUTTON_CANCEL("user.dialog.button.cancel"),

    // === Advertisement Overlay ===
    ADVERTISEMENT_OVERLAY_TITLE_NEW("advertisement.overlay.title.new"),
    ADVERTISEMENT_OVERLAY_TITLE_EDIT("advertisement.overlay.title.edit"),
    ADVERTISEMENT_OVERLAY_VALIDATION_TITLE_REQUIRED("advertisement.overlay.validation.title.required"),
    ADVERTISEMENT_OVERLAY_VALIDATION_TITLE_LENGTH("advertisement.overlay.validation.title.length"),
    ADVERTISEMENT_OVERLAY_VALIDATION_DESCRIPTION_REQUIRED("advertisement.overlay.validation.description.required"),
    ADVERTISEMENT_OVERLAY_VALIDATION_DESCRIPTION_LENGTH("advertisement.overlay.validation.description.length"),
    ADVERTISEMENT_OVERLAY_VALIDATION_AD_KIND_REQUIRED("advertisement.overlay.validation.adKind.required"),
    ADVERTISEMENT_OVERLAY_NOTIFICATION_SUCCESS("advertisement.overlay.notification.success"),
    ADVERTISEMENT_OVERLAY_NOTIFICATION_VALIDATION_FAILED("advertisement.overlay.notification.validation.failed"),
    ADVERTISEMENT_OVERLAY_NOTIFICATION_SAVE_ERROR("advertisement.overlay.notification.save.error"),
    ADVERTISEMENT_OVERLAY_NOTIFICATION_CONFLICT("advertisement.overlay.notification.conflict"),
    ADVERTISEMENT_OVERLAY_FIELD_TITLE("advertisement.overlay.field.title"),
    ADVERTISEMENT_OVERLAY_FIELD_DESCRIPTION("advertisement.overlay.field.description"),
    ADVERTISEMENT_OVERLAY_FIELD_CATEGORIES("advertisement.overlay.field.categories"),
    ADVERTISEMENT_OVERLAY_FIELD_CITY("advertisement.overlay.field.city"),
    ADVERTISEMENT_OVERLAY_FIELD_AD_KIND("advertisement.overlay.field.adKind"),
    ADVERTISEMENT_OVERLAY_SECTION_BASIC("advertisement.overlay.section.basic"),
    ADVERTISEMENT_OVERLAY_SECTION_VIEW("advertisement.overlay.section.view"),
    ADVERTISEMENT_OVERLAY_CONTACT_PREVIEW_HINT("advertisement.overlay.contactPreview.hint"),
    ADVERTISEMENT_OVERLAY_BUTTON_SAVE("advertisement.overlay.button.save"),
    ADVERTISEMENT_OVERLAY_BUTTON_CANCEL("advertisement.overlay.button.cancel"),

    // === Entity meta line (author + created/updated) -- shared card + detail-view component ===
    ENTITY_META_AUTHOR("entity.meta.author"),
    ENTITY_META_CREATED("entity.meta.created"),
    ENTITY_META_UPDATED("entity.meta.updated"),

    // === Entry creation channel (moderator and administrator badge) ===
    ENTRY_CREATED_VIA_API("entry.createdVia.api"),

    // === Provider Profile Overlay (AccountOverlay tab) ===
    PROVIDER_PROFILE_OVERLAY_VALIDATION_KIND_REQUIRED("providerProfile.overlay.validation.kind.required"),
    PROVIDER_PROFILE_OVERLAY_VALIDATION_ABOUT_LENGTH("providerProfile.overlay.validation.about.length"),
    PROVIDER_PROFILE_OVERLAY_VALIDATION_PHONE_FORMAT("providerProfile.overlay.validation.phone.format"),
    PROVIDER_PROFILE_OVERLAY_VALIDATION_TELEGRAM_FORMAT("providerProfile.overlay.validation.telegram.format"),
    PROVIDER_PROFILE_OVERLAY_VALIDATION_VIBER_FORMAT("providerProfile.overlay.validation.viber.format"),
    PROVIDER_PROFILE_OVERLAY_NOTIFICATION_SUCCESS("providerProfile.overlay.notification.success"),
    PROVIDER_PROFILE_OVERLAY_NOTIFICATION_VALIDATION_FAILED("providerProfile.overlay.notification.validation.failed"),
    PROVIDER_PROFILE_OVERLAY_NOTIFICATION_SAVE_ERROR("providerProfile.overlay.notification.save.error"),
    PROVIDER_PROFILE_OVERLAY_NOTIFICATION_CONFLICT("providerProfile.overlay.notification.conflict"),
    PROVIDER_PROFILE_OVERLAY_FIELD_KIND("providerProfile.overlay.field.kind"),
    PROVIDER_PROFILE_OVERLAY_FIELD_ABOUT("providerProfile.overlay.field.about"),
    PROVIDER_PROFILE_OVERLAY_FIELD_CATEGORIES("providerProfile.overlay.field.categories"),
    PROVIDER_PROFILE_OVERLAY_FIELD_CITY("providerProfile.overlay.field.city"),
    PROVIDER_PROFILE_OVERLAY_FIELD_PHONE("providerProfile.overlay.field.phone"),
    PROVIDER_PROFILE_OVERLAY_FIELD_TELEGRAM("providerProfile.overlay.field.telegram"),
    PROVIDER_PROFILE_OVERLAY_FIELD_VIBER("providerProfile.overlay.field.viber"),
    PROVIDER_PROFILE_OVERLAY_SECTION_LABEL("providerProfile.overlay.section.label"),
    PROVIDER_PROFILE_OVERLAY_BUTTON_SAVE("providerProfile.overlay.button.save"),
    PROVIDER_PROFILE_OVERLAY_BUTTON_CANCEL("providerProfile.overlay.button.cancel"),
    PROVIDER_PROFILE_ACTIVITY_BUTTON("providerProfile.activity.button"),
    PROVIDER_PROFILE_VIEW_BUTTON_EDIT("providerProfile.view.button.edit"),
    PROVIDER_PROFILE_VIEW_BUTTON_CREATE("providerProfile.view.button.create"),
    PROVIDER_PROFILE_VIEW_EMPTY_TEXT("providerProfile.view.empty.text"),
    PROVIDER_PROFILE_VIEW_BUTTON_DELETE("providerProfile.view.button.delete"),
    PROVIDER_PROFILE_VIEW_CONFIRM_DELETE_TITLE("providerProfile.view.confirm.delete.title"),
    PROVIDER_PROFILE_VIEW_CONFIRM_DELETE_TEXT("providerProfile.view.confirm.delete.text"),
    PROVIDER_PROFILE_VIEW_CONFIRM_DELETE_BUTTON("providerProfile.view.confirm.delete.button"),
    PROVIDER_PROFILE_VIEW_CONFIRM_CANCEL_BUTTON("providerProfile.view.confirm.cancel.button"),
    PROVIDER_PROFILE_VIEW_NOTIFICATION_DELETED("providerProfile.view.notification.deleted"),
    PROVIDER_PROFILE_VIEW_NOTIFICATION_DELETE_ERROR("providerProfile.view.notification.delete.error"),
    PROVIDER_PROFILE_VIEW_CONTACT_VIEWS_LABEL("providerProfile.view.contactViews.label"),
    PROVIDER_PROFILE_VIEW_CONTACT_VIEWS_PHONE("providerProfile.view.contactViews.phone"),
    PROVIDER_PROFILE_VIEW_CONTACT_VIEWS_TELEGRAM("providerProfile.view.contactViews.telegram"),
    PROVIDER_PROFILE_VIEW_CONTACT_VIEWS_VIBER("providerProfile.view.contactViews.viber"),
    ACCOUNT_OVERLAY_TAB_NAME("account.overlay.tab.name"),
    ACCOUNT_OVERLAY_TAB_SETTINGS("account.overlay.tab.settings"),
    ACCOUNT_OVERLAY_TAB_PROVIDER_PROFILE("account.overlay.tab.providerProfile"),
    ACCOUNT_OVERLAY_TAB_API_KEYS("account.overlay.tab.apiKeys"),

    // === API Keys ===
    API_KEYS_VIEW_HINT("apiKeys.view.hint"),
    API_KEYS_VIEW_EMPTY_TEXT("apiKeys.view.empty.text"),
    API_KEYS_VIEW_SHOW_REVOKED("apiKeys.view.showRevoked"),
    API_KEYS_VIEW_HEADER_LABEL("apiKeys.view.header.label"),
    API_KEYS_VIEW_HEADER_KEY("apiKeys.view.header.key"),
    API_KEYS_VIEW_HEADER_CREATED("apiKeys.view.header.created"),
    API_KEYS_VIEW_HEADER_LAST_USED("apiKeys.view.header.lastUsed"),
    API_KEYS_VIEW_HEADER_STATUS("apiKeys.view.header.status"),
    API_KEYS_VIEW_HEADER_ACTIONS("apiKeys.view.header.actions"),
    API_KEYS_VIEW_UNNAMED("apiKeys.view.unnamed"),
    API_KEYS_VIEW_NEVER_USED("apiKeys.view.neverUsed"),
    API_KEYS_VIEW_STATUS_ACTIVE("apiKeys.view.status.active"),
    API_KEYS_VIEW_STATUS_REVOKED("apiKeys.view.status.revoked"),
    API_KEYS_VIEW_BUTTON_REVOKE("apiKeys.view.button.revoke"),
    API_KEYS_VIEW_CONFIRM_REVOKE_TITLE("apiKeys.view.confirm.revoke.title"),
    API_KEYS_VIEW_CONFIRM_REVOKE_TEXT("apiKeys.view.confirm.revoke.text"),
    API_KEYS_VIEW_CONFIRM_REVOKE_BUTTON("apiKeys.view.confirm.revoke.button"),
    API_KEYS_VIEW_CONFIRM_CANCEL_BUTTON("apiKeys.view.confirm.cancel.button"),
    API_KEYS_VIEW_NOTIFICATION_REVOKED("apiKeys.view.notification.revoked"),
    API_KEYS_VIEW_NOTIFICATION_ALREADY_REVOKED("apiKeys.view.notification.alreadyRevoked"),
    API_KEYS_VIEW_NOTIFICATION_NOT_FOUND("apiKeys.view.notification.notFound"),
    API_KEYS_VIEW_NOTIFICATION_REVOKE_ERROR("apiKeys.view.notification.revokeError"),
    API_KEYS_VIEW_NOTIFICATION_LOAD_ERROR("apiKeys.view.notification.loadError"),

    // === Providers Catalog ===
    MAIN_TAB_PROVIDERS("main.tab.providers"),
    PROVIDERS_EMPTY_TITLE("providers.empty.title"),
    PROVIDERS_EMPTY_HINT("providers.empty.hint"),
    PROVIDERS_VIEW_NOTIFICATION_REFRESH_ERROR("providers.view.notification.refresh.error"),
    PROVIDERS_VIEW_NOTIFICATION_VALIDATION_FAILED("providers.view.notification.validation.failed"),
    PROVIDERS_VIEW_TOOLTIP_REFRESH_AVAILABLE("providers.view.tooltip.refresh.available"),
    PROMOTION_REASON_TOP_RATED("promotion.reason.top_rated"),
    PROVIDERS_SORT_PROMOTED("providers.sort.promoted"),
    PROVIDERS_FILTER_PROMOTED_ONLY("providers.filter.promotedOnly"),
    PROVIDERS_SORT_CREATED_AT("providers.sort.createdAt"),
    PROVIDERS_SORT_UPDATED_AT("providers.sort.updatedAt"),
    PROVIDERS_FILTER_KIND("providers.filter.kind"),
    PROVIDERS_FILTER_DATE_CREATED_START("providers.filter.date.created.start"),
    PROVIDERS_FILTER_DATE_CREATED_END("providers.filter.date.created.end"),
    PROVIDERS_FILTER_DATE_UPDATED_START("providers.filter.date.updated.start"),
    PROVIDERS_FILTER_DATE_UPDATED_END("providers.filter.date.updated.end"),
    PROVIDERS_FILTER_TIME_CREATED_START("providers.filter.time.created.start"),
    PROVIDERS_FILTER_TIME_CREATED_END("providers.filter.time.created.end"),
    PROVIDERS_FILTER_TIME_UPDATED_START("providers.filter.time.updated.start"),
    PROVIDERS_FILTER_TIME_UPDATED_END("providers.filter.time.updated.end"),
    PROVIDERS_FILTER_CATEGORIES("providers.filter.categories"),
    PROVIDERS_FILTER_CITY("providers.filter.city"),
    PROVIDERS_CARD_ABOUT_EMPTY("providers.card.about.empty"),
    PROVIDERS_CARD_CATEGORIES("providers.card.categories"),
    PROVIDERS_CARD_CITY("providers.card.city"),
    PROVIDERS_CARD_BUTTON_SHARE("providers.card.button.share"),
    PROVIDERS_CARD_NOTIFICATION_LINK_COPIED("providers.card.notification.link.copied"),
    PROVIDERS_CATALOG_OVERLAY_SHARE("providers.catalog.overlay.share"),
    PROVIDERS_CATALOG_OVERLAY_DELETE("providers.catalog.overlay.delete"),
    PROVIDERS_CATALOG_CONFIRM_DELETE_TITLE("providers.catalog.confirm.delete.title"),
    PROVIDERS_CATALOG_CONFIRM_DELETE_TEXT("providers.catalog.confirm.delete.text"),
    PROVIDERS_CATALOG_CONFIRM_DELETE_BUTTON("providers.catalog.confirm.delete.button"),
    PROVIDERS_CATALOG_CONFIRM_CANCEL_BUTTON("providers.catalog.confirm.cancel.button"),
    PROVIDERS_CATALOG_NOTIFICATION_DELETED("providers.catalog.notification.deleted"),
    PROVIDERS_CATALOG_NOTIFICATION_DELETE_ERROR("providers.catalog.notification.delete.error"),
    PROVIDER_KIND_MASTER("providerKind.master"),
    PROVIDER_KIND_SHOP("providerKind.shop"),
    PROVIDER_KIND_SUPPORT("providerKind.support"),

    // === User View ===
    USER_VIEW_HEADER_ID("user.view.header.id"),
    USER_VIEW_HEADER_NAME("user.view.header.name"),
    USER_VIEW_HEADER_EMAIL("user.view.header.email"),
    USER_VIEW_HEADER_ROLE("user.view.header.role"),
    USER_VIEW_HEADER_CREATED("user.view.header.created"),
    USER_VIEW_HEADER_UPDATED("user.view.header.updated"),
    USER_VIEW_HEADER_ACTIONS("user.view.header.actions"),
    USER_VIEW_CONFIRM_DELETE_TITLE("user.view.confirm.delete.title"),
    USER_VIEW_CONFIRM_DELETE_TEXT("user.view.confirm.delete.text"),
    USER_VIEW_BUTTON_EDIT("user.view.button.edit"),
    USER_VIEW_BUTTON_DELETE("user.view.button.delete"),
    USER_VIEW_CONFIRM_DELETE_BUTTON("user.view.confirm.delete.button"),
    USER_VIEW_CONFIRM_CANCEL_BUTTON("user.view.confirm.cancel.button"),
    USER_VIEW_NOTIFICATION_DELETED("user.view.notification.deleted"),
    USER_VIEW_NOTIFICATION_DELETE_ERROR("user.view.notification.delete.error"),
    USER_VIEW_NOTIFICATION_REFRESH_ERROR("user.view.notification.refresh.error"),
    USER_VIEW_NOTIFICATION_VALIDATION_FAILED("user.view.notification.validation.failed"),
    USER_VIEW_TOOLTIP_REFRESH_AVAILABLE("user.view.tooltip.refresh.available"),

    // === User Sort ===
    USER_SORT_ID("user.sort.id"),
    USER_SORT_NAME("user.sort.name"),
    USER_SORT_EMAIL("user.sort.email"),
    USER_SORT_ROLE("user.sort.role"),
    USER_SORT_CREATED("user.sort.createdAt"),
    USER_SORT_UPDATED("user.sort.updatedAt"),

    // === Advertisement View ===
    ADVERTISEMENT_VIEW_CONFIRM_DELETE_TITLE("advertisement.view.confirm.delete.title"),
    ADVERTISEMENT_VIEW_CONFIRM_DELETE_TEXT("advertisement.view.confirm.delete.text"),
    ADVERTISEMENT_VIEW_CONFIRM_DELETE_BUTTON("advertisement.view.confirm.delete.button"),
    ADVERTISEMENT_VIEW_CONFIRM_CANCEL_BUTTON("advertisement.view.confirm.cancel.button"),
    ADVERTISEMENT_VIEW_NOTIFICATION_DELETED("advertisement.view.notification.deleted"),
    ADVERTISEMENT_VIEW_NOTIFICATION_DELETE_ERROR("advertisement.view.notification.delete.error"),
    ADVERTISEMENT_VIEW_NOTIFICATION_REFRESH_ERROR("advertisement.view.notification.refresh.error"),
    ADVERTISEMENT_VIEW_NOTIFICATION_VALIDATION_FAILED("advertisement.view.notification.validation.failed"),
    ADVERTISEMENT_VIEW_TOOLTIP_REFRESH_AVAILABLE("advertisement.view.tooltip.refresh.available"),

    // === User Filter ===
    USER_FILTER_ID_MIN("user.filter.id.min"),
    USER_FILTER_ID_MAX("user.filter.id.max"),
    USER_FILTER_ID_INVALID_NUMBER("user.filter.id.invalid.number"),
    USER_FILTER_NAME_PLACEHOLDER("user.filter.name.placeholder"),
    USER_FILTER_EMAIL_PLACEHOLDER("user.filter.email.placeholder"),
    USER_FILTER_ROLE_ANY("user.filter.role.any"),
    USER_FILTER_DATE_CREATED_START("user.filter.date.created.start"),
    USER_FILTER_DATE_CREATED_END("user.filter.date.created.end"),
    USER_FILTER_DATE_UPDATED_START("user.filter.date.updated.start"),
    USER_FILTER_DATE_UPDATED_END("user.filter.date.updated.end"),
    USER_FILTER_TIME_CREATED_START("user.filter.time.created.start"),
    USER_FILTER_TIME_CREATED_END("user.filter.time.created.end"),
    USER_FILTER_TIME_UPDATED_START("user.filter.time.updated.start"),
    USER_FILTER_TIME_UPDATED_END("user.filter.time.updated.end"),

    // === Advertisement Sort ===
    ADVERTISEMENT_SORT_TITLE("advertisement.sort.title"),
    ADVERTISEMENT_SORT_CREATED_AT("advertisement.sort.createdAt"),
    ADVERTISEMENT_SORT_UPDATED_AT("advertisement.sort.updatedAt"),

    // === Advertisement Sidebar ===
    ADVERTISEMENT_SIDEBAR_BUTTON_ADD("advertisement.sidebar.button.add"),

    // === Advertisement Filter ===
    ADVERTISEMENT_FILTER_TITLE_PLACEHOLDER("advertisement.filter.title.placeholder"),
    ADVERTISEMENT_FILTER_DATE_CREATED_START("advertisement.filter.date.created.start"),
    ADVERTISEMENT_FILTER_DATE_CREATED_END("advertisement.filter.date.created.end"),
    ADVERTISEMENT_FILTER_DATE_UPDATED_START("advertisement.filter.date.updated.start"),
    ADVERTISEMENT_FILTER_DATE_UPDATED_END("advertisement.filter.date.updated.end"),
    ADVERTISEMENT_FILTER_TIME_CREATED_START("advertisement.filter.time.created.start"),
    ADVERTISEMENT_FILTER_TIME_CREATED_END("advertisement.filter.time.created.end"),
    ADVERTISEMENT_FILTER_TIME_UPDATED_START("advertisement.filter.time.updated.start"),
    ADVERTISEMENT_FILTER_TIME_UPDATED_END("advertisement.filter.time.updated.end"),
    ADVERTISEMENT_FILTER_CATEGORIES("advertisement.filter.categories"),
    ADVERTISEMENT_FILTER_CITY("advertisement.filter.city"),
    ADVERTISEMENT_FILTER_AD_KIND("advertisement.filter.adKind"),

    // === Advertisement Listing Type ===
    ADVERTISEMENT_AD_KIND_OFFER("advertisement.adKind.offer"),
    ADVERTISEMENT_AD_KIND_REQUEST("advertisement.adKind.request"),
    ADVERTISEMENT_AD_KIND_PRODUCT("advertisement.adKind.product"),

    // === Advertisement Card ===
    ADVERTISEMENT_CARD_CATEGORIES("advertisement.card.categories"),
    ADVERTISEMENT_CARD_CITY("advertisement.card.city"),
    ADVERTISEMENT_CARD_BUTTON_EDIT("advertisement.card.button.edit"),
    ADVERTISEMENT_CARD_BUTTON_DELETE("advertisement.card.button.delete"),
    ADVERTISEMENT_CARD_BUTTON_SHARE("advertisement.card.button.share"),
    ADVERTISEMENT_CARD_THUMBNAIL_OPEN("advertisement.card.thumbnail.open"),
    ADVERTISEMENT_CARD_THUMBNAIL_COUNT("advertisement.card.thumbnail.count"),
    ADVERTISEMENT_CARD_NOTIFICATION_MEDIA_UNAVAILABLE("advertisement.card.notification.media.unavailable"),
    ADVERTISEMENT_CARD_NOTIFICATION_LINK_COPIED("advertisement.card.notification.link.copied"),

    // === Advertisement Empty State ===
    ADVERTISEMENT_EMPTY_TITLE("advertisement.empty.title"),
    ADVERTISEMENT_EMPTY_HINT("advertisement.empty.hint"),

    // === Attachment Gallery ===
    ATTACHMENT_GALLERY_TITLE("attachment.gallery.title"),
    ATTACHMENT_GALLERY_EMPTY("attachment.gallery.empty"),
    ATTACHMENT_GALLERY_EMPTY_HINT("attachment.gallery.empty.hint"),
    ATTACHMENT_GALLERY_COUNT("attachment.gallery.count"),
    ATTACHMENT_GALLERY_ADD("attachment.gallery.add"),
    ATTACHMENT_GALLERY_UPLOAD_ERROR("attachment.gallery.upload.error"),
    ATTACHMENT_GALLERY_MAX_ITEMS("attachment.gallery.max.items"),
    ATTACHMENT_GALLERY_FILE_TOO_LARGE("attachment.gallery.file.too.large"),
    ATTACHMENT_GALLERY_FILE_TYPE("attachment.gallery.file.type"),
    ATTACHMENT_VIDEO_PLACEHOLDER("attachment.video.placeholder"),
    ATTACHMENT_VIDEO_INVALID("attachment.video.invalid"),
    ATTACHMENT_GALLERY_VIDEO_ERROR("attachment.gallery.video.error"),
    ATTACHMENT_LIGHTBOX_CLOSE_TOOLTIP("attachment.lightbox.close.tooltip"),
    ATTACHMENT_LIGHTBOX_PREV_TOOLTIP("attachment.lightbox.prev.tooltip"),
    ATTACHMENT_LIGHTBOX_NEXT_TOOLTIP("attachment.lightbox.next.tooltip"),
    ATTACHMENT_LIGHTBOX_TITLE("attachment.lightbox.title"),
    ATTACHMENT_LIGHTBOX_STRIP_LABEL("attachment.lightbox.strip.label"),
    ATTACHMENT_VIDEO_ADD_TOOLTIP("attachment.video.add.tooltip"),
    ATTACHMENT_GALLERY_REMOVE_TOOLTIP("attachment.gallery.remove.tooltip"),
    ATTACHMENT_LIGHTBOX_POSITION("attachment.lightbox.position"),
    ATTACHMENT_LIGHTBOX_PLAY("attachment.lightbox.play"),
    ATTACHMENT_LIGHTBOX_OPEN_EXTERNAL("attachment.lightbox.open.external"),
    ATTACHMENT_LIGHTBOX_LOAD_ERROR("attachment.lightbox.load.error"),

    // === Audit ===
    AUDIT_HISTORY_EMPTY("audit.history.empty"),
    AUDIT_HISTORY_CURRENT_STATE("audit.history.current.state"),
    AUDIT_HISTORY_RESTORE("audit.history.restore"),
    AUDIT_ACTIVITY_ACTION_CREATED("audit.activity.action.created"),
    AUDIT_ACTIVITY_ACTION_UPDATED("audit.activity.action.updated"),
    AUDIT_ACTIVITY_ACTION_DELETED("audit.activity.action.deleted"),
    AUDIT_ACTIVITY_ACTION_RESTORED("audit.activity.action.restored"),
    AUDIT_ACTOR_DELETED_NAME("audit.actor.deleted.name"),
    AUDIT_CHANGES_MEDIA("audit.changes.media"),
    AUDIT_CHANGES_EDITOR("audit.changes.editor"),
    AUDIT_CHANGES_BULLET("audit.changes.bullet"),
    AUDIT_CHANGES_SET("audit.changes.set"),
    AUDIT_CHANGES_FIELD_CHANGED("audit.changes.field.changed"),
    AUDIT_CHANGES_MEDIA_CHANGED("audit.changes.media.changed"),
    AUDIT_VALUE_TRUNCATED("audit.value.truncated"),
    AUDIT_CHANGES_VALUE_TOGGLE("audit.changes.value.toggle"),
    AUDIT_CHANGES_NO_MEDIA("audit.changes.no.media"),

    // Unified Actions
    ACTIONS_APPLY_TOOLTIP("actions.apply.tooltip"),
    ACTIONS_CLEAR_TOOLTIP("actions.clear.tooltip"),

    // === Notifications ===
    NOTIFICATION_CLOSE_TOOLTIP("notification.close.tooltip"),

    // === Main Tabs ===
    MAIN_TAB_ADVERTISEMENTS("main.tab.advertisements"),
    MAIN_TAB_USERS("main.tab.users"),
    MAIN_TAB_TIMELINE("main.tab.timeline"),
    MAIN_TAB_REFERENCE_DATA("main.tab.referenceData"),

    // === Entity Type ===
    ENTITY_TYPE_ADVERTISEMENT("entityType.advertisement"),
    ENTITY_TYPE_USER("entityType.user"),
    ENTITY_TYPE_USER_SETTINGS("entityType.userSettings"),
    ENTITY_TYPE_TAXON("entityType.taxon"),
    ENTITY_TYPE_PROVIDER_PROFILE("entityType.providerProfile"),
    ENTITY_TYPE_FEEDBACK("entityType.feedback"),
    ENTITY_TYPE_FEEDBACK_COMMENT("entityType.feedbackComment"),

    // === Timeline Filter ===
    TIMELINE_FILTER_ENTITY_TYPE("timeline.filter.entityType"),
    TIMELINE_FILTER_ACTION_TYPE("timeline.filter.actionType"),
    TIMELINE_FILTER_ACTOR("timeline.filter.actor"),
    TIMELINE_FILTER_DATE_START("timeline.filter.date.start"),
    TIMELINE_FILTER_DATE_END("timeline.filter.date.end"),
    TIMELINE_FILTER_TIME_START("timeline.filter.time.start"),
    TIMELINE_FILTER_TIME_END("timeline.filter.time.end"),
    TIMELINE_SORT_CREATED_AT("timeline.sort.createdAt"),
    TIMELINE_SORT_ACTOR("timeline.sort.actor"),

    // === Timeline Restore ===
    TIMELINE_RESTORE_CONFIRM_TITLE("timeline.restore.confirm.title"),
    TIMELINE_RESTORE_CONFIRM_TEXT("timeline.restore.confirm.text"),
    TIMELINE_RESTORE_SUCCESS("timeline.restore.success"),
    TIMELINE_RESTORE_ERROR("timeline.restore.error"),

    // === User Picker Field ===
    USER_PICKER_CLEAR_TOOLTIP("user.picker.clear.tooltip"),
    USER_PICKER_OPEN_TOOLTIP("user.picker.open.tooltip"),
    USER_PICKER_SEARCH_TOOLTIP("user.picker.search.tooltip"),
    USER_PICKER_REMOVE_TOOLTIP("user.picker.remove.tooltip"),

    // === Pagination ===
    PAGINATION_FIRST("pagination.first"),
    PAGINATION_PREV("pagination.prev"),
    PAGINATION_NEXT("pagination.next"),
    PAGINATION_LAST("pagination.last"),
    PAGINATION_INDICATOR("pagination.indicator"),
    PAGINATION_COUNT("pagination.count"),
    PAGINATION_COUNT_LABEL("pagination.count.label"),

    QUERY_STATUS_FILTERS_PREFIX("query.status.filters.prefix"),
    QUERY_STATUS_FILTERS_NONE("query.status.filters.none"),
    QUERY_STATUS_SORT_PREFIX("query.status.sort.prefix"),
    QUERY_STATUS_SORT_NONE("query.status.sort.none"),

    // Sort actions
    SORT_DIRECTION_ASC("sort.direction.asc"),
    SORT_DIRECTION_DESC("sort.direction.desc"),
    SORT_ICON_TOOLTIP("sort.icon.tooltip"),
    SORT_ICON_ASC("sort.icon.asc"),
    SORT_ICON_DESC("sort.icon.desc"),
    SORT_ICON_NEUTRAL("sort.icon.neutral"),

    LOCALE_ENGLISH("locale.english"),
    LOCALE_UKRAINIAN("locale.ukrainian"),
    LOCALE_SELECTOR_LABEL("locale.selector.label"),

    // === Overlay Dirty Guard ===
    OVERLAY_UNSAVED_TITLE("overlay.unsaved.title"),
    OVERLAY_UNSAVED_TEXT("overlay.unsaved.text"),
    OVERLAY_UNSAVED_CONFIRM("overlay.unsaved.confirm"),
    OVERLAY_UNSAVED_CANCEL("overlay.unsaved.cancel"),

    // === Overlay Breadcrumb ===
    OVERLAY_BREADCRUMB_VIEW("overlay.breadcrumb.view"),
    OVERLAY_BREADCRUMB_LABEL("overlay.breadcrumb.label"),

    // === Overlay Header Buttons ===
    OVERLAY_BUTTON_CLOSE("overlay.button.close"),

    // === Overlay Post-Save Refetch ===
    OVERLAY_POST_SAVE_REFRESH_FAILED("overlay.postSave.refreshFailed"),

    // === Form Restore ===
    FORM_RESTORE_BANNER("form.restore.banner"),
    FORM_DISCARD_CHANGES("form.discard.changes"),

    // === Settings ===
    SETTINGS_SECTION_TITLE("settings.section.title"),
    SETTINGS_ADS_PAGE_SIZE_LABEL("settings.adsPageSize.label"),
    SETTINGS_USERS_PAGE_SIZE_LABEL("settings.usersPageSize.label"),
    SETTINGS_TIMELINE_PAGE_SIZE_LABEL("settings.timelinePageSize.label"),
    SETTINGS_PROVIDER_PROFILES_PAGE_SIZE_LABEL("settings.providerProfilesPageSize.label"),
    SETTINGS_FEEDBACK_PAGE_SIZE_LABEL("settings.feedbackPageSize.label"),
    SETTINGS_MODERATION_PAGE_SIZE_LABEL("settings.moderationPageSize.label"),
    SETTINGS_TAXON_PAGE_SIZE_LABEL("settings.taxonPageSize.label"),
    SETTINGS_NOTIFICATION_CONFLICT("settings.notification.conflict"),
    SETTINGS_NOTIFICATION_SAVE_ERROR("settings.notification.save.error"),
    SETTINGS_NOTIFICATION_VALIDATION_FAILED("settings.notification.validation.failed"),
    SETTINGS_SAVE_BUTTON("settings.save.button"),
    SETTINGS_SAVED_SUCCESS("settings.saved.success"),
    SETTINGS_PAGE_SIZE_RANGE("settings.page.size.range"),

    // === Activity ===
    USER_ACTIVITY_BUTTON("user.activity.button"),
    SETTINGS_ACTIVITY_BUTTON("settings.activity.button"),

    // === Advertisement History ===
    ADVERTISEMENT_ACTIVITY_BUTTON("advertisement.activity.button"),

    // === Change field labels ===
    CHANGES_FIELD_TITLE("changes.field.title"),
    CHANGES_FIELD_DESCRIPTION("changes.field.description"),
    CHANGES_FIELD_NAME("changes.field.name"),
    CHANGES_FIELD_EMAIL("changes.field.email"),
    CHANGES_FIELD_ROLE("changes.field.role"),
    CHANGES_FIELD_CATEGORY("changes.field.category"),
    CHANGES_FIELD_CITY("changes.field.city"),
    CHANGES_FIELD_AD_KIND("changes.field.adKind"),
    CHANGES_FIELD_NAME_EN("changes.field.nameEn"),
    CHANGES_FIELD_DESCRIPTION_EN("changes.field.descriptionEn"),
    CHANGES_FIELD_NAME_UK("changes.field.nameUk"),
    CHANGES_FIELD_DESCRIPTION_UK("changes.field.descriptionUk"),
    CHANGES_FIELD_KIND("changes.field.kind"),
    CHANGES_FIELD_ABOUT("changes.field.about"),
    CHANGES_FIELD_PHONE("changes.field.phone"),
    CHANGES_FIELD_TELEGRAM("changes.field.telegram"),
    CHANGES_FIELD_VIBER("changes.field.viber"),
    CHANGES_FIELD_MODERATION_STATUS("changes.field.moderation-status"),
    CHANGES_FIELD_MODERATION_REASON("changes.field.moderation-reason"),
    CHANGES_SETTING_ADS_PAGE_SIZE("audit.changes.setting.adsPageSize"),
    CHANGES_SETTING_USERS_PAGE_SIZE("audit.changes.setting.usersPageSize"),
    CHANGES_SETTING_TIMELINE_PAGE_SIZE("audit.changes.setting.timelinePageSize"),
    CHANGES_SETTING_PROVIDER_PROFILES_PAGE_SIZE("audit.changes.setting.providerProfilesPageSize"),
    CHANGES_SETTING_FEEDBACK_PAGE_SIZE("audit.changes.setting.feedbackPageSize"),
    CHANGES_SETTING_MODERATION_PAGE_SIZE("audit.changes.setting.moderationPageSize"),
    CHANGES_SETTING_TAXON_PAGE_SIZE("audit.changes.setting.taxonPageSize"),

    // === Reference Data tab ===
    REFERENCE_DATA_TAB_CATEGORIES("reference.data.tab.categories"),
    REFERENCE_DATA_TAB_CITIES("reference.data.tab.cities"),
    REFERENCE_DATA_BUTTON_ADD("reference.data.button.add"),
    REFERENCE_DATA_NOTHING_FOUND("reference.data.nothingFound"),
    REFERENCE_DATA_LOAD_ERROR("reference.data.loadError"),
    REFERENCE_DATA_VALIDATION_FAILED("reference.data.validationFailed"),
    TAXON_SORT_NAME("taxon.sort.name"),
    TAXON_SORT_CREATED("taxon.sort.createdAt"),
    TAXON_SORT_UPDATED("taxon.sort.updatedAt"),
    TAXON_FILTER_NAME_PLACEHOLDER("taxon.filter.name.placeholder"),
    TAXON_FILTER_STATE_LABEL("taxon.filter.state.label"),
    TAXON_FILTER_STATE_ACTIVE("taxon.filter.state.active"),
    TAXON_FILTER_STATE_DELETED("taxon.filter.state.deleted"),
    TAXON_FILTER_STATE_ALL("taxon.filter.state.all"),
    TAXON_FILTER_DATE_CREATED_START("taxon.filter.date.created.start"),
    TAXON_FILTER_DATE_CREATED_END("taxon.filter.date.created.end"),
    TAXON_FILTER_DATE_UPDATED_START("taxon.filter.date.updated.start"),
    TAXON_FILTER_DATE_UPDATED_END("taxon.filter.date.updated.end"),
    TAXON_FILTER_TIME_CREATED_START("taxon.filter.time.created.start"),
    TAXON_FILTER_TIME_CREATED_END("taxon.filter.time.created.end"),
    TAXON_FILTER_TIME_UPDATED_START("taxon.filter.time.updated.start"),
    TAXON_FILTER_TIME_UPDATED_END("taxon.filter.time.updated.end"),
    REFERENCE_DATA_TOOLTIP_REFRESH_AVAILABLE("reference.data.tooltip.refresh.available"),
    REFERENCE_DATA_USAGE_COUNT("reference.data.usage.count"),

    // === Category Overlay ===
    CATEGORY_OVERLAY_TITLE_NEW("category.overlay.title.new"),
    CATEGORY_OVERLAY_TITLE_EDIT("category.overlay.title.edit"),
    CATEGORY_ACTIVITY_BUTTON("category.activity.button"),
    CATEGORY_OVERLAY_LOCALE_TAB_EN("category.overlay.locale.tab.en"),
    CATEGORY_OVERLAY_LOCALE_TAB_UK("category.overlay.locale.tab.uk"),
    CATEGORY_OVERLAY_FIELD_NAME("category.overlay.field.name"),
    CATEGORY_OVERLAY_FIELD_NAME_PLACEHOLDER("category.overlay.field.name.placeholder"),
    CATEGORY_OVERLAY_FIELD_DESCRIPTION("category.overlay.field.description"),
    CATEGORY_OVERLAY_FIELD_DESCRIPTION_PLACEHOLDER("category.overlay.field.description.placeholder"),
    CATEGORY_OVERLAY_SECTION_LABEL("category.overlay.section.label"),
    CATEGORY_OVERLAY_VALIDATION_NAME_REQUIRED("category.overlay.validation.name.required"),
    CATEGORY_OVERLAY_VALIDATION_NAME_LENGTH("category.overlay.validation.name.length"),
    CATEGORY_OVERLAY_VALIDATION_DESCRIPTION_REQUIRED("category.overlay.validation.description.required"),
    CATEGORY_OVERLAY_VALIDATION_DESCRIPTION_LENGTH("category.overlay.validation.description.length"),
    CATEGORY_OVERLAY_NOTIFICATION_SUCCESS("category.overlay.notification.success"),
    CATEGORY_OVERLAY_NOTIFICATION_VALIDATION_FAILED("category.overlay.notification.validation.failed"),
    CATEGORY_OVERLAY_NOTIFICATION_SAVE_ERROR("category.overlay.notification.save.error"),
    CATEGORY_OVERLAY_NOTIFICATION_CONFLICT("category.overlay.notification.conflict"),
    CATEGORY_OVERLAY_BUTTON_SAVE("category.overlay.button.save"),
    CATEGORY_OVERLAY_BUTTON_CANCEL("category.overlay.button.cancel"),

    // === Category Management ===
    CATEGORY_VIEW_CONFIRM_DELETE_TITLE("category.view.confirm.delete.title"),
    CATEGORY_VIEW_CONFIRM_DELETE_TEXT("category.view.confirm.delete.text"),
    CATEGORY_VIEW_CONFIRM_DELETE_BUTTON("category.view.confirm.delete.button"),
    CATEGORY_VIEW_CONFIRM_CANCEL_BUTTON("category.view.confirm.cancel.button"),
    CATEGORY_VIEW_NOTIFICATION_DELETED("category.view.notification.deleted"),
    CATEGORY_VIEW_NOTIFICATION_DELETE_ERROR("category.view.notification.delete.error"),
    CATEGORY_VIEW_NOTIFICATION_RESTORED("category.view.notification.restored"),
    CATEGORY_VIEW_TOOLTIP_EDIT("category.view.tooltip.edit"),
    CATEGORY_VIEW_TOOLTIP_DELETE("category.view.tooltip.delete"),
    CATEGORY_VIEW_TOOLTIP_RESTORE("category.view.tooltip.restore"),
    CATEGORY_VIEW_DELETED_LABEL("category.view.deleted.label"),
    CATEGORY_VIEW_EMPTY("category.view.empty"),
    CATEGORY_VIEW_BUTTON_EDIT("category.view.button.edit"),

    // === City Overlay ===
    CITY_OVERLAY_TITLE_NEW("city.overlay.title.new"),
    CITY_OVERLAY_TITLE_EDIT("city.overlay.title.edit"),
    CITY_ACTIVITY_BUTTON("city.activity.button"),
    CITY_OVERLAY_LOCALE_TAB_EN("city.overlay.locale.tab.en"),
    CITY_OVERLAY_LOCALE_TAB_UK("city.overlay.locale.tab.uk"),
    CITY_OVERLAY_FIELD_NAME("city.overlay.field.name"),
    CITY_OVERLAY_FIELD_NAME_PLACEHOLDER("city.overlay.field.name.placeholder"),
    CITY_OVERLAY_FIELD_DESCRIPTION("city.overlay.field.description"),
    CITY_OVERLAY_FIELD_DESCRIPTION_PLACEHOLDER("city.overlay.field.description.placeholder"),
    CITY_OVERLAY_SECTION_LABEL("city.overlay.section.label"),
    CITY_OVERLAY_VALIDATION_NAME_REQUIRED("city.overlay.validation.name.required"),
    CITY_OVERLAY_VALIDATION_NAME_LENGTH("city.overlay.validation.name.length"),
    CITY_OVERLAY_VALIDATION_DESCRIPTION_REQUIRED("city.overlay.validation.description.required"),
    CITY_OVERLAY_VALIDATION_DESCRIPTION_LENGTH("city.overlay.validation.description.length"),
    CITY_OVERLAY_NOTIFICATION_SUCCESS("city.overlay.notification.success"),
    CITY_OVERLAY_NOTIFICATION_VALIDATION_FAILED("city.overlay.notification.validation.failed"),
    CITY_OVERLAY_NOTIFICATION_SAVE_ERROR("city.overlay.notification.save.error"),
    CITY_OVERLAY_NOTIFICATION_CONFLICT("city.overlay.notification.conflict"),
    CITY_OVERLAY_BUTTON_SAVE("city.overlay.button.save"),
    CITY_OVERLAY_BUTTON_CANCEL("city.overlay.button.cancel"),

    // === City Management ===
    CITY_VIEW_CONFIRM_DELETE_TITLE("city.view.confirm.delete.title"),
    CITY_VIEW_CONFIRM_DELETE_TEXT("city.view.confirm.delete.text"),
    CITY_VIEW_CONFIRM_DELETE_BUTTON("city.view.confirm.delete.button"),
    CITY_VIEW_CONFIRM_CANCEL_BUTTON("city.view.confirm.cancel.button"),
    CITY_VIEW_NOTIFICATION_DELETED("city.view.notification.deleted"),
    CITY_VIEW_NOTIFICATION_DELETE_ERROR("city.view.notification.delete.error"),
    CITY_VIEW_NOTIFICATION_RESTORED("city.view.notification.restored"),
    CITY_VIEW_TOOLTIP_EDIT("city.view.tooltip.edit"),
    CITY_VIEW_TOOLTIP_DELETE("city.view.tooltip.delete"),
    CITY_VIEW_TOOLTIP_RESTORE("city.view.tooltip.restore"),
    CITY_VIEW_DELETED_LABEL("city.view.deleted.label"),
    CITY_VIEW_EMPTY("city.view.empty"),
    CITY_VIEW_BUTTON_EDIT("city.view.button.edit"),

    // === Contact Reveal ===
    CONTACT_REVEAL_BUTTON_SHOW_PHONE("contactReveal.button.showPhone"),
    CONTACT_REVEAL_BUTTON_TELEGRAM("contactReveal.button.telegram"),
    CONTACT_REVEAL_BUTTON_VIBER("contactReveal.button.viber"),
    CONTACT_REVEAL_NOTIFICATION_RATE_LIMITED("contactReveal.notification.rateLimited"),
    CONTACT_SECTION_LABEL("contact.section.label"),

    // === Feedback ===
    FEEDBACK_SECTION_LABEL("feedback.section.label"),
    FEEDBACK_AGGREGATE_COUNT("feedback.aggregate.count"),
    FEEDBACK_AGGREGATE_COUNT_TITLE("feedback.aggregate.count.title"),
    FEEDBACK_EMPTY("feedback.empty"),
    FEEDBACK_AUTHOR_UNKNOWN("feedback.author.unknown"),
    FEEDBACK_FORM_BUTTON_SUBMIT("feedback.form.button.submit"),
    FEEDBACK_FORM_BUTTON_ADD("feedback.form.button.add"),
    FEEDBACK_FORM_BUTTON_EDIT("feedback.form.button.edit"),
    FEEDBACK_FORM_BUTTON_DISCARD("feedback.form.button.discard"),
    FEEDBACK_FORM_BUTTON_CLOSE("feedback.form.button.close"),
    FEEDBACK_FORM_FIELD_RATING("feedback.form.field.rating"),
    FEEDBACK_FORM_RATING_STAR("feedback.form.rating.star"),
    FEEDBACK_FORM_FIELD_TEXT("feedback.form.field.text"),
    FEEDBACK_NOTIFICATION_SAVED("feedback.notification.saved"),
    FEEDBACK_COMMENT_FIELD_TEXT("feedback.comment.field.text"),
    FEEDBACK_CENSORED_TEXT("feedback.censored"),
    FEEDBACK_COMMENT_CENSORED_TEXT("feedback.comment.censored"),
    FEEDBACK_COMMENT_BUTTON_REPLY("feedback.comment.button.reply"),
    FEEDBACK_COMMENT_CONFIRM_DELETE_TITLE("feedback.comment.confirm.delete.title"),
    FEEDBACK_COMMENT_CONFIRM_DELETE_TEXT("feedback.comment.confirm.delete.text"),
    FEEDBACK_COMMENT_CONFIRM_DELETE_BUTTON("feedback.comment.confirm.delete.button"),
    FEEDBACK_COMMENT_CONFIRM_CANCEL_BUTTON("feedback.comment.confirm.cancel.button"),

    // === Feedback Reporting & Moderation ===
    FEEDBACK_BUTTON_REPORT("feedback.button.report"),
    FEEDBACK_CONFIRM_REPORT_TITLE("feedback.confirm.report.title"),
    FEEDBACK_REPORT_REASON_LABEL("feedback.report.reason.label"),
    FEEDBACK_CONFIRM_REPORT_BUTTON("feedback.confirm.report.button"),
    FEEDBACK_CONFIRM_REPORT_CANCEL_BUTTON("feedback.confirm.report.cancelButton"),
    FEEDBACK_NOTIFICATION_REPORTED("feedback.notification.reported"),
    FEEDBACK_NOTIFICATION_EDIT_WINDOW_CLOSED("feedback.notification.editWindowClosed"),
    FEEDBACK_NOTIFICATION_HIDDEN("feedback.notification.hidden"),
    FEEDBACK_NOTIFICATION_NOT_FLAGGABLE("feedback.notification.notFlaggable"),
    FEEDBACK_NOTIFICATION_STALE_WRITE("feedback.notification.staleWrite"),
    FEEDBACK_NOTIFICATION_SELF_ACTION_NOT_ALLOWED("feedback.notification.selfActionNotAllowed"),
    FEEDBACK_NOTIFICATION_SAVE_ERROR("feedback.notification.saveError"),
    MAIN_TAB_MODERATION("mainTab.moderation"),
    MODERATION_EMPTY("moderation.empty"),
    MODERATION_BUTTON_APPROVE("moderation.button.approve"),
    MODERATION_BUTTON_CONFIRM_VIOLATION("moderation.button.confirmViolation"),
    MODERATION_NOTIFICATION_APPROVED("moderation.notification.approved"),
    MODERATION_NOTIFICATION_CONFIRMED("moderation.notification.confirmed"),
    MODERATION_NOTIFICATION_ERROR("moderation.notification.error"),
    MODERATION_NOTIFICATION_LOAD_ERROR("moderation.notification.loadError"),
    MODERATION_NOTIFICATION_PROFILE_NOT_FOUND("moderation.notification.profileNotFound"),

    // === Moderation Filter ===
    MODERATION_FILTER_TYPE("moderation.filter.type"),
    MODERATION_FILTER_AUTHOR_PLACEHOLDER("moderation.filter.author.placeholder"),
    MODERATION_FILTER_REASON("moderation.filter.reason"),
    MODERATION_FILTER_STATUS("moderation.filter.status"),
    MODERATION_FILTER_DATE_CREATED_START("moderation.filter.date.created.start"),
    MODERATION_FILTER_DATE_CREATED_END("moderation.filter.date.created.end"),
    MODERATION_FILTER_TIME_CREATED_START("moderation.filter.time.created.start"),
    MODERATION_FILTER_TIME_CREATED_END("moderation.filter.time.created.end"),

    // === Moderation Sort ===
    MODERATION_SORT_CREATED_AT("moderation.sort.createdAt"),
    MODERATION_SORT_TYPE("moderation.sort.type"),

    // === Moderation Field Labels ===
    MODERATION_FIELD_REPORTED_PROFILE("moderation.field.reportedProfile"),
    MODERATION_FIELD_TYPE("moderation.field.type"),
    MODERATION_FIELD_STATUS("moderation.field.status"),
    MODERATION_FIELD_CONTENT("moderation.field.content"),
    MODERATION_FIELD_AUTHOR("moderation.field.author"),
    MODERATION_FIELD_REASON("moderation.field.reason"),
    MODERATION_FIELD_REPORTED("moderation.field.reported");

    private final String key;

    public String key() { return key; }

    public static I18nKey forAction(ActionType actionType) {
        return switch (actionType) {
            case CREATED -> AUDIT_ACTIVITY_ACTION_CREATED;
            case UPDATED -> AUDIT_ACTIVITY_ACTION_UPDATED;
            case DELETED  -> AUDIT_ACTIVITY_ACTION_DELETED;
            case RESTORED -> AUDIT_ACTIVITY_ACTION_RESTORED;
        };
    }

    public static I18nKey forAdKind(AdKind adKind) {
        return switch (adKind) {
            case OFFER   -> ADVERTISEMENT_AD_KIND_OFFER;
            case REQUEST -> ADVERTISEMENT_AD_KIND_REQUEST;
            case PRODUCT -> ADVERTISEMENT_AD_KIND_PRODUCT;
        };
    }

    public static I18nKey forProviderKind(ProviderKind kind) {
        return switch (kind) {
            case MASTER  -> PROVIDER_KIND_MASTER;
            case SHOP    -> PROVIDER_KIND_SHOP;
            case SUPPORT -> PROVIDER_KIND_SUPPORT;
        };
    }

    public static I18nKey forPromotionReason(PromotionReason reason) {
        return switch (reason) {
            case TOP_RATED -> PROMOTION_REASON_TOP_RATED;
        };
    }



    public static I18nKey forEntityType(EntityType entityType) {
        return switch (entityType) {
            case ADVERTISEMENT -> ENTITY_TYPE_ADVERTISEMENT;
            case USER          -> ENTITY_TYPE_USER;
            case USER_SETTINGS -> ENTITY_TYPE_USER_SETTINGS;
            case TAXON         -> ENTITY_TYPE_TAXON;
            case PROVIDER_PROFILE -> ENTITY_TYPE_PROVIDER_PROFILE;
            case FEEDBACK -> ENTITY_TYPE_FEEDBACK;
            case FEEDBACK_COMMENT -> ENTITY_TYPE_FEEDBACK_COMMENT;
        };
    }

    public String toTestId() {
        return name().toLowerCase().replace('_', '-');
    }
}
