// [ADDED] Search CurseForge through the native API so developer keys never enter frontend assets.
use reqwest::blocking::Client;
use serde::{Deserialize, Serialize};

const SEARCH_URL: &str = "https://api.curseforge.com/v1/mods/search";
const MODS_URL: &str = "https://api.curseforge.com/v1/mods";

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeMod {
    pub id: u64,
    pub name: String,
    pub summary: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub slug: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub icon_url: Option<String>,
    pub download_count: u64,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub download_url: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub file_name: Option<String>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeModDetails {
    pub name: String,
    pub game_versions: Vec<String>,
    pub loaders: Vec<String>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeDependency {
    pub mod_id: u64,
    pub relation_type: u8,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeFile {
    pub id: u64,
    pub display_name: String,
    pub file_name: String,
    pub release_type: u8,
    pub file_date: String,
    pub download_count: u64,
    pub file_length: u64,
    pub download_url: Option<String>,
    pub sha1: Option<String>,
    pub game_versions: Vec<String>,
    pub dependencies: Vec<CurseForgeDependency>,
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
    slug: Option<String>,
    #[serde(default)]
    summary: String,
    #[serde(default)]
    download_count: u64,
    #[serde(default)]
    logo: Option<SearchLogo>,
    #[serde(default)]
    latest_files: Vec<SearchFile>,
}

#[derive(Deserialize)]
struct SearchLogo {
    url: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SearchFile {
    #[serde(default)]
    download_url: Option<String>,
    #[serde(default)]
    file_name: Option<String>,
}

#[derive(Deserialize)]
struct ModDetailsResponse {
    data: ModDetails,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct ModDetails {
    name: String,
    #[serde(default)]
    latest_files_indexes: Vec<ModFileIndex>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct ModFileIndex {
    game_version: String,
    mod_loader: u8,
}

#[derive(Deserialize)]
struct FilesResponse {
    data: Vec<FileData>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct FileData {
    id: u64,
    #[serde(default)]
    display_name: String,
    file_name: String,
    #[serde(default)]
    release_type: u8,
    file_date: String,
    #[serde(default)]
    download_count: u64,
    #[serde(default)]
    file_length: u64,
    download_url: Option<String>,
    #[serde(default)]
    hashes: Vec<FileHash>,
    #[serde(default)]
    game_versions: Vec<String>,
    #[serde(default)]
    dependencies: Vec<FileDependencyData>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct FileDependencyData {
    mod_id: u64,
    relation_type: u8,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct FileHash {
    algo: u8,
    value: String,
}

fn get_api_key() -> Result<String, String> {
    std::env::var("CURSEFORGE_API_KEY")
        .ok()
        .filter(|key| !key.trim().is_empty())
        .ok_or_else(|| {
            "CurseForge requires CURSEFORGE_API_KEY in the launcher's process environment. No API key is bundled.".to_string()
        })
}

fn loader_type(mod_loader: &str) -> Result<u8, String> {
    match mod_loader.to_ascii_lowercase().as_str() {
        "forge" => Ok(1),
        "fabric" => Ok(4),
        "quilt" => Ok(5),
        "neoforge" => Ok(6),
        _ => {
            Err("Unsupported CurseForge mod loader. Use forge, fabric, quilt, or neoforge.".into())
        }
    }
}

fn loader_name(mod_loader: u8) -> Option<&'static str> {
    match mod_loader {
        1 => Some("forge"),
        4 => Some("fabric"),
        5 => Some("quilt"),
        6 => Some("neoforge"),
        _ => None,
    }
}

fn api_client() -> Result<Client, String> {
    Client::builder()
        .user_agent("HTRLauncher/1.0.15")
        .timeout(std::time::Duration::from_secs(30))
        .build()
        .map_err(|error| format!("Could not initialize CurseForge client: {error}"))
}

pub fn search(
    query: &str,
    mc_version: &str,
    mod_loader: &str,
    sort_by_downloads: bool,
) -> Result<Vec<CurseForgeMod>, String> {
    let api_key = get_api_key()?;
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
    if query.trim().is_empty() && !sort_by_downloads {
        return Err("CurseForge search query cannot be empty.".into());
    }

    let response = api_client()?
        .get(SEARCH_URL)
        .header("x-api-key", api_key)
        .query(&{
            let mut params = vec![
                ("gameId", "432".to_string()),
                ("classId", "6".to_string()),
                ("gameVersion", mc_version.to_string()),
                ("modLoaderType", loader_type.to_string()),
                ("pageSize", "20".to_string()),
            ];
            if !query.trim().is_empty() {
                params.push(("searchFilter", query.trim().to_string()));
            }
            if sort_by_downloads {
                params.push(("sortField", "6".to_string()));
                params.push(("sortOrder", "desc".to_string()));
            }
            params
        })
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
                slug: item.slug,
                icon_url: item.logo.map(|logo| logo.url),
                download_count: item.download_count,
                download_url: latest.as_ref().and_then(|file| file.download_url.clone()),
                file_name: latest.and_then(|file| file.file_name),
            }
        })
        .collect())
}

pub fn get_mod_details(mod_id: u64) -> Result<CurseForgeModDetails, String> {
    let response = api_client()?
        .get(format!("{MODS_URL}/{mod_id}"))
        .header("x-api-key", get_api_key()?)
        .send()
        .map_err(|error| format!("CurseForge mod details request failed: {error}"))?;
    if !response.status().is_success() {
        return Err(format!(
            "CurseForge mod details returned HTTP {}.",
            response.status()
        ));
    }
    let details: ModDetailsResponse = response
        .json()
        .map_err(|error| format!("CurseForge returned invalid mod details: {error}"))?;
    let mut game_versions = Vec::new();
    let mut loaders = Vec::new();
    for index in details.data.latest_files_indexes {
        if !game_versions.contains(&index.game_version) {
            game_versions.push(index.game_version);
        }
        if let Some(loader) = loader_name(index.mod_loader) {
            if !loaders.iter().any(|known| known == loader) {
                loaders.push(loader.to_string());
            }
        }
    }
    Ok(CurseForgeModDetails {
        name: details.data.name,
        game_versions,
        loaders,
    })
}

pub fn get_mod_files(
    mod_id: u64,
    mc_version: &str,
    mod_loader: &str,
) -> Result<Vec<CurseForgeFile>, String> {
    let loader_type = loader_type(mod_loader)?.to_string();
    let response = api_client()?
        .get(format!("{MODS_URL}/{mod_id}/files"))
        .header("x-api-key", get_api_key()?)
        .query(&[
            ("gameVersion", mc_version),
            ("modLoaderType", loader_type.as_str()),
            ("pageSize", "50"),
            ("index", "0"),
        ])
        .send()
        .map_err(|error| format!("CurseForge file versions request failed: {error}"))?;
    if !response.status().is_success() {
        return Err(format!(
            "CurseForge file versions returned HTTP {}.",
            response.status()
        ));
    }
    let files: FilesResponse = response
        .json()
        .map_err(|error| format!("CurseForge returned invalid file versions: {error}"))?;
    Ok(files
        .data
        .into_iter()
        .map(|file| {
            let sha1 = file
                .hashes
                .into_iter()
                .find(|hash| hash.algo == 1)
                .map(|hash| hash.value);
            CurseForgeFile {
                id: file.id,
                display_name: file.display_name,
                file_name: file.file_name,
                release_type: file.release_type,
                file_date: file.file_date,
                download_count: file.download_count,
                file_length: file.file_length,
                download_url: file.download_url,
                sha1,
                game_versions: file.game_versions,
                dependencies: file
                    .dependencies
                    .into_iter()
                    .map(|dependency| CurseForgeDependency {
                        mod_id: dependency.mod_id,
                        relation_type: dependency.relation_type,
                    })
                    .collect(),
            }
        })
        .collect())
}
