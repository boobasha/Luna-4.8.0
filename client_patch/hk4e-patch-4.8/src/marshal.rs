use anyhow::{Context, Result};
use std::ffi::CStr;
use std::sync::OnceLock;

use crate::util;

const PTR_TO_STRING_ANSI: &str =
    "0F 1F 80 00 00 00 00 E9 ?? ?? ?? ?? 66 66 2E 0F 1F 84 00 00 00 00 00 56 48 83 EC 20 48 85 C9";
const PTR_TO_STRING_ANSI_OFFSET: usize = 0x17;

type MarshalPtrToStringAnsi = unsafe extern "win64" fn(*const u8) -> *const u8;
static PTR_TO_STRING_ANSI_ADDR: OnceLock<usize> = OnceLock::new();

pub unsafe fn init(module: &str) -> Result<usize> {
    if let Some(address) = PTR_TO_STRING_ANSI_ADDR.get() {
        return Ok(*address);
    }
    let match_address = util::pattern_scan_il2cpp(module, PTR_TO_STRING_ANSI)? as usize;
    let address = match_address + PTR_TO_STRING_ANSI_OFFSET;
    PTR_TO_STRING_ANSI_ADDR
        .set(address)
        .map_err(|_| anyhow::anyhow!("marshal function was initialized concurrently"))?;
    Ok(address)
}

pub unsafe fn ptr_to_string_ansi(content: &CStr) -> Result<*const u8> {
    let address = *PTR_TO_STRING_ANSI_ADDR
        .get()
        .context("marshal function is not initialized")?;
    let function = std::mem::transmute::<usize, MarshalPtrToStringAnsi>(address);
    Ok(function(content.to_bytes_with_nul().as_ptr()))
}
