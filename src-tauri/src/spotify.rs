use crate::{paths, secrets};
use base64::{engine::general_purpose::URL_SAFE_NO_PAD, Engine};
use reqwest::blocking::{Client, Response};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::{
    fs::{self, OpenOptions},
    io::{Cursor, Read, Write},
    net::{TcpListener, TcpStream},
    path::Path,
    sync::{
        atomic::{AtomicBool, Ordering},
        Arc, Mutex, OnceLock,
    },
    thread::{self, JoinHandle},
    time::{Duration, Instant},
};
use tiny_http::{Request, Response as BridgeResponse, Server, StatusCode};

const AUTHORIZE_URL: &str = "https://accounts.spotify.com/authorize";
const TOKEN_URL: &str = "https://accounts.spotify.com/api/token";
const API_URL: &str = "https://api.spotify.com/v1";
const SCOPES: &str =
    "user-read-playback-state user-modify-playback-state user-read-currently-playing";
const BRIDGE_BODY_LIMIT: u64 = 16 * 1024;
pub const TAN_CLIENT_FILE_NAME: &str = "tansclient-0.1.0+mc1.21.11.jar";
const LEGACY_OVERLAY_FILE_NAME: &str = "tans-spotify-overlay-1.0.0.jar";
const TAN_CLIENT_JAR: &[u8] = include_bytes!("../resources/tansclient-0.1.0+mc1.21.11.jar");
static SPOTIFY_ACCESS_TOKEN_CACHE: OnceLock<Mutex<AccessTokenCache>> = OnceLock::new();
static SPOTIFY_HTTP_CLIENT: OnceLock<Result<Client, String>> = OnceLock::new();

#[derive(Clone, Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SpotifyAccount {
    pub id: String,
    pub display_name: String,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SpotifyTrack {
    pub uri: String,
    pub name: String,
    pub artists: Vec<String>,
    pub album: String,
    pub duration_ms: u64,
}

#[derive(Clone, Debug, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SpotifyPlayback {
    pub is_playing: bool,
    pub progress_ms: Option<u64>,
    pub device_name: Option<String>,
    pub track: Option<SpotifyTrack>,
}

#[derive(Clone, Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SpotifyBridgeConfig {
    pub port: u16,
    pub token: String,
}

#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct HtrThemeConfig {
    pub theme: String,
    pub primary_color: String,
    pub accent_color: String,
    pub background_color: String,
    pub gradient_start: String,
    pub gradient_end: String,
    pub corner_radius: u8,
    pub font_family: String,
    pub blur_enabled: bool,
}

#[derive(Debug, Deserialize)]
struct OAuthTokens {
    access_token: String,
    refresh_token: Option<String>,
    expires_in: u64,
}

#[derive(Debug, Deserialize)]
struct ProfileResponse {
    id: String,
    display_name: Option<String>,
}

#[derive(Debug, Deserialize)]
struct TrackResponse {
    uri: String,
    name: String,
    artists: Vec<ArtistResponse>,
    album: AlbumResponse,
    duration_ms: u64,
}

#[derive(Debug, Deserialize)]
struct ArtistResponse {
    name: String,
}

#[derive(Debug, Deserialize)]
struct AlbumResponse {
    name: String,
}

#[derive(Debug, Deserialize)]
struct SearchResponse {
    tracks: SearchTracksResponse,
}

#[derive(Debug, Deserialize)]
struct SearchTracksResponse {
    items: Vec<TrackResponse>,
}

#[derive(Debug, Deserialize)]
struct PlaybackResponse {
    is_playing: bool,
    progress_ms: Option<u64>,
    device: Option<DeviceResponse>,
    item: Option<TrackResponse>,
}

#[derive(Debug, Deserialize)]
struct DeviceResponse {
    name: String,
}

struct LoopbackCallback {
    code: String,
    state: String,
}

pub struct SpotifyBridgeSession {
    client_id: String,
    config: SpotifyBridgeConfig,
    stop: Arc<AtomicBool>,
    thread: Option<JoinHandle<()>>,
}

#[derive(Default)]
struct AccessTokenCache {
    token: Option<CachedAccessToken>,
}

struct CachedAccessToken {
    client_id: String,
    access_token: String,
    expires_at: Instant,
}

impl AccessTokenCache {
    fn get(&self, client_id: &str, now: Instant) -> Option<String> {
        self.token.as_ref().and_then(|cached| {
            (cached.client_id == client_id
                && cached.expires_at.saturating_duration_since(now) > Duration::from_secs(30))
            .then(|| cached.access_token.clone())
        })
    }

    fn store(
        &mut self,
        client_id: &str,
        access_token: String,
        expires_in: u64,
        now: Instant,
    ) -> Result<(), String> {
        let expires_at = now
            .checked_add(Duration::from_secs(expires_in))
            .ok_or_else(|| "Spotify returned an invalid access token expiry.".to_string())?;
        self.token = Some(CachedAccessToken {
            client_id: client_id.to_string(),
            access_token,
            expires_at,
        });
        Ok(())
    }
}

impl Drop for SpotifyBridgeSession {
    fn drop(&mut self) {
        self.stop.store(true, Ordering::SeqCst);
        self.thread.take();
    }
}

