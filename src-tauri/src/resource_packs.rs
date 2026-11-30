// [ADDED] Read and atomically update Minecraft's enabled/disabled resource-pack settings.
use serde::Serialize;
use std::{
    fs,
    path::{Path, PathBuf},
};

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ResourcePackInfo {
    pub name: String,
    pub enabled: bool,
}

pub fn list(game_dir: &str) -> Result<Vec<ResourcePackInfo>, String> {
    let game = checked_game_dir(game_dir)?;
    let directory = game.join("resourcepacks");
    if !directory.exists() {
        return Ok(Vec::new());
    }
    let (enabled, _) = read_pack_options(&game)?;
    let mut packs = Vec::new();
    for entry in
        fs::read_dir(&directory).map_err(|e| format!("Could not list resource packs: {e}"))?
    {
        let entry = entry.map_err(|e| format!("Could not read resource pack entry: {e}"))?;
        let path = entry.path();
        if path.is_file() || path.is_dir() {
            if let Some(filename) = path.file_name().and_then(|n| n.to_str()) {
                if valid_filename(filename) {
                    packs.push(ResourcePackInfo {
                        name: filename.to_string(),
                        enabled: enabled.contains(&format!("file/{filename}")),
                    });
                }
            }
        }
    }
    packs.sort_by(|a, b| a.name.to_lowercase().cmp(&b.name.to_lowercase()));
    Ok(packs)
}

pub fn set_enabled(game_dir: &str, filename: &str, enabled: bool) -> Result<(), String> {
    if !valid_filename(filename) {
        return Err("Resource pack filename must be a plain filename, not a path.".into());
    }
    let game = checked_game_dir(game_dir)?;
    let pack_path = game.join("resourcepacks").join(filename);
    if !pack_path.is_file() && !pack_path.is_dir() {
        return Err(
            "The requested resource pack does not exist in this game's resourcepacks directory."
                .into(),
        );
    }
    let (mut active, mut disabled) = read_pack_options(&game)?;
    let option_name = format!("file/{filename}");
    active.retain(|entry| entry != &option_name);
    disabled.retain(|entry| entry != &option_name);
    if enabled {
        active.push(option_name);
    } else {
        disabled.push(option_name);
    }
    write_pack_options(&game, &active, &disabled)
}

fn checked_game_dir(path: &str) -> Result<PathBuf, String> {
    let path = PathBuf::from(path);
    if !path.is_dir() {
        return Err("Game directory does not exist or is not a directory.".into());
    }
    Ok(path)
}

fn valid_filename(filename: &str) -> bool {
    !filename.is_empty()
        && filename != "."
        && filename != ".."
        && !filename.contains(['/', '\\', ':'])
        && Path::new(filename).file_name().and_then(|n| n.to_str()) == Some(filename)
}

fn read_pack_options(game: &Path) -> Result<(Vec<String>, Vec<String>), String> {
    let path = game.join("options.txt");
    if !path.exists() {
        return Ok((Vec::new(), Vec::new()));
    }
    let contents = fs::read_to_string(path)
        .map_err(|e| format!("Could not read Minecraft options.txt: {e}"))?;
    let mut enabled = Vec::new();
    let mut disabled = Vec::new();
    for line in contents.lines() {
        if let Some(value) = line.strip_prefix("resourcePacks:") {
            enabled = parse_pack_list(value, "resourcePacks")?;
        } else if let Some(value) = line.strip_prefix("resourcePacksDisabled:") {
            disabled = parse_pack_list(value, "resourcePacksDisabled")?;
        }
    }
    Ok((enabled, disabled))
}

fn parse_pack_list(value: &str, key: &str) -> Result<Vec<String>, String> {
    let parsed: Vec<String> = serde_json::from_str(value)
        .map_err(|e| format!("Minecraft options.txt has invalid {key} data: {e}"))?;
    if parsed
        .iter()
        .any(|entry| entry.contains(['\r', '\n', '\0']))
    {
        return Err(format!(
            "Minecraft options.txt contains an invalid entry in {key}."
        ));
    }
    Ok(parsed)
}

fn write_pack_options(game: &Path, enabled: &[String], disabled: &[String]) -> Result<(), String> {
    let path = game.join("options.txt");
    let contents = if path.exists() {
        fs::read_to_string(&path)
            .map_err(|e| format!("Could not read Minecraft options.txt: {e}"))?
    } else {
        String::new()
    };
    let mut output = Vec::new();
    let mut wrote_enabled = false;
    let mut wrote_disabled = false;
    for line in contents.lines() {
        if line.starts_with("resourcePacks:") {
            if !wrote_enabled {
                output.push(format!(
                    "resourcePacks:{}",
                    serde_json::to_string(enabled).map_err(|e| e.to_string())?
                ));
                wrote_enabled = true;
            }
        } else if line.starts_with("resourcePacksDisabled:") {
            if !wrote_disabled {
                output.push(format!(
                    "resourcePacksDisabled:{}",
                    serde_json::to_string(disabled).map_err(|e| e.to_string())?
                ));
                wrote_disabled = true;
            }
        } else {
            output.push(line.to_string());
        }
    }
    if !wrote_enabled {
        output.push(format!(
            "resourcePacks:{}",
            serde_json::to_string(enabled).map_err(|e| e.to_string())?
        ));
    }
    if !wrote_disabled {
        output.push(format!(
            "resourcePacksDisabled:{}",
            serde_json::to_string(disabled).map_err(|e| e.to_string())?
        ));
    }
    let mut bytes = output.join("\n");
    bytes.push('\n');
    crate::paths::atomic_write(&path, bytes.as_bytes())
}
