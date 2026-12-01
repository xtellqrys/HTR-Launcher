use reqwest::blocking::{
    multipart::{Form, Part},
    Client,
};
use std::{fs, path::Path, time::Duration};

const MAX_SKIN_BYTES: u64 = 1024 * 1024;
const PNG_SIGNATURE: &[u8; 8] = b"\x89PNG\r\n\x1a\n";

pub fn upload_skin(access_token: String, file_path: String, variant: String) -> Result<(), String> {
    if access_token.trim().is_empty() {
        return Err("The selected Minecraft account has no access token. Sign in again.".into());
    }
    if variant != "classic" && variant != "slim" {
        return Err("Choose either the Classic or Slim skin model.".into());
    }

    let path = Path::new(&file_path);
    if !path
        .extension()
        .and_then(|extension| extension.to_str())
        .is_some_and(|extension| extension.eq_ignore_ascii_case("png"))
    {
        return Err("Choose a PNG skin file.".into());
    }
    let metadata = fs::symlink_metadata(path)
        .map_err(|error| format!("Could not inspect the selected skin file: {error}"))?;
    if !metadata.file_type().is_file() || metadata.file_type().is_symlink() {
        return Err("The selected skin path is not a regular file.".into());
    }
    if metadata.len() > MAX_SKIN_BYTES {
        return Err("Skin PNG files must be 1 MiB or smaller.".into());
    }
    let bytes =
        fs::read(path).map_err(|error| format!("Could not read the selected skin: {error}"))?;
    validate_skin_png(&bytes)?;

    let file = Part::bytes(bytes)
        .file_name("skin.png")
        .mime_str("image/png")
        .map_err(|error| format!("Could not prepare the skin upload: {error}"))?;
    let form = Form::new().text("variant", variant).part("file", file);
    let response = Client::builder()
        .timeout(Duration::from_secs(30))
        .build()
        .map_err(|error| format!("Could not prepare the Minecraft skin request: {error}"))?
        .post("https://api.minecraftservices.com/minecraft/profile/skins")
        .bearer_auth(access_token)
        .multipart(form)
        .send()
        .map_err(|error| format!("Could not upload the skin to Minecraft: {error}"))?;

    if !response.status().is_success() {
        let status = response.status();
        let body = response.text().map_err(|error| {
            format!("Minecraft rejected the skin upload ({status}); response read failed: {error}")
        })?;
        let detail = body.trim();
        return Err(if detail.is_empty() {
            format!("Minecraft rejected the skin upload ({status}). Check the account and PNG file, then try again.")
        } else {
            format!("Minecraft rejected the skin upload ({status}): {detail}")
        });
    }

    Ok(())
}

fn validate_skin_png(bytes: &[u8]) -> Result<(), String> {
    if bytes.len() < 24 || &bytes[..8] != PNG_SIGNATURE || &bytes[12..16] != b"IHDR" {
        return Err("The selected file is not a valid PNG skin.".into());
    }
    let width = u32::from_be_bytes(bytes[16..20].try_into().expect("checked PNG header length"));
    let height = u32::from_be_bytes(bytes[20..24].try_into().expect("checked PNG header length"));
    if width != 64 || (height != 64 && height != 32) {
        return Err("Skin images must be 64×64 pixels (or the legacy 64×32 format).".into());
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::{validate_skin_png, PNG_SIGNATURE};

    fn png_header(width: u32, height: u32) -> Vec<u8> {
        let mut bytes = vec![0; 24];
        bytes[..8].copy_from_slice(PNG_SIGNATURE);
        bytes[12..16].copy_from_slice(b"IHDR");
        bytes[16..20].copy_from_slice(&width.to_be_bytes());
        bytes[20..24].copy_from_slice(&height.to_be_bytes());
        bytes
    }

    #[test]
    fn accepts_supported_skin_dimensions() {
        assert!(validate_skin_png(&png_header(64, 64)).is_ok());
        assert!(validate_skin_png(&png_header(64, 32)).is_ok());
    }

    #[test]
    fn rejects_non_png_and_unsupported_dimensions() {
        assert!(validate_skin_png(b"not a png").is_err());
        assert!(validate_skin_png(&png_header(128, 128)).is_err());
    }
}