pub fn connect(client_id: &str) -> Result<SpotifyAccount, String> {
    let client_id = validate_client_id(client_id)?;
    let verifier = random_token()?;
    let state = random_token()?;
    let challenge = URL_SAFE_NO_PAD.encode(Sha256::digest(verifier.as_bytes()));
    let listener = TcpListener::bind("127.0.0.1:0")
        .map_err(|_| "Could not start the Spotify sign-in callback.".to_string())?;
    listener
        .set_nonblocking(true)
        .map_err(|_| "Could not configure the Spotify sign-in callback.".to_string())?;
    let address = listener
        .local_addr()
        .map_err(|_| "Could not read the Spotify sign-in callback address.".to_string())?;
    let redirect_uri = format!("http://127.0.0.1:{}/callback", address.port());

    let mut authorize_url = reqwest::Url::parse(AUTHORIZE_URL)
        .map_err(|_| "Spotify authorization URL is invalid.".to_string())?;
    authorize_url.query_pairs_mut().extend_pairs([
        ("client_id", client_id),
        ("response_type", "code"),
        ("redirect_uri", redirect_uri.as_str()),
        ("state", state.as_str()),
        ("scope", SCOPES),
        ("code_challenge_method", "S256"),
        ("code_challenge", challenge.as_str()),
    ]);
    open::that(authorize_url.as_str())
        .map_err(|_| "Could not open your browser for Spotify sign-in.".to_string())?;

    let callback = receive_callback(&listener, &state)?;
    let client = http_client()?;
    let response = client
        .post(TOKEN_URL)
        .form(&[
            ("client_id", client_id),
            ("grant_type", "authorization_code"),
            ("code", callback.code.as_str()),
            ("redirect_uri", redirect_uri.as_str()),
            ("code_verifier", verifier.as_str()),
        ])
        .send()
        .map_err(|_| "Could not exchange the Spotify authorization code.".to_string())?;
    let tokens = parse_token_response(response)?;
    let refresh_token = tokens
        .refresh_token
        .ok_or_else(|| "Spotify did not return a refresh token. Please reconnect.".to_string())?;
    let profile = profile_from_access_token(&client, &tokens.access_token)?;
    secrets::store_spotify_refresh_token(&refresh_token)?;
    cache_access_token(client_id, &tokens.access_token, tokens.expires_in)?;
    Ok(profile)
}

pub fn account(client_id: &str) -> Result<Option<SpotifyAccount>, String> {
    let client_id = validate_client_id(client_id)?;
    let Some(access_token) = access_token(client_id)? else {
        return Ok(None);
    };
    profile_from_access_token(&http_client()?, &access_token).map(Some)
}

pub fn disconnect() -> Result<(), String> {
    SPOTIFY_ACCESS_TOKEN_CACHE
        .get_or_init(|| Mutex::new(AccessTokenCache::default()))
        .lock()
        .map_err(|_| "Could not clear the Spotify sign-in session.".to_string())?
        .token = None;
    secrets::clear_spotify_refresh_token()
}

pub fn search_tracks(client_id: &str, query: &str) -> Result<Vec<SpotifyTrack>, String> {
    let client_id = validate_client_id(client_id)?;
    let query = query.trim();
    if query.is_empty() {
        return Err("Enter a song or artist to search Spotify.".into());
    }
    let access_token = require_access_token(client_id)?;
    let response = http_client()?
        .get(format!("{API_URL}/search"))
        .bearer_auth(access_token)
        .query(&[("q", query), ("type", "track"), ("limit", "10")])
        .send()
        .map_err(|_| "Could not search Spotify. Check your internet connection.".to_string())?;
    let search: SearchResponse = parse_api_response(response, "Spotify search failed.")?;
    Ok(search
        .tracks
        .items
        .into_iter()
        .map(track_from_response)
        .collect())
}

pub fn playback(client_id: &str) -> Result<Option<SpotifyPlayback>, String> {
    let client_id = validate_client_id(client_id)?;
    let access_token = require_access_token(client_id)?;
    let response = http_client()?
        .get(format!("{API_URL}/me/player"))
        .bearer_auth(access_token)
        .send()
        .map_err(|_| "Could not read Spotify playback status.".to_string())?;
    if response.status().as_u16() == 204 {
        return Ok(None);
    }
    let playback: PlaybackResponse =
        parse_api_response(response, "Could not read Spotify playback status.")?;
    Ok(Some(SpotifyPlayback {
        is_playing: playback.is_playing,
        progress_ms: playback.progress_ms,
        device_name: playback.device.map(|device| device.name),
        track: playback.item.map(track_from_response),
    }))
}

pub fn play_track(client_id: &str, uri: &str) -> Result<(), String> {
    if !uri.starts_with("spotify:track:") {
        return Err("Spotify returned an invalid track selection.".into());
    }
    let client_id = validate_client_id(client_id)?;
    let access_token = require_access_token(client_id)?;
    let response = http_client()?
        .put(format!("{API_URL}/me/player/play"))
        .bearer_auth(access_token)
        .json(&serde_json::json!({ "uris": [uri] }))
        .send()
        .map_err(|_| "Could not start Spotify playback.".to_string())?;
    parse_control_response(response, "Could not start Spotify playback.")
}

