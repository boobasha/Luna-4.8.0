use std::ffi::CString;

use super::{MhyContext, MhyModule, ModuleType};
use crate::{logging, marshal, util};
use anyhow::{bail, Result};
use ilhook::x64::Registers;

const MHYRSA_PERFORM_CRYPTO_ACTION: &str = "E8 ?? ?? ?? ?? 66 C7 06 30 82";
const KEY_SIGN_CHECK: &str = "89 DA ?? ?? ?? ?? ?? ?? E8 ?? ?? ?? ?? 89 C3 48 8B 4C 24 ?? 48 31 E1 E8 ?? ?? ?? ?? 89 D8 48 83 C4 ??";
const KEY_SIGN_CHECK_OFFSET: usize = 0x22;
const SDK_UTIL_RSA_ENCRYPT: &str = "41 57 41 56 41 55 41 54 56 57 55 53 48 83 EC ?? 49 89 D6 48 89 CE 48 8B 0D ?? ?? ?? ?? E8 ?? ?? ?? ?? 49 89 C5";

const KEY_SIZE: usize = 268;
static SERVER_PUBLIC_KEY: &[u8] = include_bytes!("../../server_public_key.bin");
static SDK_PUBLIC_KEY: &str = include_str!("../../sdk_public_key.xml");

pub struct Security;

impl MhyModule for MhyContext<Security> {
    unsafe fn init(&mut self) -> Result<()> {
        if SERVER_PUBLIC_KEY.len() != KEY_SIZE {
            bail!("server_public_key.bin must contain exactly {KEY_SIZE} bytes");
        }
        if SDK_PUBLIC_KEY.trim().is_empty() || SDK_PUBLIC_KEY.as_bytes().contains(&0) {
            bail!("sdk_public_key.xml is invalid");
        }

        let rsa = util::pattern_scan_code(self.assembly_name, MHYRSA_PERFORM_CRYPTO_ACTION)?;
        logging::log(format!(
            "Security signature unique match: MhyRsa=0x{:X}",
            rsa as usize
        ));
        self.interceptor.attach(rsa as usize, on_mhy_rsa)?;
        logging::log("Security hook installed: server RSA key compatibility");

        let sign = util::pattern_scan_code(self.assembly_name, KEY_SIGN_CHECK)?;
        logging::log(format!(
            "Security signature unique match: KeySignCheck=0x{:X} hook_offset=0x{:X}",
            sign as usize, KEY_SIGN_CHECK_OFFSET
        ));
        self.interceptor
            .attach(sign as usize + KEY_SIGN_CHECK_OFFSET, after_key_sign_check)?;
        logging::log("Security hook installed: region signature compatibility");

        let sdk = util::pattern_scan_il2cpp(self.assembly_name, SDK_UTIL_RSA_ENCRYPT)?;
        logging::log(format!(
            "Security signature unique match: SdkRsaEncrypt=0x{:X}",
            sdk as usize
        ));
        self.interceptor
            .attach(sdk as usize, on_sdk_util_rsa_encrypt)?;
        logging::log("Security hook installed: SDK RSA key compatibility");
        Ok(())
    }

    unsafe fn de_init(&mut self) -> Result<()> {
        self.interceptor.hooks.clear();
        Ok(())
    }

    fn get_module_type(&self) -> ModuleType {
        ModuleType::Security
    }
}

unsafe extern "win64" fn after_key_sign_check(registers: *mut Registers, _: usize) {
    (*registers).rax = 1;
    logging::log("Security redirect event: accepted private-server region signature");
}

unsafe extern "win64" fn on_mhy_rsa(registers: *mut Registers, _: usize) {
    let encoded_length = (*registers).r8 as usize;
    if encoded_length >= 3 && encoded_length - 3 == KEY_SIZE && (*registers).r12 >= 0x10_000 {
        std::ptr::copy_nonoverlapping(
            SERVER_PUBLIC_KEY.as_ptr(),
            (*registers).r12 as *mut u8,
            SERVER_PUBLIC_KEY.len(),
        );
        logging::log(format!(
            "Security redirect event: replaced server RSA key ({} bytes)",
            SERVER_PUBLIC_KEY.len()
        ));
    }
}

unsafe extern "win64" fn on_sdk_util_rsa_encrypt(registers: *mut Registers, _: usize) {
    let Ok(key) = CString::new(SDK_PUBLIC_KEY) else {
        return;
    };
    if let Ok(managed) = marshal::ptr_to_string_ansi(key.as_c_str()) {
        (*registers).rcx = managed as u64;
        logging::log("Security redirect event: replaced SDK RSA public key");
    }
}
