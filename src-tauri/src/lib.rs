mod access;
mod accounts;
mod curseforge;
mod downloads;
mod fabric;
mod game;
mod htr_client;
mod java;
mod manifest;
mod media;
mod microsoft;
mod paths;
mod resource_packs;
mod secrets;
mod skins;
mod system_info;
mod texture;
mod theme_pack;

// [FIXED] Keep long-running native work off the WebView thread and retain game children for shutdown.
use serde::{Deserialize, Serialize};
use std::{
    collections::HashMap,
    process::Child,
    sync::{
        atomic::{AtomicBool, Ordering},
        Arc, Mutex,
    },
};
use tauri::{
    menu::{Menu, MenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    Emitter, Manager,
};

#[derive(Default)]
struct LauncherState {
    children: Arc<Mutex<HashMap<u32, Child>>>,
    launch_cancelled: Arc<AtomicBool>,
    shutting_down: Arc<AtomicBool>,
    media_bridge: Arc<Mutex<Option<media::MediaBridgeSession>>>,
}

impl Drop for LauncherState {
    fn drop(&mut self) {
        self.shutting_down.store(true, Ordering::SeqCst);
        if let Ok(mut bridge) = self.media_bridge.lock() {
            bridge.take();
        }
        if let Ok(mut children) = self.children.lock() {
            for child in children.values_mut() {
                let _ = child.kill();
            }
        }
    }
}

#[derive(Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Account {
    pub id: String,
    #[serde(rename = "type")]
    pub account_type: String,
    pub username: String,
    #[serde(default)]
    pub uuid: Option<String>,
    #[serde(default)]
    pub xuid: Option<String>,
    #[serde(default)]
    pub access_token: Option<String>,
    #[serde(default)]
    #[serde(skip_serializing)]
    pub refresh_token: Option<String>,
    #[serde(default)]
    pub expires_at: Option<u64>,
    #[serde(default)]
    pub profile: Option<serde_json::Value>,
    #[serde(default)]
    pub is_active: bool,
}

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct LaunchProgress {
    stage: String,
    progress: u8,
}

fn emit_launch_progress(app: &tauri::AppHandle, stage: &str, progress: u8) {
    if let Err(error) = app.emit(
        "htr-launch-progress",
        LaunchProgress {
            stage: stage.to_string(),
            progress,
        },
    ) {
        eprintln!("Could not report Minecraft launch progress: {error}");
    }
}

fn restore_main_window(app: &tauri::AppHandle) {
    let Some(window) = app.get_webview_window("main") else {
        eprintln!("Could not restore HTR Launcher: the main window is unavailable.");
        return;
    };
    if let Err(error) = window.show() {
        eprintln!("Could not show HTR Launcher from the system tray: {error}");
        return;
    }
    if let Err(error) = window.set_focus() {
        eprintln!("Could not focus HTR Launcher from the system tray: {error}");
    }
}

fn require_access(app: &tauri::AppHandle) -> Result<(), String> {
    access::require_access(app)
}

async fn run_blocking<T: Send + 'static>(
    task: impl FnOnce() -> T + Send + 'static,
) -> Result<T, String> {
    tauri::async_runtime::spawn_blocking(task)
        .await
        .map_err(|_| "Background operation failed before completion.".into())
}

#[tauri::command]
fn get_machine_id() -> Result<String, String> {
    access::machine_id()
}

#[tauri::command]
async fn check_access(app: tauri::AppHandle) -> Result<access::AccessResponse, String> {
    run_blocking(move || access::check_access(&app)).await?
}

#[tauri::command]
async fn request_access(
    name: String,
    app: tauri::AppHandle,
) -> Result<access::AccessResponse, String> {
    run_blocking(move || access::request_access(&app, name)).await?
}

#[tauri::command]
async fn fetch_version_manifest(
    app: tauri::AppHandle,
) -> Result<manifest::VersionManifest, String> {
    require_access(&app)?;
    run_blocking(manifest::fetch_manifest).await?
}

#[tauri::command]
async fn authenticate_microsoft(app: tauri::AppHandle) -> Result<Account, String> {
    require_access(&app)?;
    run_blocking(accounts::authenticate_microsoft).await?
}

#[tauri::command]
fn authenticate_mojang(
    _username: String,
    _password: String,
    app: tauri::AppHandle,
) -> Result<Account, String> {
    require_access(&app)?;
    Err("Mojang password authentication is retired. Migrate your Mojang account to a Microsoft account, then sign in with Microsoft.".into())
}

#[tauri::command]
fn authenticate_offline(username: String, app: tauri::AppHandle) -> Result<Account, String> {
    require_access(&app)?;
    accounts::offline_account(username)
}

