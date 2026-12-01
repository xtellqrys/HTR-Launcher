// [ADDED] Locate Java runtimes using environment, PATH, standard Windows directories, and registry.
use std::{
    collections::BTreeSet,
    env,
    path::{Path, PathBuf},
    process::Command,
};

#[cfg(windows)]
use std::os::windows::process::CommandExt;

#[cfg(windows)]
const CREATE_NO_WINDOW: u32 = 0x08000000;

pub fn detect_java() -> Result<Vec<String>, String> {
    let mut candidates = BTreeSet::new();
    if let Some(home) = env::var_os("JAVA_HOME") {
        add_java(&mut candidates, PathBuf::from(home));
    }

    if let Some(path) = env::var_os("PATH") {
        for directory in env::split_paths(&path) {
            add_executable(&mut candidates, directory.join(java_executable()));
        }
    }

    #[cfg(windows)]
    {
        for variable in ["ProgramFiles", "ProgramFiles(x86)", "ProgramW6432"] {
            if let Some(root) = env::var_os(variable) {
                let root = PathBuf::from(root);
                for vendor in [
                    "Java",
                    "Eclipse Adoptium",
                    "Microsoft",
                    "Zulu",
                    "Amazon Corretto",
                    "BellSoft",
                ] {
                    if let Ok(entries) = std::fs::read_dir(root.join(vendor)) {
                        for entry in entries.flatten() {
                            add_java(&mut candidates, entry.path());
                        }
                    }
                }
            }
        }
        add_registry_java(&mut candidates);
    }

    Ok(candidates
        .into_iter()
        .map(|path| path.to_string_lossy().into_owned())
        .collect())
}

pub fn major_version(java_path: &str) -> Result<u32, String> {
    let output = hidden_java(Path::new(java_path))
        .arg("-version")
        .output()
        .map_err(|error| format!("Could not query the selected Java runtime: {error}"))?;
    if !output.status.success() {
        return Err("The selected Java runtime failed its version check.".into());
    }

    let version = format!(
        "{}{}",
        String::from_utf8_lossy(&output.stdout),
        String::from_utf8_lossy(&output.stderr)
    );
    parse_java_major(&version)
        .ok_or_else(|| "Could not determine the selected Java runtime version.".into())
}

fn parse_java_major(output: &str) -> Option<u32> {
    output.lines().find_map(|line| {
        let (_, version) = line.split_once("version")?;
        let version = version.split_whitespace().next()?.trim_matches('"');
        let version = version.strip_prefix("1.").unwrap_or(version);
        version
            .split(|character: char| !character.is_ascii_digit())
            .next()?
            .parse()
            .ok()
    })
}

fn java_executable() -> &'static str {
    if cfg!(windows) {
        "java.exe"
    } else {
        "java"
    }
}

#[cfg(windows)]
fn hidden_java(java_path: &Path) -> Command {
    let mut command = Command::new(java_path);
    command.creation_flags(CREATE_NO_WINDOW);
    command
}

#[cfg(not(windows))]
fn hidden_java(java_path: &Path) -> Command {
    Command::new(java_path)
}

fn add_java(results: &mut BTreeSet<PathBuf>, home: PathBuf) {
    add_executable(results, home.join("bin").join(java_executable()));
    if home
        .file_name()
        .map(|n| n.eq_ignore_ascii_case("bin"))
        .unwrap_or(false)
    {
        add_executable(results, home.join(java_executable()));
    }
}

fn add_executable(results: &mut BTreeSet<PathBuf>, path: PathBuf) {
    // [FIXED] Verify candidates execute as Java instead of treating any file named java.exe as valid.
    if !path.is_file() {
        return;
    }
    let Ok(path) = path.canonicalize() else {
        return;
    };
    if results.contains(&path) {
        return;
    }
    let Ok(output) = hidden_java(&path).arg("-version").output() else {
        return;
    };
    let version = format!(
        "{}{}",
        String::from_utf8_lossy(&output.stdout),
        String::from_utf8_lossy(&output.stderr)
    )
    .to_ascii_lowercase();
    if output.status.success() && version.contains("version") {
        results.insert(path);
    }
}

#[cfg(windows)]
fn add_registry_java(results: &mut BTreeSet<PathBuf>) {
    use winreg::{enums::HKEY_LOCAL_MACHINE, RegKey};
    let machine = RegKey::predef(HKEY_LOCAL_MACHINE);
    for subkey in [
        r"SOFTWARE\JavaSoft\Java Runtime Environment",
        r"SOFTWARE\JavaSoft\JDK",
        r"SOFTWARE\Eclipse Adoptium\JDK",
    ] {
        if let Ok(key) = machine.open_subkey(subkey) {
            if let Ok(version) = key.get_value::<String, _>("CurrentVersion") {
                if let Ok(version_key) = key.open_subkey(version) {
                    for value in ["JavaHome", "InstallationPath"] {
                        if let Ok(home) = version_key.get_value::<String, _>(value) {
                            add_java(results, PathBuf::from(home));
                        }
                    }
                }
            }
        }
    }
}

#[cfg(not(windows))]
fn add_registry_java(_results: &mut BTreeSet<PathBuf>) {}

#[allow(dead_code)]
fn _path_exists(path: &Path) -> bool {
    path.is_file()
}

#[cfg(test)]
mod tests {
    use super::parse_java_major;

    #[test]
    fn parses_modern_and_legacy_java_versions() {
        assert_eq!(
            parse_java_major("openjdk version \"21.0.8\" 2026-07-14"),
            Some(21)
        );
        assert_eq!(parse_java_major("java version \"1.8.0_452\""), Some(8));
    }
}
