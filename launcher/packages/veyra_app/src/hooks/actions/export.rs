//! Local instance export (.mrpack / OneClient-compatible share archive written to disk).

use std::path::PathBuf;
use std::sync::atomic::{AtomicI64, Ordering};

use freya::prelude::spawn_global;
use veyra_content::modpacks::{SHARE_EXTENSION, SettingFile, ShareExportReport};
use veyra_core::clusters::{ExportMode, ExportOptions, export_cluster_with, list_embedded_files, list_setting_files};
use veyra_cluster::ClusterManager;
use veyra_db::models::ClusterId;
use veyra_events::GroupedProgressSession;

use super::Actions;
use crate::components::IconType;
use crate::i18n::{t, tf};
use crate::launcher::{self, off_ui};
use crate::utils::{count_label, listed};

const NOT_EXPORTING: i64 = -1;

static EXPORTING: AtomicI64 = AtomicI64::new(NOT_EXPORTING);

struct ExportSlot;

impl ExportSlot {
    fn claim(cluster_id: ClusterId) -> Option<Self> {
        EXPORTING
            .compare_exchange(
                NOT_EXPORTING,
                cluster_id,
                Ordering::AcqRel,
                Ordering::Acquire,
            )
            .is_ok()
            .then_some(Self)
    }
}

impl Drop for ExportSlot {
    fn drop(&mut self) {
        EXPORTING.store(NOT_EXPORTING, Ordering::Release);
    }
}

#[must_use]
pub fn exporting(cluster_id: ClusterId) -> bool {
    EXPORTING.load(Ordering::Acquire) == cluster_id
}

impl Actions {
    fn claim_export(&self, cluster_id: ClusterId) -> Option<ExportSlot> {
        if super::modpacks::modpack_job_running(cluster_id) {
            self.notify(t("oneclient.actions.share.blocked.installing.title"))
                .body(t("oneclient.actions.share.blocked.installing.body"))
                .error()
                .send();
            return None;
        }
        if veyra_core::clusters::is_resetting(cluster_id) {
            self.notify(t("oneclient.actions.share.blocked.resetting.title"))
                .body(t("oneclient.actions.share.blocked.resetting.body"))
                .error()
                .send();
            return None;
        }
        if self.refuse_during_update_check(cluster_id) {
            return None;
        }
        if super::external_import::import_running() {
            self.notify(t("oneclient.actions.share.blocked.importing.title"))
                .body(t("oneclient.actions.share.blocked.importing.body"))
                .error()
                .send();
            return None;
        }
        let slot = ExportSlot::claim(cluster_id);
        if slot.is_none() {
            self.notify(t("oneclient.actions.share.blocked.exporting.title"))
                .body(t("oneclient.actions.share.blocked.exporting.body"))
                .error()
                .send();
        }
        slot
    }

    pub fn export_cluster(&self, cluster_id: ClusterId, options: ExportOptions) {
        let Some(slot) = self.claim_export(cluster_id) else {
            return;
        };
        let actions = self.clone();
        spawn_global(async move {
            let _slot = slot;
            let Ok(state) = launcher::state() else { return };

            let cluster = match state.clusters.get(cluster_id).await {
                Ok(cluster) => cluster,
                Err(err) => {
                    actions.report_export_failure(&err.to_string());
                    return;
                }
            };

            let Some(dest) = pick_export_file(&cluster.name).await else {
                return;
            };

            let exported = off_ui({
                let state = state.clone();
                let dest = dest.clone();
                let title = tf("oneclient.actions.share.exporting", &[&cluster.name]);
                async move {
                    let session = GroupedProgressSession::start(&state.services.events, title);
                    let exported =
                        export_cluster_with(&state, cluster_id, &dest, options, Some(&session))
                            .await;
                    if exported.is_ok() {
                        session.finish();
                    } else {
                        session.abort();
                    }
                    exported
                }
            })
            .await;

            match exported {
                Ok(report) => actions.report_export(&cluster.name, &dest, &report),
                Err(err) => actions.report_export_failure(&err.to_string()),
            }
        });
    }

