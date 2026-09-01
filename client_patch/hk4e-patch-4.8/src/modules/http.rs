use super::{MhyContext, MhyModule, ModuleType};
use crate::config::DispatchConfig;
use crate::{logging, marshal, util};
use anyhow::{Context, Result};
use ilhook::x64::Registers;
use std::ffi::CString;
use std::sync::OnceLock;

const WEB_REQUEST_UTILS_MAKE_INITIAL_URL: &str = "55 41 56 56 57 53 48 81 EC ?? ?? ?? ?? 48 8D AC 24 ?? ?? ?? ?? 48 C7 45 ?? ?? ?? ?? ?? 48 89 D6 48 89 CF 48 8B 0D ?? ?? ?? ??";
const BROWSER_LOAD_URL: &str = "41 B0 01 E9 08 00 00 00 0F 1F 84 00 00 00 00 00 56 57";
const BROWSER_LOAD_URL_OFFSET: usize = 0x10;

static DISPATCH: OnceLock<DispatchConfig> = OnceLock::new();

pub struct Http;

pub fn configure(config: &DispatchConfig) -> Result<()> {
    DISPATCH
        .set(config.clone())
        .map_err(|_| anyhow::anyhow!("dispatch configuration was already initialized"))
}

impl MhyModule for MhyContext<Http> {
    unsafe fn init(&mut self) -> Result<()> {
        DISPATCH
            .get()
            .context("dispatch configuration is missing")?;
        let initial =
            util::pattern_scan_il2cpp(self.assembly_name, WEB_REQUEST_UTILS_MAKE_INITIAL_URL)?;
        logging::log(format!(
            "HTTP signature unique match: MakeInitialUrl=0x{:X}",
            initial as usize
        ));
        self.interceptor
            .attach(initial as usize, on_make_initial_url)?;
        logging::log("HTTP hook installed: MakeInitialUrl");

        let browser = util::pattern_scan_il2cpp(self.assembly_name, BROWSER_LOAD_URL)?;
        logging::log(format!(
            "HTTP signature unique match: BrowserLoadUrl=0x{:X} hook_offset=0x{:X}",
            browser as usize, BROWSER_LOAD_URL_OFFSET
        ));
        self.interceptor.attach(
            browser as usize + BROWSER_LOAD_URL_OFFSET,
            on_browser_load_url,
        )?;
        logging::log("HTTP hook installed: BrowserLoadUrl");
        Ok(())
    }

    unsafe fn de_init(&mut self) -> Result<()> {
        self.interceptor.hooks.clear();
        Ok(())
    }

    fn get_module_type(&self) -> ModuleType {
        ModuleType::Http
    }
}

unsafe fn managed_utf16(address: u64) -> Option<String> {
    if address < 0x10_000 {
        return None;
    }
    let length = *((address + 16) as *const u32) as usize;
    if length == 0 || length > 16_384 {
        return None;
    }
    let slice = std::slice::from_raw_parts((address + 20) as *const u16, length);
    Some(String::from_utf16_lossy(slice))
}

fn redirected_url(original: &str, include_current_region: bool) -> Option<String> {
    if !include_current_region && original.contains("/query_cur_region") {
        return None;
    }
    let target = DISPATCH.get()?;
    let scheme = original.find("://")?;
    let after_authority = &original[scheme + 3..];
    let path_start = after_authority.find('/').unwrap_or(after_authority.len());
    let suffix = &after_authority[path_start..];
    Some(format!("{}{}", target.base_url(), suffix))
}

unsafe fn replace_register_url(register: &mut u64, include_current_region: bool) {
    let Some(original) = managed_utf16(*register) else {
        return;
    };
    let Some(replacement) = redirected_url(&original, include_current_region) else {
        return;
    };
    let Ok(cstring) = CString::new(replacement.as_bytes()) else {
        return;
    };
    match marshal::ptr_to_string_ansi(cstring.as_c_str()) {
        Ok(managed) => {
            logging::log(format!(
                "HTTP redirect: {} -> {}",
                printable_url(&original),
                printable_url(&replacement)
            ));
            *register = managed as u64;
        }
        Err(error) => {
            logging::log(format!(
                "HTTP redirect failed during managed string allocation: {} ({error:#})",
                printable_url(&original)
            ));
        }
    }
}

fn printable_url(url: &str) -> String {
    match url.split_once('?') {
        Some((path, _)) => format!("{path}?<query-redacted>"),
        None => url.to_string(),
    }
}

unsafe extern "win64" fn on_make_initial_url(registers: *mut Registers, _: usize) {
    replace_register_url(&mut (*registers).rcx, false);
}

unsafe extern "win64" fn on_browser_load_url(registers: *mut Registers, _: usize) {
    replace_register_url(&mut (*registers).rdx, true);
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn preserves_path_and_query() {
        let _ = configure(&DispatchConfig {
            host: "192.168.1.5".into(),
            port: 8088,
            game_port: 22101,
            scheme: "http".into(),
        });
        assert_eq!(
            redirected_url("https://official.example/path?q=1", true).as_deref(),
            Some("http://192.168.1.5:8088/path?q=1")
        );
    }
}
