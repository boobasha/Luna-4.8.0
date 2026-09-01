# LunaGC 4.8 client patch

This directory contains the clean first-stage 4.8 client connectivity patch.

## Build

Production build (diagnostics are not compiled):

```powershell
cargo build --release --locked
```

Development build with the local diagnostics console:

```powershell
cargo build --release --locked --features diagnostics
```

The DLL is written to `target/release/ext.dll`.

## Configuration

Copy `config.example.toml` next to `GenshinImpact.exe` or `YuanShen.exe` and
rename it to `lunagc-patch.toml`. The DLL resolves configuration relative to the
client executable, not relative to the injector working directory.

If the file is absent, the safe local defaults are dispatch `127.0.0.1:8088`
and game port `22101`, with diagnostics disabled. If the file exists but is
invalid, networking hooks are not installed.

`diagnostics.console_enabled` opens a native Windows console and mirrors patch
log lines. Diagnostics are disabled by default, and a production DLL does not
contain the console code. The patch does not expose an HTTP/Web diagnostics API.

The legacy all-in-one source remains recoverable from
`../../archives/hk4e-patch-4.8-legacy-source.zip`.
### Diagnostics logging

The `[diagnostics]` section has two independent outputs. `console_enabled` controls the native
Windows console. `log_file_enabled` controls creation/appending of `lunagc-patch.log` next to the
game executable. Log timestamps use readable local time with millisecond precision. Diagnostics
include configuration/target details, unique signature matches, hook installation status, RSA and
signature compatibility events, and each HTTP endpoint redirect. URL query values are redacted.
