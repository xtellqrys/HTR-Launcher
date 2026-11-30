// [ADDED] Install verified Fabric profiles through the official Fabric installer and Meta API.
use crate::{java, manifest, paths};
use serde::Deserialize;
use sha1::{Digest, Sha1};
use std::{path::Path, process::Command};

#[derive(Deserialize)]
struct LoaderVersion {
    loader: Loader,
}

#[derive(Deserialize)]
struct Loader {
    version: String,
}

#[derive(Deserialize)]
struct InstallerVersion {
    version: String,
    #[serde(default)]
    stable: bool,
}

pub fn install(game_dir: &str, mc_version: &str, loader_version: &str) -> Result<String, String> {
    if !Path::new(game_dir).is_dir() {
        return Err("Game directory must already exist before installing Fabric.".into());
    }
    if !safe_version(mc_version) || !safe_version(loader_version) {
        return Err("Minecraft and Fabric versions must be plain version identifiers.".into());
    }

    let available: Vec<LoaderVersion> = read_meta(&format!(
        "https://meta.fabricmc.net/v2/versions/loader/{mc_version}"
    ))?;
    if !available
        .iter()
        .any(|entry| entry.loader.version == loader_version)
    {
        return Err(format!(
            "Fabric loader {loader_version} is not listed as available for Minecraft {mc_version}."
        ));
    }
    let installers: Vec<InstallerVersion> =
        read_meta("https://meta.fabricmc.net/v2/versions/installer")?;
    let installer = installers
        .iter()
        .find(|version| version.stable)
        .or_else(|| installers.first())
        .ok_or_else(|| "Fabric Meta did not publish an installer version.".to_string())?;
    if !safe_version(&installer.version) {
        return Err("Fabric Meta returned an invalid installer version.".into());
    }
    let file = format!("fabric-installer-{}.jar", installer.version);
    let base = format!(
        "https://maven.fabricmc.net/net/fabricmc/fabric-installer/{}/{}",
        installer.version, file
    );
    let jar = manifest::download(&base)?;
    let checksum = String::from_utf8(manifest::download(&format!("{base}.sha1"))?)
        .map_err(|_| "Fabric Maven returned an invalid installer checksum.".to_string())?;
    let expected = checksum.split_whitespace().next().unwrap_or("").trim();
    if expected.len() != 40 || !expected.chars().all(|c| c.is_ascii_hexdigit()) {
        return Err("Fabric Maven returned a malformed installer SHA-1 checksum.".into());
    }
    let actual = format!("{:x}", Sha1::digest(&jar));
    if !actual.eq_ignore_ascii_case(expected) {
        return Err("Fabric installer failed SHA-1 validation.".into());
    }

    let java = java::detect_java()?.into_iter().next()
        .ok_or_else(|| "Java was not found. Install a supported Java runtime or configure JAVA_HOME before installing Fabric.".to_string())?;
    let installer_path = Path::new(game_dir).join(".tanlauncher-fabric-installer.jar");
    fs_write(&installer_path, &jar)?;
    let result = Command::new(java)
        .arg("-jar")
        .arg(&installer_path)
        .args([
            "client",
            "-dir",
            game_dir,
            "-mcversion",
            mc_version,
            "-loader",
            loader_version,
        ])
        .output();
    let _ = std::fs::remove_file(&installer_path);
    let output = result.map_err(|e| format!("Could not run the official Fabric installer: {e}"))?;
    if !output.status.success() {
        let detail = format!(
            "{}\n{}",
            String::from_utf8_lossy(&output.stdout),
            String::from_utf8_lossy(&output.stderr)
        );
        if let Some(message) = locked_library_error(&detail) {
            return Err(message);
        }
        let detail = detail.trim();
        return Err(if detail.is_empty() {
            format!(
                "The official Fabric installer exited with status {}.",
                output.status
            )
        } else {
            format!("The official Fabric installer failed: {detail}")
        });
    }
    let installed_id = format!("fabric-loader-{loader_version}-{mc_version}");
    let profile = Path::new(game_dir)
        .join("versions")
        .join(&installed_id)
        .join(format!("{installed_id}.json"));
    if !profile.is_file() {
        return Err(format!("Fabric installer reported success, but the expected installed profile {installed_id} was not found."));
    }
    paths::ensure_directory(&Path::new(game_dir).join("mods"))?;
    Ok(installed_id)
}

fn locked_library_error(detail: &str) -> Option<String> {
    if detail
        .to_ascii_lowercase()
        .contains("being used by another process")
    {
        Some(
            "Fabric could not update a library file because another process is using it. Close Minecraft and retry the installation."
                .into(),
        )
    } else {
        None
    }
}

fn read_meta<T: for<'de> Deserialize<'de>>(url: &str) -> Result<T, String> {
    let parsed = reqwest::Url::parse(url).map_err(|_| "Fabric Meta URL is invalid.".to_string())?;
    if parsed.scheme() != "https" || parsed.host_str() != Some("meta.fabricmc.net") {
        return Err("Fabric metadata must come from the official HTTPS Fabric Meta host.".into());
    }
    let bytes = manifest::download(url)?;
    serde_json::from_slice(&bytes).map_err(|e| format!("Fabric Meta returned invalid JSON: {e}"))
}

fn safe_version(value: &str) -> bool {
    !value.is_empty()
        && value.len() <= 64
        && value
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || "._-+".contains(c))
}

fn fs_write(path: &Path, bytes: &[u8]) -> Result<(), String> {
    paths::atomic_write(path, bytes)
}

#[cfg(test)]
mod tests {
    use super::locked_library_error;

    #[test]
    fn turns_fabric_library_lock_trace_into_actionable_message() {
        let trace =
            "The process cannot access the file because it is being used by another process";
        let message = locked_library_error(trace).expect("recognize locked library error");
        assert!(message.contains("Close Minecraft"));
        assert!(locked_library_error("Could not download Fabric library").is_none());
    }
}
