package gg.veyra.client.emotes.duo

import gg.veyra.client.network.http.responses.SharedEmotePrivacy

enum class DuoEmoteRequests(internal val privacy: SharedEmotePrivacy) {
    EVERYONE(SharedEmotePrivacy.Everyone),
    FRIENDS(SharedEmotePrivacy.Friends),
    NOBODY(SharedEmotePrivacy.Nobody);

    companion object {
        fun of(privacy: SharedEmotePrivacy): DuoEmoteRequests = entries.firstOrNull { it.privacy == privacy } ?: EVERYONE
    }
}