#[tauri::command]
async fn refresh_account(account: Account, app: tauri::AppHandle) -> Result<Account, String> {
    require_access(&app)?;
    run_blocking(move || accounts::refresh_account(account)).await?
}

#[tauri::command]
async fn upload_minecraft_skin(
    access_token: String,
    file_path: String,
    variant: String,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || skins::upload_skin(access_token, file_path, variant)).await?
}

#[tauri::command]
async fn reset_minecraft_skin(access_token: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || skins::reset_skin(access_token)).await?
}

#[tauri::command]
async fn save_account_skin(
    account_id: String,
    file_path: String,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    let app_data_dir = app
        .path()
        .app_data_dir()
        .map_err(|error| format!("Could not locate the launcher data folder: {error}"))?;
    run_blocking(move || skins::save_local_skin(&app_data_dir, &account_id, &file_path)).await?
}

#[tauri::command]
async fn delete_account_skin(account_id: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    let app_data_dir = app
        .path()
        .app_data_dir()
        .map_err(|error| format!("Could not locate the launcher data folder: {error}"))?;
    run_blocking(move || skins::delete_local_skin(&app_data_dir, &account_id)).await?
}

#[tauri::command]
async fn regenerate_launcher_theme_pack(
    game_dir: String,
    version_id: String,
    theme: htr_client::HtrThemeConfig,
    enabled: bool,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || theme_pack::regenerate(&game_dir, &version_id, &theme, enabled)).await?
}

#[tauri::command]
async fn launch_game(
    account: Account,
    version_id: String,
    game_dir: String,
    profile_name: String,
    java_path: String,
    jvm_args: Vec<String>,
    memory: game::Memory,
    resource_packs: Vec<String>,
    htr_theme: htr_client::HtrThemeConfig,
    apply_launcher_theme: bool,
    offline_skin_variant: Option<String>,
    app: tauri::AppHandle,
    state: tauri::State<'_, LauncherState>,
) -> Result<game::LaunchResult, String> {
    require_access(&app)?;
    let app_data_dir = app
        .path()
        .app_data_dir()
        .map_err(|error| format!("Could not locate the launcher data folder: {error}"))?;
    let account_id = account.id.clone();
    let account_type = account.account_type.clone();
    let theme_for_pack = htr_theme.clone();
    let game_dir_for_packs = game_dir.clone();
    let version_for_packs = version_id.clone();
    run_blocking(move || {
        if account_type == "offline" {
            if let Some(variant) = offline_skin_variant {
                skins::apply_offline_skin(
                    &game_dir_for_packs,
                    &app_data_dir,
                    &account_id,
                    &variant,
                    &version_for_packs,
                )?;
            } else {
                skins::disable_offline_skin(&game_dir_for_packs)?;
            }
        }
        if apply_launcher_theme {
            theme_pack::regenerate(
                &game_dir_for_packs,
                &version_for_packs,
                &theme_for_pack,
                true,
            )?;
        } else {
            theme_pack::disable(&game_dir_for_packs)?;
        }
        Ok::<(), String>(())
    })
    .await??;
    let children = Arc::clone(&state.children);
    let launch_cancelled = Arc::clone(&state.launch_cancelled);
    let shutting_down = Arc::clone(&state.shutting_down);
    launch_cancelled.store(false, Ordering::SeqCst);
    run_blocking(move || {
        let mut report_progress = |stage: &str, progress: u8| {
            emit_launch_progress(&app, stage, progress);
        };
        report_progress("Preparing launch", 2);
        if version_id.starts_with("fabric-loader-") && version_id.ends_with("-1.21.11") {
            report_progress("Preparing the HTR Client mod", 5);
            htr_client::install_overlay(&game_dir, &version_id)?;
            htr_client::write_launcher_config(
                &game_dir,
                env!("CARGO_PKG_VERSION"),
                &account.username,
                &profile_name,
                &htr_theme,
            )?;
        }
        let result = game::launch(
            account,
            &version_id,
            &game_dir,
            &java_path,
            &jvm_args,
            &memory,
            &resource_packs,
            app.clone(),
            &children,
            &launch_cancelled,
            &mut report_progress,
        );
        if shutting_down.load(Ordering::SeqCst) {
            if let Ok(mut children) = children.lock() {
                for child in children.values_mut() {
                    let _ = child.kill();
                }
                children.clear();
            }
        }
        result
    })
    .await?
}