pub fn player_command(client_id: &str, action: &str) -> Result<(), String> {
    let client_id = validate_client_id(client_id)?;
    let access_token = require_access_token(client_id)?;
    let client = http_client()?;
    let response = match action {
        "pause" => empty_player_request(
            &client,
            reqwest::Method::PUT,
            format!("{API_URL}/me/player/pause"),
            &access_token,
        )
        .send(),
        "play" => empty_player_request(
            &client,
            reqwest::Method::PUT,
            format!("{API_URL}/me/player/play"),
            &access_token,
        )
        .send(),
        "next" => empty_player_request(
            &client,
            reqwest::Method::POST,
            format!("{API_URL}/me/player/next"),
            &access_token,
        )
        .send(),
        "previous" => empty_player_request(
            &client,
            reqwest::Method::POST,
            format!("{API_URL}/me/player/previous"),
            &access_token,
        )
        .send(),
        "toggle" => {
            let current = playback(client_id)?.ok_or_else(|| {
                "Open Spotify on a playback device before controlling music.".to_string()
            })?;
            if current.is_playing {
                empty_player_request(
                    &client,
                    reqwest::Method::PUT,
                    format!("{API_URL}/me/player/pause"),
                    &access_token,
                )
                .send()
            } else {
                empty_player_request(
                    &client,
                    reqwest::Method::PUT,
                    format!("{API_URL}/me/player/play"),
                    &access_token,
                )
                .send()
            }
        }
        _ => return Err("Unsupported Spotify playback command.".into()),
    }
    .map_err(|_| "Could not send the Spotify playback command.".to_string())?;
    parse_control_response(response, "Spotify rejected the playback command.")
}

fn empty_player_request(
    client: &Client,
    method: reqwest::Method,
    url: String,
    access_token: &str,
) -> reqwest::blocking::RequestBuilder {
    client
        .request(method, url)
        .bearer_auth(access_token)
        .header(reqwest::header::CONTENT_LENGTH, "0")
        .body("")
}

pub fn get_or_start_bridge(
    slot: &Mutex<Option<SpotifyBridgeSession>>,
    client_id: &str,
    game_dir: &str,
    version_id: &str,
) -> Result<SpotifyBridgeConfig, String> {
    let client_id = validate_client_id(client_id)?;
    if account(client_id)?.is_none() {
        return Err("Connect your Spotify account before opening the in-game controls.".into());
    }
    install_overlay(game_dir, version_id)?;
    let mut slot = slot
        .lock()
        .map_err(|_| "Spotify in-game controls are unavailable.".to_string())?;
    if let Some(session) = slot.as_ref() {
        if session.client_id == client_id {
            return Ok(session.config.clone());
        }
    }
    *slot = Some(start_bridge(client_id)?);
    Ok(slot
        .as_ref()
        .ok_or_else(|| "Could not start Spotify in-game controls.".to_string())?
        .config
        .clone())
}

pub fn install_overlay(game_dir: &str, version_id: &str) -> Result<(), String> {
    if !version_id.starts_with("fabric-loader-") || !version_id.ends_with("-1.21.11") {
        return Err(
            "HTR Client Mod requires a Fabric Loader profile for Minecraft 1.21.11.".into(),
        );
    }
    let mods_dir = Path::new(game_dir).join("mods");
    fs::create_dir_all(&mods_dir).map_err(|_| {
        "Could not create the Minecraft mods folder for HTR Client Mod.".to_string()
    })?;
    let client_path = mods_dir.join(TAN_CLIENT_FILE_NAME);
    let replace_existing;
    match fs::read(&client_path) {
        Ok(existing) if existing == TAN_CLIENT_JAR => {
            remove_legacy_spotify_overlay(&mods_dir)?;
            return Ok(());
        }
        Ok(existing) if is_managed_client_mod(&existing) => replace_existing = true,
        Ok(_) => {
            return Err(
                "A different mod already uses HTR Client Mod's managed filename. Move it before launching.".into(),
            )
        }
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => replace_existing = false,
        Err(_) => return Err("Could not check HTR Client Mod in the Minecraft mods folder.".into()),
    }
    let mut options = OpenOptions::new();
    options.write(true);
    if replace_existing {
        options.truncate(true);
    } else {
        options.create_new(true);
    }
    let mut file = options
        .open(&client_path)
        .map_err(|_| "Could not install HTR Client Mod.".to_string())?;
    if file.write_all(TAN_CLIENT_JAR).is_err() {
        drop(file);
        let _ = fs::remove_file(&client_path);
        return Err("Could not finish installing HTR Client Mod.".into());
    }
    remove_legacy_spotify_overlay(&mods_dir)
}

fn is_managed_client_mod(bytes: &[u8]) -> bool {
    let Ok(mut archive) = zip::ZipArchive::new(Cursor::new(bytes)) else {
        return false;
    };
    let Ok(mut metadata) = archive.by_name("fabric.mod.json") else {
        return false;
    };
    let mut contents = String::new();
    if metadata.read_to_string(&mut contents).is_err() {
        return false;
    }
    serde_json::from_str::<serde_json::Value>(&contents)
        .ok()
        .and_then(|metadata| {
            metadata
                .get("id")
                .and_then(serde_json::Value::as_str)
                .map(str::to_string)
        })
        .as_deref()
        .is_some_and(|id| id == "tansclient" || id == "tans_spotify_overlay")
}

