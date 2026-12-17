use std::sync::Arc;

use anyhow::bail;
use veyra_cli::ipc::{self, Incoming, Listener};
use veyra_cli::{Command, Host, Output, Reply};
use veyra_common::paths;
use veyra_core::LauncherState;

use crate::{events, term};

pub async fn run(listener: Option<Listener>, command: Command) -> i32 {
    if matches!(command, Command::Recovery(_)) {
        ipc::hold();
    }
    if let Some(listener) = listener {
        ipc::listen(listener, false);
    }

    if let Command::Recovery(command) = command {
        if let Err(err) = locate().await {
            eprintln!("{} {err:#}", console::style("error:").red());
            return 1;
        }
        let (out, replies) = Output::channel();
        tokio::spawn(veyra_cli::recover(command, out));
        return print(replies).await;
    }

    if let Command::Setup(args) = &command
        && let Err(err) = veyra_cli::prepare_setup(args).await
    {
        eprintln!("{} {err:#}", console::style("error:").red());
        return 1;
    }

    let state = match start().await {
        Ok(state) => state,
        Err(err) => {
            eprintln!("{} {err:#}", console::style("error:").red());
            return 1;
        }
    };

    serve(Arc::clone(&state));

    let (out, replies) = Output::channel();
    tokio::spawn(veyra_cli::run(
        Host::Headless,
        Arc::clone(&state),
        command,
        out,
    ));

    let code = print(replies).await;
    ipc::release().await;
    ipc::settle().await;
    veyra_core::shutdown(&state).await;
    code
}

async fn print(mut replies: tokio::sync::mpsc::UnboundedReceiver<Reply>) -> i32 {
    while let Some(reply) = replies.recv().await {
        if let Reply::Exit(code) = reply {
            return code;
        }
        term::print_reply(reply);
    }
    1
}

async fn locate() -> anyhow::Result<()> {
    if !veyra_cli::is_set_up() {
        bail!("Veyra Client is not set up yet, run `veyra setup` or open Veyra Client");
    }

    let settings = veyra_core::settings::store::load_settings(None).await;
    if let Some(dir) = settings.data_dir {
        if veyra_core::relocate::incomplete(&dir) {
            bail!("a move of the game data folder never finished, open Veyra Client to finish it");
        }
        paths::set_data_dir(dir);
    }
    Ok(())
}

async fn start() -> anyhow::Result<Arc<LauncherState>> {
    locate().await?;

    let (bus, receiver) = veyra_events::EventBus::channel();
    events::spawn(receiver);

    let state = LauncherState::new(bus).await.map_err(|err| {
        anyhow::anyhow!("{err:#}, if the database is damaged try `veyra recovery restore`")
    })?;
    veyra_core::game::recover_sessions(&state).await;
    Ok(state)
}

fn serve(state: Arc<LauncherState>) {
    let Some(mut inbox) = ipc::take_inbox() else {
        return;
    };
    tokio::spawn(async move {
        while let Some(incoming) = inbox.recv().await {
            if let Incoming::Run(command, out) = incoming {
                if !matches!(
                    command,
                    Command::Ps
                        | Command::Stop(_)
                        | Command::Logs(_)
                        | Command::Stats { .. }
                        | Command::Info
                        | Command::Versions(_)
                        | Command::Changelog { .. }
                ) {
                    out.fail(
                        "another terminal is running a Veyra Client command, try again once it finishes or open Veyra Client",
                    );
                    continue;
                }
                tokio::spawn(veyra_cli::run(
                    Host::Headless,
                    Arc::clone(&state),
                    command,
                    out,
                ));
            }
        }
    });
}
