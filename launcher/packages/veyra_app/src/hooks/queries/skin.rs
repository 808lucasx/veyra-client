use bytes::Bytes;

/// The player's skin texture once it is loaded. Mojang's default skins aren't bundled,
/// so callers draw a neutral placeholder until then.
pub fn use_player_skin(uuid: String) -> Option<Bytes> {
    let profile = super::use_player_profile(uuid, None::<String>);
    let skin_url = crate::hooks::settled_or_loading(&profile).and_then(|profile| profile.skin_url);
    let skin_query = super::use_cached_image(skin_url.clone(), 256);
    crate::hooks::loaded_image(skin_url.as_deref(), &skin_query).map(|(_, bytes)| bytes)
}