fn remove_legacy_spotify_overlay(mods_dir: &Path) -> Result<(), String> {
    let legacy_path = mods_dir.join(LEGACY_OVERLAY_FILE_NAME);
    match fs::read(&legacy_path) {
        Ok(bytes) if is_managed_client_mod(&bytes) => fs::remove_file(legacy_path)
            .map_err(|_| "Could not replace the previous in-game Spotify overlay.".to_string()),
        Ok(_) => Ok(()),
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(()),
        Err(_) => Err("Could not check the previous in-game Spotify overlay.".into()),
    }
}

pub fn write_launcher_config(
    game_dir: &str,
    launcher_version: &str,
    account_name: &str,
    default_profile: &str,
    theme: &HtrThemeConfig,
) -> Result<(), String> {
    validate_theme_config(theme)?;
    let config_dir = Path::new(game_dir).join("config").join("tansclient");
    fs::create_dir_all(&config_dir)
        .map_err(|_| "Could not create HTR Client Mod configuration folder.".to_string())?;
    let config = serde_json::json!({
        "launcherVersion": launcher_version,
        "accountName": account_name,
        "defaultProfile": default_profile,
        "lockedModules": []
    });
    let contents = serde_json::to_vec_pretty(&config)
        .map_err(|_| "Could not serialize HTR Client Mod launcher settings.".to_string())?;
    fs::write(config_dir.join("launcher.json"), contents)
        .map_err(|_| "Could not write HTR Client Mod launcher settings.".to_string())?;
    write_theme_config(game_dir, theme)
}

fn validate_theme_config(theme: &HtrThemeConfig) -> Result<(), String> {
    if !matches!(
        theme.theme.as_str(),
        "midnight" | "aurora" | "sunset" | "mono" | "light"
    ) {
        return Err("The selected HTR theme is not supported by the client mod.".into());
    }
    if ![
        theme.primary_color.as_str(),
        theme.accent_color.as_str(),
        theme.background_color.as_str(),
        theme.gradient_start.as_str(),
        theme.gradient_end.as_str(),
    ]
    .iter()
    .all(|color| is_hex_color(color))
    {
        return Err("The HTR theme contains an invalid color.".into());
    }
    if !(2..=20).contains(&theme.corner_radius) {
        return Err("The HTR theme corner radius must be between 2 and 20.".into());
    }
    if !matches!(
        theme.font_family.as_str(),
        "minecraft:default" | "minecraft:uniform"
    ) {
        return Err("The HTR theme font is not supported by Minecraft.".into());
    }
    Ok(())
}

fn is_hex_color(value: &str) -> bool {
    value.len() == 7
        && value.starts_with('#')
        && value[1..]
            .chars()
            .all(|character| character.is_ascii_hexdigit())
}

fn write_theme_config(game_dir: &str, theme: &HtrThemeConfig) -> Result<(), String> {
    let config = serde_json::json!({
        "schemaVersion": 1,
        "theme": theme.theme,
        "primaryColor": theme.primary_color,
        "accentColor": theme.accent_color,
        "backgroundColor": theme.background_color,
        "gradientStart": theme.gradient_start,
        "gradientEnd": theme.gradient_end,
        "cornerRadius": theme.corner_radius,
        "fontFamily": theme.font_family,
        "blurEnabled": theme.blur_enabled
    });
    let contents = serde_json::to_vec_pretty(&config)
        .map_err(|error| format!("Could not serialize HTR theme configuration: {error}"))?;
    let theme_path = Path::new(game_dir).join("config").join("htr-theme.json");
    paths::atomic_write(&theme_path, &contents)
        .map_err(|error| format!("Could not write HTR theme configuration: {error}"))
}

fn start_bridge(client_id: &str) -> Result<SpotifyBridgeSession, String> {
    let server = Server::http("127.0.0.1:0")
        .map_err(|_| "Could not start the local Spotify game-control bridge.".to_string())?;
    let port = server
        .server_addr()
        .to_ip()
        .ok_or_else(|| "The local Spotify game-control bridge did not bind to IPv4.".to_string())?
        .port();
    let config = SpotifyBridgeConfig {
        port,
        token: random_token()?,
    };
    let bridge_client_id = client_id.to_string();
    let worker_client_id = bridge_client_id.clone();
    let token = config.token.clone();
    let stop = Arc::new(AtomicBool::new(false));
    let thread_stop = Arc::clone(&stop);
    let worker = thread::spawn(move || {
        let mut request_workers: Vec<JoinHandle<()>> = Vec::new();
        while !thread_stop.load(Ordering::SeqCst) {
            match server.recv_timeout(Duration::from_millis(250)) {
                Ok(Some(request)) => {
                    request_workers.retain(|worker| !worker.is_finished());
                    if request_workers.len() >= 8 {
                        let _ = respond_json(
                            request,
                            503,
                            serde_json::json!({ "error": "Spotify controls are busy. Try again shortly." }),
                        );
                        continue;
                    }
                    let request_client_id = worker_client_id.clone();
                    let request_token = token.clone();
                    request_workers.push(thread::spawn(move || {
                        if let Err(error) =
                            handle_bridge_request(request, &request_client_id, &request_token)
                        {
                            eprintln!("Spotify game-control request failed: {error}");
                        }
                    }));
                }
                Ok(None) => {}
                Err(error) => {
                    eprintln!("Spotify game-control bridge stopped: {error}");
                    break;
                }
            }
        }
        for request_worker in request_workers {
            let _ = request_worker.join();
        }
    });
    Ok(SpotifyBridgeSession {
        client_id: bridge_client_id,
        config,
        stop,
        thread: Some(worker),
    })
}

