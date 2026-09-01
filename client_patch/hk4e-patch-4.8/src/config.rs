use anyhow::{bail, Context, Result};
use std::collections::{HashMap, HashSet};
use std::net::IpAddr;
use std::path::{Path, PathBuf};
use windows::Win32::System::LibraryLoader::GetModuleFileNameW;

pub const CONFIG_FILE_NAME: &str = "lunagc-patch.toml";

#[derive(Clone, Debug)]
pub struct DispatchConfig {
    pub host: String,
    pub port: u16,
    pub game_port: u16,
    pub scheme: String,
}

impl DispatchConfig {
    pub fn authority(&self) -> String {
        if self.host.parse::<std::net::Ipv6Addr>().is_ok() {
            format!("[{}]:{}", self.host, self.port)
        } else {
            format!("{}:{}", self.host, self.port)
        }
    }

    pub fn base_url(&self) -> String {
        format!("{}://{}", self.scheme, self.authority())
    }
}

#[derive(Clone, Debug)]
pub struct DiagnosticsConfig {
    pub enabled: bool,
    pub console_enabled: bool,
    pub log_file_enabled: bool,
}

#[derive(Clone, Debug)]
pub struct PatchConfig {
    pub config_version: u32,
    pub dispatch: DispatchConfig,
    pub diagnostics: DiagnosticsConfig,
    pub source_path: Option<PathBuf>,
}

impl Default for PatchConfig {
    fn default() -> Self {
        Self {
            config_version: 1,
            dispatch: DispatchConfig {
                host: "127.0.0.1".into(),
                port: 8088,
                game_port: 22101,
                scheme: "http".into(),
            },
            diagnostics: DiagnosticsConfig {
                enabled: false,
                console_enabled: false,
                log_file_enabled: true,
            },
            source_path: None,
        }
    }
}

pub fn executable_path() -> Result<PathBuf> {
    let mut buffer = vec![0u16; 32_768];
    let length = unsafe { GetModuleFileNameW(None, &mut buffer) } as usize;
    if length == 0 || length >= buffer.len() {
        bail!("GetModuleFileNameW failed or returned a truncated path");
    }
    buffer.truncate(length);
    Ok(PathBuf::from(
        String::from_utf16(&buffer).context("invalid executable path")?,
    ))
}

pub fn load_for_executable(exe_path: &Path) -> Result<PatchConfig> {
    let exe_dir = exe_path
        .parent()
        .context("executable has no parent directory")?;
    let path = exe_dir.join(CONFIG_FILE_NAME);
    if !path.exists() {
        return Ok(PatchConfig::default());
    }

    let metadata = std::fs::symlink_metadata(&path)
        .with_context(|| format!("cannot inspect {}", path.display()))?;
    if !metadata.is_file() || metadata.file_type().is_symlink() {
        bail!("configuration must be a regular, non-symlink file");
    }

    let text = std::fs::read_to_string(&path)
        .with_context(|| format!("cannot read {} as UTF-8", path.display()))?;
    let values = parse_flat_toml(&text)?;
    let mut cfg = PatchConfig::default();
    cfg.source_path = Some(path);

    cfg.config_version = read_u32(&values, "", "config_version", 1)?;
    if cfg.config_version != 1 {
        bail!("unsupported config_version {}", cfg.config_version);
    }

    cfg.dispatch.host = read_string(&values, "dispatch", "host", "127.0.0.1")?;
    validate_host(&cfg.dispatch.host)?;
    cfg.dispatch.port = read_port(&values, "dispatch", "port", 8088)?;
    cfg.dispatch.game_port = read_port(&values, "dispatch", "game_port", 22101)?;
    cfg.dispatch.scheme = read_string(&values, "dispatch", "scheme", "http")?;
    if cfg.dispatch.scheme != "http" {
        bail!("dispatch.scheme currently supports only http");
    }

    cfg.diagnostics.enabled = read_bool(&values, "diagnostics", "enabled", false)?;
    cfg.diagnostics.console_enabled = read_bool(&values, "diagnostics", "console_enabled", false)?;
    cfg.diagnostics.log_file_enabled = read_bool(&values, "diagnostics", "log_file_enabled", true)?;

    Ok(cfg)
}

fn validate_host(host: &str) -> Result<()> {
    if host.parse::<IpAddr>().is_ok() {
        return Ok(());
    }
    if host.is_empty()
        || host.len() > 253
        || host.starts_with('.')
        || host.ends_with('.')
        || host.contains(['/', '\\', '@', ':', '?', '#'])
        || host.chars().any(|c| c.is_whitespace() || c.is_control())
    {
        bail!("invalid dispatch.host");
    }
    for label in host.split('.') {
        if label.is_empty()
            || label.len() > 63
            || label.starts_with('-')
            || label.ends_with('-')
            || !label.chars().all(|c| c.is_ascii_alphanumeric() || c == '-')
        {
            bail!("invalid dispatch hostname label");
        }
    }
    Ok(())
}