#[tauri::command]
fn is_game_running(
    app: tauri::AppHandle,
    state: tauri::State<'_, LauncherState>,
) -> Result<bool, String> {
    require_access(&app)?;
    let mut children = state
        .children
        .lock()
        .map_err(|_| "Game process tracker is unavailable.".to_string())?;
    let mut finished = Vec::new();

    for (&pid, child) in children.iter_mut() {
        match child.try_wait() {
            Ok(Some(_)) => finished.push(pid),
            Ok(None) => {}
            Err(error) => {
                return Err(format!(
                    "Could not inspect Minecraft process {pid}: {error}"
                ));
            }
        }
    }

    for pid in finished {
        children.remove(&pid);
    }

    Ok(!children.is_empty())
}

#[tauri::command]
fn cancel_launch(
    app: tauri::AppHandle,
    state: tauri::State<'_, LauncherState>,
) -> Result<(), String> {
    require_access(&app)?;
    state.launch_cancelled.store(true, Ordering::SeqCst);
    Ok(())
}

#[tauri::command]
async fn open_versions_folder(game_dir: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || {
        let versions_dir = std::path::PathBuf::from(game_dir).join("versions");
        paths::ensure_directory(&versions_dir)?;
        open::that(&versions_dir)
            .map_err(|error| format!("Could not open Minecraft versions folder: {error}"))
    })
    .await?
}

// [ADDED] Prepare a selected Minecraft version without spawning the game process.
#[tauri::command]
async fn prepare_minecraft_version(
    version_id: String,
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<bool, String> {
    require_access(&app)?;
    run_blocking(move || game::prepare(&version_id, &game_dir)).await?
}

#[tauri::command]
async fn list_local_versions(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(move || game::list_local_versions(&game_dir)).await?
}

#[tauri::command]
async fn detect_java(app: tauri::AppHandle) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(java::detect_java).await?
}

#[tauri::command]
async fn get_system_info(app: tauri::AppHandle) -> Result<system_info::SystemInfo, String> {
    require_access(&app)?;
    run_blocking(system_info::detect).await?
}

#[tauri::command]
async fn validate_texture_pack(
    path: String,
    app: tauri::AppHandle,
) -> Result<texture::TexturePackInfo, String> {
    require_access(&app)?;
    run_blocking(move || texture::validate(&path)).await?
}

#[tauri::command]
async fn copy_texture_pack(
    source_path: String,
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(move || texture::copy_to_game(&source_path, &game_dir)).await?
}

#[tauri::command]
async fn get_minecraft_directory(app: tauri::AppHandle) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(|| paths::minecraft_directory().map(|p| p.to_string_lossy().into_owned())).await?
}

#[tauri::command]
async fn list_resource_packs(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Vec<resource_packs::ResourcePackInfo>, String> {
    require_access(&app)?;
    run_blocking(move || resource_packs::list(&game_dir)).await?
}

#[tauri::command]
async fn set_resource_pack_enabled(
    game_dir: String,
    filename: String,
    enabled: bool,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || resource_packs::set_enabled(&game_dir, &filename, enabled)).await?
}

#[tauri::command]
async fn install_mod_from_url(
    game_dir: String,
    url: String,
    filename: String,
    expected_sha1: Option<String>,
    expected_sha512: Option<String>,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(move || {
        downloads::install_mod(
            &game_dir,
            &url,
            &filename,
            expected_sha1.as_deref(),
            expected_sha512.as_deref(),
        )
    })
    .await?
}

// [ADDED] Copy native file-drop JARs into the selected game's mods directory.
#[tauri::command]
async fn install_local_mods(
    game_dir: String,
    source_paths: Vec<String>,
    app: tauri::AppHandle,
) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(move || downloads::install_local_mods(&game_dir, &source_paths)).await?
}

// [ADDED] Enumerate installed mods in the native layer so user-selected paths stay outside frontend FS access.
#[tauri::command]
async fn list_installed_mods(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Vec<downloads::InstalledMod>, String> {
    require_access(&app)?;
    run_blocking(move || downloads::list_installed_mods(&game_dir)).await?
}

#[tauri::command]
async fn open_mods_folder(game_dir: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || {
        let mods_dir = downloads::ensure_mod_directory(&game_dir)?;
        open::that(&mods_dir).map_err(|error| format!("Could not open Mods folder: {error}"))
    })
    .await?
}

#[tauri::command]
async fn set_mod_enabled(
    game_dir: String,
    filename: String,
    enabled: bool,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || downloads::set_mod_enabled(&game_dir, &filename, enabled)).await?
}

#[tauri::command]
async fn uninstall_mod(
    game_dir: String,
    filename: String,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || downloads::uninstall_mod(&game_dir, &filename)).await?
}

#[tauri::command]
async fn download_texture_pack_from_url(
    game_dir: String,
    url: String,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(move || downloads::download_texture_pack(&game_dir, &url)).await?
}

#[tauri::command]
async fn install_fabric_loader(
    game_dir: String,
    mc_version: String,
    loader_version: String,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(move || fabric::install(&game_dir, &mc_version, &loader_version)).await?
}