fn handle_bridge_request(
    mut request: Request,
    client_id: &str,
    expected_token: &str,
) -> Result<(), String> {
    let authorized = request
        .headers()
        .iter()
        .find(|header| header.field.equiv("Authorization"))
        .map(|header| header.value.as_str() == format!("Bearer {expected_token}"))
        .unwrap_or(false);
    if !authorized {
        return respond_json(request, 401, serde_json::json!({ "error": "Unauthorized" }));
    }
    let url = match reqwest::Url::parse(&format!("http://127.0.0.1{}", request.url())) {
        Ok(url) => url,
        Err(_) => {
            return respond_json(
                request,
                400,
                serde_json::json!({ "error": "Invalid Spotify game-control request URL" }),
            )
        }
    };
    let result = (|| -> Result<serde_json::Value, String> {
        match (request.method().as_str(), url.path()) {
            ("GET", "/state") => serde_json::to_value(playback(client_id)?)
                .map_err(|_| "Could not encode Spotify playback status.".to_string()),
            ("GET", "/search") => {
                let query = url
                    .query_pairs()
                    .find(|(key, _)| key == "q")
                    .map(|(_, value)| value.into_owned())
                    .unwrap_or_default();
                serde_json::to_value(search_tracks(client_id, &query)?)
                    .map_err(|_| "Could not encode Spotify search results.".to_string())
            }
            ("POST", "/play") => {
                let body = read_bridge_body(&mut request)?;
                let value: serde_json::Value = serde_json::from_str(&body)
                    .map_err(|_| "Spotify game-control request body is invalid.".to_string())?;
                let uri = value
                    .get("uri")
                    .and_then(serde_json::Value::as_str)
                    .ok_or_else(|| {
                        "Spotify game-control request is missing a track URI.".to_string()
                    })?;
                play_track(client_id, uri)?;
                Ok(serde_json::json!({ "ok": true }))
            }
            ("POST", "/command") => {
                let body = read_bridge_body(&mut request)?;
                let value: serde_json::Value = serde_json::from_str(&body)
                    .map_err(|_| "Spotify game-control request body is invalid.".to_string())?;
                let action = value
                    .get("action")
                    .and_then(serde_json::Value::as_str)
                    .ok_or_else(|| {
                        "Spotify game-control request is missing an action.".to_string()
                    })?;
                player_command(client_id, action)?;
                Ok(serde_json::json!({ "ok": true }))
            }
            _ => Err("Unknown Spotify game-control endpoint.".into()),
        }
    })();
    match result {
        Ok(value) => respond_json(request, 200, value),
        Err(error) => respond_json(request, 400, serde_json::json!({ "error": error })),
    }
}

fn read_bridge_body(request: &mut Request) -> Result<String, String> {
    let mut body = String::new();
    request
        .as_reader()
        .take(BRIDGE_BODY_LIMIT)
        .read_to_string(&mut body)
        .map_err(|_| "Could not read Spotify game-control request.".to_string())?;
    if body.len() as u64 >= BRIDGE_BODY_LIMIT {
        return Err("Spotify game-control request is too large.".into());
    }
    Ok(body)
}

fn respond_json(request: Request, status: u16, value: serde_json::Value) -> Result<(), String> {
    request
        .respond(
            BridgeResponse::from_string(value.to_string()).with_status_code(StatusCode(status)),
        )
        .map_err(|_| "Could not respond to Spotify game-control request.".to_string())
}

fn receive_callback(
    listener: &TcpListener,
    expected_state: &str,
) -> Result<LoopbackCallback, String> {
    let deadline = Instant::now() + Duration::from_secs(180);
    while Instant::now() < deadline {
        match listener.accept() {
            Ok((mut stream, _)) => {
                let request = read_callback_request(&mut stream);
                let target = request.as_deref().and_then(callback_target);
                let denied = target.is_some_and(callback_was_denied);
                let callback = target.and_then(parse_callback);
                let accepted = callback
                    .as_ref()
                    .is_some_and(|callback| callback.state == expected_state);
                write_callback_response(&mut stream, accepted);
                if denied {
                    return Err("Spotify sign-in was cancelled or not approved.".into());
                }
                if let Some(callback) = callback {
                    if callback.state == expected_state {
                        return Ok(callback);
                    }
                }
            }
            Err(error) if error.kind() == std::io::ErrorKind::WouldBlock => {
                thread::sleep(Duration::from_millis(100));
            }
            Err(_) => return Err("The Spotify sign-in callback failed.".into()),
        }
    }
    Err("Spotify sign-in timed out. Please try again.".into())
}

fn read_callback_request(stream: &mut TcpStream) -> Option<String> {
    stream.set_read_timeout(Some(Duration::from_secs(2))).ok()?;
    let mut bytes = Vec::new();
    let mut buffer = [0u8; 2048];
    while bytes.len() < 16 * 1024 {
        let count = stream.read(&mut buffer).ok()?;
        if count == 0 {
            break;
        }
        bytes.extend_from_slice(&buffer[..count]);
        if bytes.windows(4).any(|window| window == b"\r\n\r\n") {
            break;
        }
    }
    String::from_utf8(bytes).ok()
}

fn callback_target(request: &str) -> Option<&str> {
    let mut lines = request.split("\r\n");
    let mut request_line = lines.next()?.split_whitespace();
    if request_line.next()? != "GET" {
        return None;
    }
    let target = request_line.next()?;
    request_line.next()?.starts_with("HTTP/").then_some(target)
}

