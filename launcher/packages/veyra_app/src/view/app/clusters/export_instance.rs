//! Export an instance to a local file. Veyra has no cloud sharing, so this only writes
//! either a Veyra archive (keeps launcher metadata) or a plain `.mrpack` for other launchers.

use freya::prelude::*;
use veyra_core::clusters::{ExportMode, ExportOptions, SettingsChoice};

use crate::components::{Button, OverlayPopup};
use crate::hooks::{exporting, use_dispatch};
use crate::i18n::{t, tf};
use crate::theme::{colors, rounded, text_size};
use crate::ui::border_all_color;

const DIALOG_WIDTH: f32 = 440.;

#[derive(PartialEq)]
pub struct ExportInstanceModal {
    cluster_id: i64,
    name: String,
    on_close: EventHandler<()>,
}

impl ExportInstanceModal {
    pub fn new(cluster_id: i64, name: String, on_close: impl Into<EventHandler<()>>) -> Self {
        Self { cluster_id, name, on_close: on_close.into() }
    }
}

impl Component for ExportInstanceModal {
    fn render(&self) -> impl IntoElement {
        let dispatch = use_dispatch();
        let compatible = use_state(|| false);
        let with_settings = use_state(|| true);
        let cluster_id = self.cluster_id;
        let busy = exporting(cluster_id);

        let close_scrim = self.on_close.clone();
        let close_cancel = self.on_close.clone();
        let close_export = self.on_close.clone();

        let option = |text: &'static str, on: bool, mut state: State<bool>, value: bool| {
            let button = Button::new().small().on_press(move |_| state.set(value)).text(t(text));
            if on { button.primary() } else { button.secondary() }
        };

        OverlayPopup::new().on_close(move |()| close_scrim.call(())).child(
            rect()
                .width(Size::window_percent(100.))
                .height(Size::window_percent(100.))
                .center()
                .child(
                    rect()
                        .vertical()
                        .width(Size::px(DIALOG_WIDTH))
                        .max_width(Size::window_percent(92.))
                        .spacing(16.)
                        .padding(Gaps::new_all(20.))
                        .corner_radius(rounded(16.))
                        .background(colors::page_elevated())
                        .border(border_all_color(1., colors::component_border()))
                        .child(
                            label()
                                .text(tf("veyra.export.title", &[&self.name]))
                                .font_size(text_size(18.))
                                .font_weight(FontWeight::SEMI_BOLD)
                                .color(colors::fg_primary()),
                        )
                        .child(
                            label()
                                .text(t("veyra.export.format"))
                                .font_size(text_size(12.))
                                .color(colors::fg_secondary()),
                        )
                        .child(
                            rect()
                                .horizontal()
                                .spacing(8.)
                                .child(option("veyra.export.veyra", !*compatible.read(), compatible, false))
                                .child(option("veyra.export.mrpack", *compatible.read(), compatible, true)),
                        )
                        .child(
                            label()
                                .text(t("veyra.export.settings"))
                                .font_size(text_size(12.))
                                .color(colors::fg_secondary()),
                        )
                        .child(
                            rect()
                                .horizontal()
                                .spacing(8.)
                                .child(option("veyra.export.settings_all", *with_settings.read(), with_settings, true))
                                .child(option("veyra.export.settings_none", !*with_settings.read(), with_settings, false)),
                        )
                        .child(
                            rect()
                                .horizontal()
                                .width(Size::fill())
                                .main_align(Alignment::End)
                                .spacing(8.)
                                .child(
                                    Button::new()
                                        .secondary()
                                        .on_press(move |_| close_cancel.call(()))
                                        .text(t("veyra.common.cancel")),
                                )
                                .child(
                                    Button::new()
                                        .primary()
                                        .disabled(busy)
                                        .on_press(move |_| {
                                            let mode = if *compatible.read() {
                                                ExportMode::Compatibility
                                            } else {
                                                ExportMode::OneClient
                                            };
                                            let mut options = ExportOptions::new(mode);
                                            if *with_settings.read() {
                                                options.settings = SettingsChoice::All;
                                            }
                                            dispatch.export_cluster(cluster_id, options);
                                            close_export.call(());
                                        })
                                        .text(t("veyra.export.action")),
                                ),
                        ),
                ),
        )
    }
}
