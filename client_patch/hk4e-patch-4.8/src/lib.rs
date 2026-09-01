use std::sync::{Mutex, OnceLock};

use anyhow::{Context, Result};
use modules::{GachaRoute, Http, MhyContext, ModuleManager, Security};
use windows::Win32::Foundation::HINSTANCE;
use windows::Win32::System::SystemServices::DLL_PROCESS_ATTACH;

mod config;
#[cfg(feature = "diagnostics")]
mod diagnostics;
mod interceptor;
mod logging;
mod marshal;
mod modules;
mod util;

static MODULE_MANAGER: OnceLock<Mutex<ModuleManager>> = OnceLock::new();

unsafe fn initialize() -> Result<()> {
    let exe_path = config::executable_path()?;
    let exe_dir = exe_path
        .parent()
        .context("executable has no parent directory")?;
    let exe_name = exe_path
        .file_name()
        .and_then(|name| name.to_str())
        .context("executable name is not valid Unicode")?;
    let assembly_name: &'static str = match exe_name {
        "GenshinImpact.exe" => "GenshinImpact.exe",
        "YuanShen.exe" => "YuanShen.exe",
        _ => anyhow::bail!("process guard rejected executable {exe_name}"),
    };

    let patch_config = config::load_for_executable(&exe_path)
        .context("configuration rejected; networking hooks were not installed")?;
    logging::init(exe_dir, patch_config.diagnostics.log_file_enabled);
    #[cfg(feature = "diagnostics")]
    diagnostics::configure_console(&patch_config);
    logging::log("LunaGC 4.8 patch initialization started");
    logging::log(format!(
        "configuration path: {}",
        patch_config.source_path.as_ref().map_or_else(
            || "<built-in defaults>".to_string(),
            |path| path.display().to_string()
        )
    ));
    logging::log(format!(
        "configuration accepted: dispatch_url={}, game_udp_port={}, file_log={}",
        patch_config.dispatch.base_url(),
        patch_config.dispatch.game_port,
        patch_config.diagnostics.log_file_enabled
    ));

    modules::http::configure(&patch_config.dispatch)?;
    let marshal_address = marshal::init(assembly_name)?;
    logging::log(format!(
        "4.8 signature gate passed: marshal address 0x{marshal_address:X}"
    ));

    let manager = MODULE_MANAGER.get_or_init(|| Mutex::new(ModuleManager::default()));
    let mut manager = manager
        .lock()
        .map_err(|_| anyhow::anyhow!("module manager lock poisoned"))?;

    manager
        .enable(MhyContext::<Security>::new(assembly_name))
        .context("Security module failed its 4.8 signature gate")?;
    logging::log("Security module initialized");

    if let Err(error) = manager.enable(MhyContext::<Http>::new(assembly_name)) {
        manager.disable(modules::ModuleType::Security);
        return Err(error).context("HTTP module failed; Security hooks were rolled back");
    }
    logging::log("HTTP module initialized");

    if let Err(error) = manager.enable(MhyContext::<GachaRoute>::new(assembly_name)) {
        manager.disable(modules::ModuleType::Http);
        manager.disable(modules::ModuleType::Security);
        return Err(error).context("Gacha route module failed; networking hooks were rolled back");
    }
    logging::log("Gacha route module initialized");

    #[cfg(feature = "diagnostics")]
    diagnostics::start(&patch_config);

    logging::log("LunaGC 4.8 patch initialization completed");
    Ok(())
}

unsafe fn initialize_guarded() {
    if let Err(error) = std::panic::catch_unwind(|| unsafe { initialize() })
        .map_err(|_| anyhow::anyhow!("initialization panicked"))
        .and_then(|result| result)
    {
        logging::log(format!("initialization failed: {error:#}"));
    }
}

#[no_mangle]
#[allow(non_snake_case)]
unsafe extern "system" fn DllMain(_: HINSTANCE, call_reason: u32, _: *mut ()) -> bool {
    if call_reason == DLL_PROCESS_ATTACH {
        std::thread::spawn(|| initialize_guarded());
    }
    true
}
