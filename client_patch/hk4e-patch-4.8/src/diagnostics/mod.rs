use crate::config::PatchConfig;

pub fn configure_console(config: &PatchConfig) {
    if !config.diagnostics.enabled || !config.diagnostics.console_enabled {
        return;
    }
    match crate::logging::enable_console() {
        Ok(()) => crate::logging::log("diagnostics console enabled"),
        Err(error) => crate::logging::log(format!("diagnostics console unavailable: {error}")),
    }
}

pub fn start(config: &PatchConfig) {
    if !config.diagnostics.enabled {
        crate::logging::log("diagnostics feature compiled but disabled by configuration");
        return;
    }
    crate::logging::log(format!(
        "diagnostics enabled: console={}, file_log={}",
        config.diagnostics.console_enabled, config.diagnostics.log_file_enabled
    ));
}
