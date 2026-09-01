use std::io::Write;
use std::path::{Path, PathBuf};
#[cfg(feature = "diagnostics")]
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::OnceLock;

struct Logger {
    path: Option<PathBuf>,
}

static LOGGER: OnceLock<Logger> = OnceLock::new();
#[cfg(feature = "diagnostics")]
static CONSOLE_ENABLED: AtomicBool = AtomicBool::new(false);

pub fn init(exe_dir: &Path, file_enabled: bool) {
    let _ = LOGGER.set(Logger {
        path: file_enabled.then(|| exe_dir.join("lunagc-patch.log")),
    });
}

pub fn log(message: impl AsRef<str>) {
    let message = message.as_ref();
    let line = format!("[{}] {}", local_timestamp(), message);
    #[cfg(feature = "diagnostics")]
    write_console_line(&line);
    if let Some(logger) = LOGGER.get() {
        let Some(path) = logger.path.as_ref() else {
            return;
        };
        if let Ok(mut file) = std::fs::OpenOptions::new()
            .create(true)
            .append(true)
            .open(path)
        {
            let _ = writeln!(file, "{line}");
        }
    }
}

fn local_timestamp() -> String {
    use windows::Win32::System::SystemInformation::GetLocalTime;

    let time = unsafe { GetLocalTime() };
    format!(
        "{:04}-{:02}-{:02} {:02}:{:02}:{:02}.{:03}",
        time.wYear,
        time.wMonth,
        time.wDay,
        time.wHour,
        time.wMinute,
        time.wSecond,
        time.wMilliseconds
    )
}

#[cfg(feature = "diagnostics")]
pub fn enable_console() -> anyhow::Result<()> {
    use windows::Win32::System::Console::{AllocConsole, SetConsoleOutputCP};

    unsafe {
        AllocConsole()?;
        let _ = SetConsoleOutputCP(65001);
    }
    CONSOLE_ENABLED.store(true, Ordering::Release);
    Ok(())
}

#[cfg(feature = "diagnostics")]
fn write_console_line(line: &str) {
    use windows::Win32::System::Console::{GetStdHandle, WriteConsoleA, STD_OUTPUT_HANDLE};

    if !CONSOLE_ENABLED.load(Ordering::Acquire) {
        return;
    }
    let mut bytes = line.as_bytes().to_vec();
    bytes.extend_from_slice(b"\r\n");
    unsafe {
        if let Ok(handle) = GetStdHandle(STD_OUTPUT_HANDLE) {
            let _ = WriteConsoleA(handle, &bytes, None, None);
        }
    }
}
