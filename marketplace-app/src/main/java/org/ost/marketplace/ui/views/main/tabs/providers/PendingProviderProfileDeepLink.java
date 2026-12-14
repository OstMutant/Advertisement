package org.ost.marketplace.ui.views.main.tabs.providers;

/** Session attribute holding a provider id from the providers deep link until ProvidersView consumes it. */
record PendingProviderProfileDeepLink(Long providerId) {
}