type Values = HashMap<(String, String), String>;

fn parse_flat_toml(text: &str) -> Result<Values> {
    let mut section = String::new();
    let mut out = HashMap::new();
    let allowed_sections = ["", "dispatch", "diagnostics"];
    for (index, raw) in text.lines().enumerate() {
        let line = strip_comment(raw).trim();
        if line.is_empty() {
            continue;
        }
        if line.starts_with('[') && line.ends_with(']') {
            section = line[1..line.len() - 1].trim().to_string();
            if !allowed_sections.contains(&section.as_str()) {
                bail!("line {}: unknown section [{}]", index + 1, section);
            }
            continue;
        }
        let (key, value) = line
            .split_once('=')
            .with_context(|| format!("line {}: expected key = value", index + 1))?;
        let key = key.trim();
        if key.is_empty() || !key.chars().all(|c| c.is_ascii_alphanumeric() || c == '_') {
            bail!("line {}: invalid key", index + 1);
        }
        let tuple = (section.clone(), key.to_string());
        if out.insert(tuple, value.trim().to_string()).is_some() {
            bail!("line {}: duplicate key", index + 1);
        }
    }

    let allowed_keys: HashSet<(&str, &str)> = [
        ("", "config_version"),
        ("dispatch", "host"),
        ("dispatch", "port"),
        ("dispatch", "game_port"),
        ("dispatch", "scheme"),
        ("diagnostics", "enabled"),
        ("diagnostics", "console_enabled"),
        ("diagnostics", "log_file_enabled"),
    ]
    .into_iter()
    .collect();
    for (section, key) in out.keys() {
        if !allowed_keys.contains(&(section.as_str(), key.as_str())) {
            bail!("unknown configuration key {}.{}", section, key);
        }
    }
    Ok(out)
}

fn strip_comment(line: &str) -> &str {
    let mut quoted = false;
    let mut escaped = false;
    for (index, ch) in line.char_indices() {
        if escaped {
            escaped = false;
        } else if ch == '\\' && quoted {
            escaped = true;
        } else if ch == '"' {
            quoted = !quoted;
        } else if ch == '#' && !quoted {
            return &line[..index];
        }
    }
    line
}

fn raw<'a>(values: &'a Values, section: &str, key: &str) -> Option<&'a str> {
    values
        .get(&(section.to_string(), key.to_string()))
        .map(String::as_str)
}

fn read_string(values: &Values, section: &str, key: &str, default: &str) -> Result<String> {
    let Some(value) = raw(values, section, key) else {
        return Ok(default.to_string());
    };
    if value.len() < 2 || !value.starts_with('"') || !value.ends_with('"') {
        bail!("{}.{} must be a quoted string", section, key);
    }
    let body = &value[1..value.len() - 1];
    if body.contains('"') || body.contains('\\') {
        bail!(
            "{}.{} does not support escapes or embedded quotes",
            section,
            key
        );
    }
    Ok(body.to_string())
}

fn read_bool(values: &Values, section: &str, key: &str, default: bool) -> Result<bool> {
    match raw(values, section, key) {
        None => Ok(default),
        Some("true") => Ok(true),
        Some("false") => Ok(false),
        Some(_) => bail!("{}.{} must be true or false", section, key),
    }
}

fn read_u32(values: &Values, section: &str, key: &str, default: u32) -> Result<u32> {
    raw(values, section, key)
        .map(|v| {
            v.parse::<u32>()
                .with_context(|| format!("{}.{} must be an integer", section, key))
        })
        .unwrap_or(Ok(default))
}

fn read_port(values: &Values, section: &str, key: &str, default: u16) -> Result<u16> {
    let port = raw(values, section, key)
        .map(|v| {
            v.parse::<u16>()
                .with_context(|| format!("{}.{} must be a valid port", section, key))
        })
        .unwrap_or(Ok(default))?;
    if port == 0 {
        bail!("{}.{} is outside the allowed port range", section, key);
    }
    Ok(port)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_supported_schema() {
        let values = parse_flat_toml(
            r#"
                config_version = 1
                [dispatch]
                host = "192.168.1.8"
                port = 8088
                game_port = 22101
                scheme = "http"
                [diagnostics]
                enabled = false
                console_enabled = true
                log_file_enabled = false
            "#,
        )
        .unwrap();
        assert_eq!(read_u32(&values, "", "config_version", 0).unwrap(), 1);
        assert_eq!(
            read_string(&values, "dispatch", "host", "").unwrap(),
            "192.168.1.8"
        );
        assert_eq!(
            read_port(&values, "dispatch", "game_port", 0).unwrap(),
            22101
        );
    }

    #[test]
    fn rejects_unknown_keys() {
        assert!(parse_flat_toml("[dispatch]\nmagic = 1").is_err());
        assert!(parse_flat_toml("[unsupported]\nenabled = false").is_err());
    }
}
