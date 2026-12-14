package org.ost.marketplace.ui.views.main.tabs.advertisements;

/** Session attribute holding an ad id from the /ads deep link until AdvertisementsView consumes it. */
record PendingAdvertisementDeepLink(Long adId) {
}
