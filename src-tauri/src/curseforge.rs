// [ADDED] Search CurseForge through the native API so developer keys never enter frontend assets.
use reqwest::blocking::Client;
use serde::{Deserialize, Serialize};

const SEARCH_URL: &str = "https://api.curseforge.com/v1/mods/search";

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeMod {
    pub id: u64,
    pub name: String,
    pub summary: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub download_url: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub file_name: Option<String>,
}

#[derive(Deserialize)]
struct SearchResponse {
    data: Vec<SearchMod>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SearchMod {
    id: u64,
    name: String,
    #[serde(default)]
    summary: String,
    #[serde(default)]
    latest_files: Vec<SearchFile>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SearchFile {
    #[serde(default)]
    download_url: Option<String>,
    #[serde(default)]
    file_name: Option<String>,
}

pub fn search(
    query: &str,
    mc_version: &str,
    mod_loader: &str,
) -> Result<Vec<CurseForgeMod>, String> {
    let api_key = std::env::var("CURSEFORGE_API_KEY")
        .ok()
        .filter(|key| !key.trim().is_empty())
        .ok_or_else(|| "CurseForge search requires CURSEFORGE_API_KEY in the launcher's process environment. No API key is bundled.".to_string())?;
    let loader_type = match mod_loader.to_ascii_lowercase().as_str() {
        "vanilla" => 0,
        "forge" => 1,
        "fabric" => 4,
        "quilt" => 5,
        "neoforge" => 6,
        _ => return Err(
            "Unsupported CurseForge mod loader. Use vanilla, forge, fabric, quilt, or neoforge."
                .into(),
        ),
    };
    if query.trim().is_empty() {
        return Err("CurseForge search query cannot be empty.".into());
    }

    let response = Client::builder()
        .user_agent("HTRLauncher/1.0.13")
        .timeout(std::time::Duration::from_secs(30))
        .build()
        .map_err(|e| format!("Could not initialize CurseForge client: {e}"))?
        .get(SEARCH_URL)
        .header("x-api-key", api_key)
        .query(&[
            ("gameId", "432".to_string()),
            ("classId", "6".to_string()),
            ("searchFilter", query.trim().to_string()),
            ("gameVersion", mc_version.to_string()),
            ("modLoaderType", loader_type.to_string()),
            ("pageSize", "50".to_string()),
        ])
        .send()
        .map_err(|e| format!("CurseForge search request failed: {e}"))?;
    if !response.status().is_success() {
        return Err(format!(
            "CurseForge search returned HTTP {}. Check the API key and try again.",
            response.status()
        ));
    }
    let data: SearchResponse = response
        .json()
        .map_err(|e| format!("CurseForge returned invalid search results: {e}"))?;
    Ok(data
        .data
        .into_iter()
        .map(|item| {
            let latest = item.latest_files.into_iter().next();
            CurseForgeMod {
                id: item.id,
                name: item.name,
                summary: item.summary,
                download_url: latest.as_ref().and_then(|file| file.download_url.clone()),
                file_name: latest.and_then(|file| file.file_name),
            }
        })
        .collect())
}
