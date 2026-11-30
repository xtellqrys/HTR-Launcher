// [ADDED] Fetch and validate Mojang's official game version manifest and HTTPS downloads.
use serde::{Deserialize, Serialize};

const MANIFEST_URL: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VersionManifest {
    pub latest: LatestVersions,
    pub versions: Vec<VersionSummary>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LatestVersions {
    pub release: String,
    pub snapshot: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VersionSummary {
    pub id: String,
    #[serde(rename = "type")]
    pub version_type: String,
    pub url: String,
    pub time: String,
    pub release_time: String,
    #[serde(default)]
    pub sha1: Option<String>,
}

pub fn fetch_manifest() -> Result<VersionManifest, String> {
    let response = reqwest::blocking::Client::builder()
        .user_agent("HTRLauncher/1.0.13")
        .timeout(std::time::Duration::from_secs(30))
        .build()
        .map_err(|e| format!("Could not initialize HTTPS client: {e}"))?
        .get(MANIFEST_URL)
        .send()
        .map_err(|e| format!("Could not fetch Mojang version manifest: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Mojang version manifest request failed: {e}"))?;
    let manifest: VersionManifest = response
        .json()
        .map_err(|e| format!("Mojang returned an invalid version manifest: {e}"))?;
    if manifest.versions.is_empty() {
        return Err("Mojang version manifest contained no versions.".into());
    }
    Ok(manifest)
}

pub fn download(url: &str) -> Result<Vec<u8>, String> {
    validate_https_url(url)?;
    reqwest::blocking::Client::builder()
        .user_agent("HTRLauncher/1.0.13")
        .timeout(std::time::Duration::from_secs(300))
        .build()
        .map_err(|e| format!("Could not initialize HTTPS client: {e}"))?
        .get(url)
        .send()
        .map_err(|e| format!("Download failed: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Download request failed: {e}"))?
        .bytes()
        .map(|bytes| bytes.to_vec())
        .map_err(|e| format!("Could not read download: {e}"))
}

pub fn validate_https_url(url: &str) -> Result<(), String> {
    let parsed = reqwest::Url::parse(url).map_err(|_| "Invalid download URL.".to_string())?;
    if parsed.scheme() != "https"
        || parsed.host_str().is_none()
        || parsed.username() != ""
        || parsed.password().is_some()
    {
        return Err("Only public HTTPS download URLs are accepted.".into());
    }
    Ok(())
}