fn parse_callback(target: &str) -> Option<LoopbackCallback> {
    let url = reqwest::Url::parse(&format!("http://127.0.0.1{target}")).ok()?;
    if url.path() != "/callback" {
        return None;
    }
    let mut code = None;
    let mut state = None;
    let mut error = None;
    for (key, value) in url.query_pairs() {
        match key.as_ref() {
            "code" if code.is_none() => code = Some(value.into_owned()),
            "state" if state.is_none() => state = Some(value.into_owned()),
            "error" if error.is_none() => error = Some(value.into_owned()),
            "code" | "state" | "error" => return None,
            _ => {}
        }
    }
    if error.is_some() {
        return None;
    }
    Some(LoopbackCallback {
        code: code?,
        state: state?,
    })
}

fn callback_was_denied(target: &str) -> bool {
    let Ok(url) = reqwest::Url::parse(&format!("http://127.0.0.1{target}")) else {
        return false;
    };
    url.path() == "/callback" && url.query_pairs().any(|(key, _)| key == "error")
}

fn write_callback_response(stream: &mut TcpStream, accepted: bool) {
    let (status, message) = if accepted {
        (
            "200 OK",
            "Spotify sign-in complete. You may close this tab.",
        )
    } else {
        (
            "400 Bad Request",
            "Spotify sign-in failed. Return to HTR Launcher and try again.",
        )
    };
    let body = format!(
        "<!doctype html><meta charset=\"utf-8\"><title>HTR Launcher</title><p>{message}</p><script>history.replaceState(null,\"\",\"/\")</script>"
    );
    let response = format!(
        "HTTP/1.1 {status}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: {}\r\nConnection: close\r\nX-Content-Type-Options: nosniff\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; script-src 'unsafe-inline'\r\n\r\n{body}",
        body.len()
    );
    let _ = stream.write_all(response.as_bytes());
    let _ = stream.flush();
}

fn access_token(client_id: &str) -> Result<Option<String>, String> {
    let cache = SPOTIFY_ACCESS_TOKEN_CACHE.get_or_init(|| Mutex::new(AccessTokenCache::default()));
    let mut cache = cache
        .lock()
        .map_err(|_| "Could not read the Spotify sign-in session.".to_string())?;
    if let Some(access_token) = cache.get(client_id, Instant::now()) {
        return Ok(Some(access_token));
    }
    let Some(refresh_token) = secrets::spotify_refresh_token()? else {
        cache.token = None;
        return Ok(None);
    };
    let response = http_client()?
        .post(TOKEN_URL)
        .form(&[
            ("client_id", client_id),
            ("grant_type", "refresh_token"),
            ("refresh_token", refresh_token.as_str()),
        ])
        .send()
        .map_err(|_| {
            "Could not refresh the Spotify sign-in. Check your internet connection.".to_string()
        })?;
    let tokens = parse_token_response(response)?;
    if tokens.expires_in == 0 {
        return Err("Spotify returned an expired access token.".into());
    }
    if let Some(refresh_token) = tokens.refresh_token {
        secrets::store_spotify_refresh_token(&refresh_token)?;
    }
    cache.store(
        client_id,
        tokens.access_token.clone(),
        tokens.expires_in,
        Instant::now(),
    )?;
    Ok(Some(tokens.access_token))
}

fn cache_access_token(client_id: &str, token: &str, expires_in: u64) -> Result<(), String> {
    SPOTIFY_ACCESS_TOKEN_CACHE
        .get_or_init(|| Mutex::new(AccessTokenCache::default()))
        .lock()
        .map_err(|_| "Could not store the Spotify sign-in session.".to_string())?
        .store(client_id, token.to_string(), expires_in, Instant::now())
}

fn require_access_token(client_id: &str) -> Result<String, String> {
    access_token(client_id)?.ok_or_else(|| "Connect your Spotify account first.".into())
}

fn profile_from_access_token(
    client: &Client,
    access_token: &str,
) -> Result<SpotifyAccount, String> {
    let response = client
        .get(format!("{API_URL}/me"))
        .bearer_auth(access_token)
        .send()
        .map_err(|_| "Could not read your Spotify profile.".to_string())?;
    let profile: ProfileResponse =
        parse_api_response(response, "Could not read your Spotify profile.")?;
    Ok(SpotifyAccount {
        display_name: profile.display_name.unwrap_or_else(|| profile.id.clone()),
        id: profile.id,
    })
}

fn track_from_response(track: TrackResponse) -> SpotifyTrack {
    SpotifyTrack {
        uri: track.uri,
        name: track.name,
        artists: track
            .artists
            .into_iter()
            .map(|artist| artist.name)
            .collect(),
        album: track.album.name,
        duration_ms: track.duration_ms,
    }
}

fn parse_token_response(response: Response) -> Result<OAuthTokens, String> {
    let status = response.status();
    if !status.is_success() {
        let detail = response
            .json::<serde_json::Value>()
            .ok()
            .and_then(|value| {
                value
                    .get("error_description")
                    .or_else(|| value.get("error"))
                    .and_then(serde_json::Value::as_str)
                    .map(str::to_string)
            })
            .unwrap_or_else(|| format!("HTTP {status}"));
        return Err(format!("Spotify rejected the sign-in request: {detail}"));
    }
    response
        .json()
        .map_err(|_| "Spotify returned an invalid token response.".into())
}