#[tauri::command]
async fn search_curseforge(
    query: String,
    mc_version: String,
    mod_loader: String,
    sort_by_downloads: bool,
    app: tauri::AppHandle,
) -> Result<Vec<curseforge::CurseForgeMod>, String> {
    require_access(&app)?;
    run_blocking(move || curseforge::search(&query, &mc_version, &mod_loader, sort_by_downloads))
        .await?
}

#[tauri::command]
async fn curseforge_get_mod_details(
    mod_id: u64,
    app: tauri::AppHandle,
) -> Result<curseforge::CurseForgeModDetails, String> {
    require_access(&app)?;
    run_blocking(move || curseforge::get_mod_details(mod_id)).await?
}

#[tauri::command]
async fn curseforge_get_mod_files(
    mod_id: u64,
    mc_version: String,
    mod_loader: String,
    app: tauri::AppHandle,
) -> Result<Vec<curseforge::CurseForgeFile>, String> {
    require_access(&app)?;
    run_blocking(move || curseforge::get_mod_files(mod_id, &mc_version, &mod_loader)).await?
}

#[tauri::command]
async fn media_get_game_bridge(
    game_dir: String,
    version_id: String,
    app: tauri::AppHandle,
    state: tauri::State<'_, LauncherState>,
) -> Result<media::MediaBridgeConfig, String> {
    require_access(&app)?;
    let bridge = Arc::clone(&state.media_bridge);
    run_blocking(move || media::get_or_start_bridge(&bridge, &game_dir, &version_id)).await?
}

#[tauri::command]
async fn media_get_state(
    artwork_key: String,
    app: tauri::AppHandle,
) -> Result<media::MediaState, String> {
    require_access(&app)?;
    run_blocking(move || media::get_state(&artwork_key)).await?
}

#[tauri::command]
async fn media_select_source(
    source_id: String,
    app: tauri::AppHandle,
) -> Result<media::MediaState, String> {
    require_access(&app)?;
    run_blocking(move || media::select_source(&source_id)).await?
}

#[tauri::command]
async fn media_send_command(
    action: String,
    position_ms: Option<u64>,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || media::command(&action, position_ms)).await?
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_fs::init())
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_shell::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .setup(|app| {
            if let Err(error) = secrets::remove_legacy_media_credential() {
                eprintln!("Could not clear obsolete media credential: {error}");
            }
            let show = MenuItem::with_id(app, "show", "Show HTR Launcher", true, None::<&str>)?;
            let quit = MenuItem::with_id(app, "quit", "Quit HTR Launcher", true, None::<&str>)?;
            let menu = Menu::with_items(app, &[&show, &quit])?;
            let icon = app.default_window_icon().cloned().ok_or_else(|| {
                std::io::Error::new(
                    std::io::ErrorKind::NotFound,
                    "The HTR Launcher tray icon is not configured.",
                )
            })?;
            TrayIconBuilder::new()
                .icon(icon)
                .tooltip("HTR Launcher")
                .menu(&menu)
                .on_menu_event(|app, event| match event.id().as_ref() {
                    "show" => restore_main_window(app),
                    "quit" => app.exit(0),
                    _ => {}
                })
                .on_tray_icon_event(|tray, event| {
                    if let TrayIconEvent::Click {
                        button: MouseButton::Left,
                        button_state: MouseButtonState::Up,
                        ..
                    } = event
                    {
                        restore_main_window(tray.app_handle());
                    }
                })
                .build(app)?;
            Ok(())
        })
        .manage(LauncherState::default())
        .invoke_handler(tauri::generate_handler![
            get_machine_id,
            request_access,
            check_access,
            fetch_version_manifest,
            authenticate_microsoft,
            authenticate_mojang,
            authenticate_offline,
            refresh_account,
            upload_minecraft_skin,
            reset_minecraft_skin,
            save_account_skin,
            delete_account_skin,
            regenerate_launcher_theme_pack,
            launch_game,
            is_game_running,
            cancel_launch,
            open_versions_folder,
            prepare_minecraft_version,
            list_local_versions,
            detect_java,
            get_system_info,
            validate_texture_pack,
            copy_texture_pack,
            get_minecraft_directory,
            list_resource_packs,
            set_resource_pack_enabled,
            install_mod_from_url,
            install_local_mods,
            list_installed_mods,
            open_mods_folder,
            set_mod_enabled,
            uninstall_mod,
            install_fabric_loader,
            download_texture_pack_from_url,
            search_curseforge,
            curseforge_get_mod_details,
            curseforge_get_mod_files,
            media_get_game_bridge,
            media_get_state,
            media_select_source,
            media_send_command
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
