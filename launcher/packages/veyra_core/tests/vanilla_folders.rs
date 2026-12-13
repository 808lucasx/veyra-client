#![cfg(debug_assertions)]

use std::fs;
use veyra_common::domain::GameLoader;
use veyra_common::paths::{self, VanillaFolder};
use veyra_core::clusters::CreateClusterOptions;

#[tokio::test]
async fn vanilla_folder_choices_survive_reload_but_do_not_leak_between_instances() {
    let state = veyra_core::dev::ephemeral_state().await.unwrap();
    let global = state.settings.read().global_game_settings.clone();
    let mut ids = Vec::new();
    for name in ["First", "Second"] {
        let options = CreateClusterOptions::new(name, "1.21.1", GameLoader::Fabric);
        let cluster = state.clusters.create(&global, options).await.unwrap();
        ids.push(cluster.id);
    }
    let first = state.clusters.get(ids[0]).await.unwrap();
    let second = state.clusters.get(ids[1]).await.unwrap();
    let original = first.game_dir().unwrap();
    let shots = VanillaFolder::Screenshots;
    let packs = VanillaFolder::ResourcePacks;
    assert!(!first.uses_vanilla_folder(shots));
    assert!(!first.uses_vanilla_folder(packs));
    assert_eq!(
        first.screenshots_dir().unwrap(),
        original.join("screenshots")
    );

    // Simulate saved preferences in the ephemeral launcher, without creating
    // any files or directories under the developer's official Minecraft root.
    for folder in [packs, shots] {
        let marker = folder.marker(first.id).unwrap();
        fs::create_dir_all(marker.parent().unwrap()).unwrap();
        fs::write(marker, []).unwrap();
        assert!(first.uses_vanilla_folder(folder));
        assert!(!second.uses_vanilla_folder(folder));
    }
    let reopened = state.clusters.get(first.id).await.unwrap();
    assert_eq!(reopened.game_dir().unwrap(), original);
    if let Some(root) = paths::vanilla_minecraft_dir() {
        assert_eq!(
            reopened.screenshots_dir().unwrap(),
            root.join("screenshots")
        );
    }
    for folder in [packs, shots] {
        state
            .clusters
            .set_vanilla_folder(first.id, folder, false)
            .await
            .unwrap();
        assert!(!reopened.uses_vanilla_folder(folder));
        if folder == packs {
            assert!(reopened.uses_vanilla_folder(shots));
        }
    }
    assert_eq!(
        reopened.screenshots_dir().unwrap(),
        original.join("screenshots")
    );
    assert_eq!(reopened.game_dir().unwrap(), original);
}