fn parse_api_response<T: for<'de> Deserialize<'de>>(
    response: Response,
    failure: &str,
) -> Result<T, String> {
    let status = response.status();
    if !status.is_success() {
        return Err(api_error(response, failure));
    }
    response
        .json()
        .map_err(|_| format!("{failure} Spotify returned invalid data."))
}

fn parse_control_response(response: Response, failure: &str) -> Result<(), String> {
    let status = response.status();
    if status.is_success() || status.as_u16() == 204 {
        Ok(())
    } else {
        Err(api_error(response, failure))
    }
}

fn api_error(response: Response, failure: &str) -> String {
    let status = response.status();
    let detail = response.json::<serde_json::Value>().ok().and_then(|value| {
        value
            .pointer("/error/message")
            .and_then(serde_json::Value::as_str)
            .map(str::to_string)
    });
    if status.as_u16() == 403 {
        return "Spotify playback controls require a Premium account and an available Spotify device.".into();
    }
    if let Some(detail) = detail {
        format!("{failure} {detail}")
    } else {
        format!("{failure} (HTTP {status}).")
    }
}

fn http_client() -> Result<Client, String> {
    SPOTIFY_HTTP_CLIENT
        .get_or_init(|| {
            Client::builder()
                .connect_timeout(Duration::from_secs(2))
                .timeout(Duration::from_secs(5))
                .build()
                .map_err(|_| "Could not initialize the Spotify connection.".into())
        })
        .clone()
}

fn validate_client_id(client_id: &str) -> Result<&str, String> {
    let client_id = client_id.trim();
    if client_id.is_empty() || client_id.len() > 128 {
        return Err("Enter the Spotify Developer App client ID.".into());
    }
    if !client_id
        .bytes()
        .all(|byte| byte.is_ascii_alphanumeric() || byte == b'-' || byte == b'_')
    {
        return Err("The Spotify client ID contains invalid characters.".into());
    }
    Ok(client_id)
}

fn random_token() -> Result<String, String> {
    let mut random = [0u8; 32];
    getrandom::fill(&mut random)
        .map_err(|_| "Could not generate secure Spotify authorization data.".to_string())?;
    Ok(URL_SAFE_NO_PAD.encode(random))
}

#[cfg(test)]
mod tests {
    use super::{
        callback_was_denied, empty_player_request, install_overlay, parse_callback,
        validate_client_id, write_launcher_config, AccessTokenCache, HtrThemeConfig,
        TAN_CLIENT_FILE_NAME, TAN_CLIENT_JAR,
    };
    use reqwest::{blocking::Client, header::CONTENT_LENGTH, Method};
    use std::{
        fs,
        io::{Cursor, Write},
        path::PathBuf,
        time::{Duration, Instant, SystemTime, UNIX_EPOCH},
    };
    use zip::{write::SimpleFileOptions, ZipWriter};

    #[test]
    fn validates_spotify_client_ids_without_accepting_whitespace_or_urls() {
        assert_eq!(
            validate_client_id("  abc-123_xyz  ").expect("valid client ID"),
            "abc-123_xyz"
        );
        assert!(validate_client_id("").is_err());
        assert!(validate_client_id("https://example.com").is_err());
    }

    #[test]
    fn empty_playback_commands_include_zero_content_length() {
        let request = empty_player_request(
            &Client::new(),
            Method::POST,
            "https://api.spotify.com/v1/me/player/next".into(),
            "test-token",
        )
        .build()
        .expect("build Spotify playback request");

        assert_eq!(
            request
                .headers()
                .get(CONTENT_LENGTH)
                .and_then(|value| value.to_str().ok()),
            Some("0")
        );
    }

    #[test]
    fn caches_access_tokens_until_near_expiry_and_isolates_client_ids() {
        let now = Instant::now();
        let mut cache = AccessTokenCache::default();
        cache
            .store("client-a", "access-token".into(), 3600, now)
            .expect("cache access token");

        assert_eq!(cache.get("client-a", now), Some("access-token".to_string()));
        assert_eq!(cache.get("client-b", now), None);
        assert_eq!(cache.get("client-a", now + Duration::from_secs(3570)), None);
    }

    #[test]
    fn accepts_only_single_code_and_state_on_the_loopback_callback() {
        let callback =
            parse_callback("/callback?code=auth-code&state=state-123").expect("valid callback");
        assert_eq!(callback.code, "auth-code");
        assert_eq!(callback.state, "state-123");
        assert!(parse_callback("/elsewhere?code=auth-code&state=state-123").is_none());
        assert!(parse_callback("/callback?code=one&code=two&state=state-123").is_none());
        assert!(parse_callback("/callback?error=access_denied&state=state-123").is_none());
        assert!(callback_was_denied(
            "/callback?error=access_denied&state=state-123"
        ));
        assert!(!callback_was_denied(
            "/callback?code=auth-code&state=state-123"
        ));
    }