    fn report_export(
        &self,
        cluster_name: &str,
        dest: &std::path::Path,
        report: &ShareExportReport,
    ) {
        let file = dest
            .file_name()
            .map(|name| name.to_string_lossy().into_owned())
            .unwrap_or_else(|| cluster_name.to_string());

        let mut body = tf(
            "oneclient.actions.share.exported.body",
            &[&cluster_name, &file],
        );
        body.push_str(&export_details(report));

        let notification = self
            .notify(t("oneclient.actions.share.exported.title"))
            .body(body)
            .icon(IconType::Users01);
        if report.missing.is_empty() {
            notification.send();
        } else {
            notification.error().send();
        }
    }

    fn report_export_failure(&self, reason: &str) {
        tracing::error!("could not export an instance: {reason}");
        self.notify(t("oneclient.actions.share.failed"))
            .body(reason.to_string())
            .error()
            .send();
    }
}

pub async fn load_setting_files(cluster_id: ClusterId) -> Vec<SettingFile> {
    let Ok(state) = launcher::state() else {
        return Vec::new();
    };
    match off_ui(async move { list_setting_files(&state, cluster_id).await }).await {
        Ok(files) => files,
        Err(err) => {
            tracing::warn!(cluster_id, error = %err, "could not list the instance's settings files");
            Vec::new()
        }
    }
}

pub async fn load_embedded_files(
    cluster_id: ClusterId,
    mode: ExportMode,
) -> Option<Vec<SettingFile>> {
    let state = launcher::state().ok()?;
    off_ui(async move { list_embedded_files(&state, cluster_id, mode).await })
        .await
        .inspect_err(|err| {
            tracing::warn!(cluster_id, error = %err, "could not list the files the share would carry");
        })
        .ok()
}

async fn pick_export_file(cluster_name: &str) -> Option<PathBuf> {
    let stem = ClusterManager::sanitize_name(cluster_name);
    let stem = if stem.is_empty() {
        "instance".to_string()
    } else {
        stem
    };

    let mut dialog = rfd::AsyncFileDialog::new()
        .set_title(t("oneclient.actions.share.dialog.title"))
        .set_file_name(format!("{stem}.{SHARE_EXTENSION}"))
        .add_filter(
            t("oneclient.actions.share.dialog.filter"),
            &[SHARE_EXTENSION],
        );
    if let Some(dir) =
        directories::UserDirs::new().and_then(|dirs| dirs.download_dir().map(PathBuf::from))
    {
        dialog = dialog.set_directory(dir);
    }

    let mut path = dialog.save_file().await?.path().to_path_buf();
    if path.extension().and_then(|ext| ext.to_str()) != Some(SHARE_EXTENSION) {
        path.set_extension(SHARE_EXTENSION);
    }
    Some(path)
}

fn export_details(report: &ShareExportReport) -> String {
    let mut body = String::new();
    if !report.embedded.is_empty() {
        body.push(' ');
        body.push_str(&tf(
            "oneclient.actions.share.exported.embedded",
            &[&count_label(
                report.embedded.len(),
                t("oneclient.actions.share.file.one"),
                t("oneclient.actions.share.file.other"),
            )],
        ));
    }
    if report.settings > 0 {
        body.push(' ');
        body.push_str(&count_label(
            report.settings,
            t("oneclient.actions.share.exported.settings.one"),
            t("oneclient.actions.share.exported.settings.other"),
        ));
    }
    if !report.skipped_settings.is_empty() {
        body.push(' ');
        body.push_str(&tf(
            "oneclient.actions.share.exported.skipped_settings",
            &[
                &count_label(
                    report.skipped_settings.len(),
                    t("oneclient.actions.share.settings_file.one"),
                    t("oneclient.actions.share.settings_file.other"),
                ),
                &listed(report.skipped_settings.iter().cloned()),
            ],
        ));
    }
    if !report.missing.is_empty() {
        body.push(' ');
        body.push_str(&tf(
            "oneclient.actions.share.exported.missing",
            &[
                &count_label(
                    report.missing.len(),
                    t("oneclient.actions.share.file.one"),
                    t("oneclient.actions.share.file.other"),
                ),
                &listed(report.missing.iter().cloned()),
            ],
        ));
    }
    body
}
