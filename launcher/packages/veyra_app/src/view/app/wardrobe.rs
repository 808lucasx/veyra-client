//! Veyra wardrobe: browse the cosmetics catalog and equip/unequip items.
//! Every cosmetic is free, so there is no ownership state, only what is equipped.

use std::sync::Arc;

use freya::prelude::*;
use veyra_auth::MinecraftAccount;
use veyra_services::{Catalog, Cosmetic, Loadout};

use crate::components::{Button, ScrollArea};
use crate::hooks::{loaded_image, try_default_account, use_cached_image, use_current_account};
use crate::i18n::t;
use crate::theme::{colors, text_size};
use crate::ui::centered_note;

const CARD_W: f32 = 132.;
const PREVIEW_H: f32 = 160.;

#[derive(PartialEq)]
pub struct Wardrobe;

impl Component for Wardrobe {
    fn render(&self) -> impl IntoElement {
        let current = use_current_account();
        let account = try_default_account(&current).filter(MinecraftAccount::is_microsoft);

        let body: Element = match account {
            Some(account) if !account.needs_sign_in() => WardrobeBody {
                key: DiffKey::None,
                account: Arc::new(account.clone()),
            }
            .key(account.id)
            .into_element(),
            _ => centered_note(t("veyra.wardrobe.needs_account")),
        };

        rect()
            .vertical()
            .width(Size::fill())
            .height(Size::fill())
            .overflow(Overflow::Clip)
            .child(
                ScrollArea::new().width(Size::fill()).height(Size::fill()).child(
                    rect()
                        .vertical()
                        .width(Size::fill())
                        .padding(Gaps::new(0., 40., 40., 40.))
                        .spacing(24.)
                        .child(header())
                        .child(body),
                ),
            )
    }
}

fn header() -> Element {
    rect()
        .vertical()
        .spacing(2.)
        .child(
            label()
                .text(t("veyra.wardrobe.title"))
                .font_size(text_size(32.))
                .font_weight(FontWeight::BOLD)
                .color(colors::fg_primary()),
        )
        .child(
            label()
                .text(t("veyra.wardrobe.description"))
                .font_size(text_size(13.))
                .color(colors::fg_secondary()),
        )
        .into_element()
}

#[derive(Clone, PartialEq)]
enum Load {
    Loading,
    Failed(String),
    Ready { catalog: Arc<Catalog>, loadout: Loadout },
}

struct WardrobeBody {
    key: DiffKey,
    account: Arc<MinecraftAccount>,
}

impl PartialEq for WardrobeBody {
    fn eq(&self, other: &Self) -> bool {
        self.key == other.key && self.account.id == other.account.id
    }
}

impl KeyExt for WardrobeBody {
    fn key_mut(&mut self) -> &mut DiffKey {
        &mut self.key
    }
}

impl Component for WardrobeBody {
    fn render(&self) -> impl IntoElement {
        let mut state = use_state(|| Load::Loading);
        let mut pending = use_state(|| None::<String>);
        let account = self.account.clone();

        use_hook({
            let account = account.clone();
            move || {
                spawn(async move {
                    let loaded = async {
                        let catalog = veyra_services::catalog().await?;
                        let loadout = veyra_services::loadout(&account).await?;
                        Ok::<_, veyra_services::ServicesError>(Load::Ready { catalog, loadout })
                    }
                    .await;
                    state.set(loaded.unwrap_or_else(|err| Load::Failed(err.to_string())));
                });
            }
        });

        let (catalog, loadout) = match &*state.read() {
            Load::Loading => return centered_note(t("veyra.wardrobe.loading")),
            Load::Failed(err) => return centered_note(err),
            Load::Ready { catalog, loadout } => (catalog.clone(), loadout.clone()),
        };

        let busy = pending.read().clone();
        let cards: Vec<Element> = catalog
            .cosmetics
            .iter()
            .map(|cosmetic| {
                let equipped = loadout.get(&cosmetic.slot) == Some(&cosmetic.id);
                let on_toggle = {
                    let account = account.clone();
                    let cosmetic = cosmetic.clone();
                    EventHandler::new(move |()| {
                        if pending.read().is_some() {
                            return;
                        }
                        pending.set(Some(cosmetic.id.clone()));
                        let account = account.clone();
                        let cosmetic = cosmetic.clone();
                        spawn(async move {
                            let id = (!equipped).then_some(cosmetic.id.as_str());
                            match veyra_services::set_slot(&account, &cosmetic.slot, id).await {
                                Ok(loadout) => {
                                    let current = state.read().clone();
                                    if let Load::Ready { catalog, .. } = current {
                                        state.set(Load::Ready { catalog, loadout });
                                    }
                                }
                                Err(err) => tracing::warn!("could not update cosmetics: {err}"),
                            }
                            pending.set(None);
                        });
                    })
                };
                CosmeticCard {
                    key: DiffKey::None,
                    equipped,
                    busy: busy.as_deref() == Some(cosmetic.id.as_str()),
                    cosmetic: cosmetic.clone(),
                    on_toggle,
                }
                .key(cosmetic.id.clone())
                .into_element()
            })
            .collect();

        rect()
            .horizontal()
            .width(Size::fill())
            .content(Content::wrap())
            .spacing(16.)
            .children(cards)
            .into_element()
    }
}

#[derive(PartialEq)]
struct CosmeticCard {
    key: DiffKey,
    cosmetic: Cosmetic,
    equipped: bool,
    busy: bool,
    on_toggle: EventHandler<()>,
}

impl KeyExt for CosmeticCard {
    fn key_mut(&mut self) -> &mut DiffKey {
        &mut self.key
    }
}

impl Component for CosmeticCard {
    fn render(&self) -> impl IntoElement {
        let preview_url = self.cosmetic.preview_url();
        let image = use_cached_image(Some(preview_url.clone()), 512);
        let preview: Element = match loaded_image(Some(&preview_url), &image) {
            Some(source) => ImageViewer::new(source)
                .width(Size::fill())
                .height(Size::px(PREVIEW_H))
                .aspect_ratio(AspectRatio::Min)
                .into_element(),
            None => rect().width(Size::fill()).height(Size::px(PREVIEW_H)).into_element(),
        };

        let on_toggle = self.on_toggle.clone();
        let button = Button::new()
            .small()
            .width(Size::fill())
            .disabled(self.busy)
            .on_press(move |_| on_toggle.call(()));
        let button = if self.equipped {
            button.secondary().text(t("veyra.wardrobe.unequip"))
        } else {
            button.primary().text(t("veyra.wardrobe.equip"))
        };

        rect()
            .vertical()
            .width(Size::px(CARD_W))
            .padding(10.)
            .spacing(8.)
            .corner_radius(10.)
            .background(if self.equipped { colors::selection_bg() } else { colors::card() })
            .child(preview)
            .child(
                label()
                    .text(self.cosmetic.name.clone())
                    .font_size(text_size(13.))
                    .font_weight(FontWeight::SEMI_BOLD)
                    .max_lines(1)
                    .color(colors::fg_primary()),
            )
            .child(button)
    }
}