    #[test]
    fn installs_tan_client_idempotently_only_for_its_minecraft_version() {
        let nonce = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .expect("system clock")
            .as_nanos();
        let game_dir =
            PathBuf::from(std::env::temp_dir()).join(format!("tans-client-test-{nonce}"));
        let game_dir_string = game_dir.to_string_lossy().to_string();
        assert!(install_overlay(&game_dir_string, "1.21.11").is_err());
        install_overlay(&game_dir_string, "fabric-loader-0.20.1-1.21.11").expect("install client");
        install_overlay(&game_dir_string, "fabric-loader-0.20.1-1.21.11")
            .expect("idempotent install");
        let installed =
            fs::read(game_dir.join("mods").join(TAN_CLIENT_FILE_NAME)).expect("read installed jar");
        assert_eq!(installed, TAN_CLIENT_JAR);
        fs::remove_dir_all(game_dir).expect("remove test directory");
    }

    #[test]
    fn replaces_legacy_spotify_overlay_without_overwriting_other_mods() {
        let nonce = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .expect("system clock")
            .as_nanos();
        let game_dir =
            PathBuf::from(std::env::temp_dir()).join(format!("tans-client-upgrade-test-{nonce}"));
        let mods_dir = game_dir.join("mods");
        fs::create_dir_all(&mods_dir).expect("create mods folder");
        let legacy_path = mods_dir.join("tans-spotify-overlay-1.0.0.jar");

        let mut archive = ZipWriter::new(Cursor::new(Vec::new()));
        archive
            .start_file("fabric.mod.json", SimpleFileOptions::default())
            .expect("create mod metadata");
        archive
            .write_all(br#"{"id":"tans_spotify_overlay","version":"0.9.0"}"#)
            .expect("write old metadata");
        let old_overlay = archive.finish().expect("finish old overlay").into_inner();
        fs::write(&legacy_path, old_overlay).expect("write old overlay");

        install_overlay(&game_dir.to_string_lossy(), "fabric-loader-0.20.1-1.21.11")
            .expect("install HTR Client Mod and remove old overlay");
        assert_eq!(
            fs::read(mods_dir.join(TAN_CLIENT_FILE_NAME)).expect("read installed client"),
            TAN_CLIENT_JAR
        );
        assert!(!legacy_path.exists());

        let managed_path = mods_dir.join(TAN_CLIENT_FILE_NAME);
        fs::write(&managed_path, b"unrelated mod").expect("write unrelated mod");
        assert!(
            install_overlay(&game_dir.to_string_lossy(), "fabric-loader-0.20.1-1.21.11").is_err()
        );
        assert_eq!(
            fs::read(&managed_path).expect("read preserved mod"),
            b"unrelated mod"
        );
        fs::remove_dir_all(game_dir).expect("remove temporary game folder");
    }

    #[test]
    fn writes_launcher_metadata_without_tokens() {
        let nonce = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .expect("system clock")
            .as_nanos();
        let game_dir =
            PathBuf::from(std::env::temp_dir()).join(format!("tans-config-test-{nonce}"));
        let theme_config = HtrThemeConfig {
            theme: "aurora".into(),
            primary_color: "#76D8BA".into(),
            accent_color: "#92E7CE".into(),
            background_color: "#10191A".into(),
            gradient_start: "#10191A".into(),
            gradient_end: "#202F30".into(),
            corner_radius: 12,
            font_family: "minecraft:default".into(),
            blur_enabled: true,
        };
        write_launcher_config(
            &game_dir.to_string_lossy(),
            "1.0.8",
            "Tan",
            "Survival",
            &theme_config,
        )
        .expect("write launcher config");
        let config: serde_json::Value = serde_json::from_slice(
            &fs::read(game_dir.join("config/tansclient/launcher.json")).expect("read config"),
        )
        .expect("parse config");
        assert_eq!(config["launcherVersion"], "1.0.8");
        assert_eq!(config["accountName"], "Tan");
        assert_eq!(config["defaultProfile"], "Survival");
        assert_eq!(config["lockedModules"], serde_json::json!([]));
        assert!(config.get("accessToken").is_none());
        let theme: serde_json::Value = serde_json::from_slice(
            &fs::read(game_dir.join("config/htr-theme.json")).expect("read HTR theme"),
        )
        .expect("parse HTR theme");
        assert_eq!(theme["theme"], "aurora");
        assert_eq!(theme["primaryColor"], "#76D8BA");
        assert_eq!(theme["accentColor"], "#92E7CE");
        assert_eq!(theme["gradientStart"], "#10191A");
        assert_eq!(theme["gradientEnd"], "#202F30");
        assert_eq!(theme["cornerRadius"], 12);
        assert_eq!(theme["fontFamily"], "minecraft:default");
        assert_eq!(theme["blurEnabled"], true);
        fs::remove_dir_all(game_dir).expect("remove test directory");
    }

    #[test]
    fn rejects_invalid_theme_before_writing_launcher_config() {
        let nonce = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .expect("system clock")
            .as_nanos();
        let game_dir =
            PathBuf::from(std::env::temp_dir()).join(format!("tans-invalid-theme-test-{nonce}"));
        let theme = HtrThemeConfig {
            theme: "midnight".into(),
            primary_color: "not-a-color".into(),
            accent_color: "#B69CFF".into(),
            background_color: "#111318".into(),
            gradient_start: "#111318".into(),
            gradient_end: "#222630".into(),
            corner_radius: 12,
            font_family: "minecraft:default".into(),
            blur_enabled: true,
        };

        assert!(write_launcher_config(
            &game_dir.to_string_lossy(),
            "1.0.8",
            "Tan",
            "Default",
            &theme,
        )
        .is_err());
        assert!(!game_dir.exists());
    }
}
