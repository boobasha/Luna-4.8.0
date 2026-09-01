use anyhow::{bail, Context, Result};
use std::ffi::OsStr;
use std::os::windows::ffi::OsStrExt;
use std::slice;
use winapi::um::winnt::{IMAGE_DOS_HEADER, IMAGE_NT_HEADERS, IMAGE_SECTION_HEADER};
use windows::core::PCWSTR;
use windows::Win32::System::LibraryLoader::GetModuleHandleW;

pub fn wide_str(value: &str) -> Vec<u16> {
    OsStr::new(value)
        .encode_wide()
        .chain(std::iter::once(0))
        .collect()
}

pub unsafe fn pattern_scan_code(module: &str, pattern: &str) -> Result<*mut u8> {
    let (base, size) = code_range(module)?;
    unique_match(base, size, pattern, ".text")
}

pub unsafe fn pattern_scan_il2cpp(module: &str, pattern: &str) -> Result<*mut u8> {
    let (base, size) = section_range(module, "il2cpp")?;
    unique_match(base, size, pattern, "il2cpp")
}

pub unsafe fn module_base(module: &str) -> Result<*const u8> {
    let wide = wide_str(module);
    let handle = GetModuleHandleW(PCWSTR::from_raw(wide.as_ptr()))
        .with_context(|| format!("module {module} is not loaded"))?;
    Ok(handle.0 as *const u8)
}

unsafe fn headers(module: &str) -> Result<(*const u8, &'static IMAGE_NT_HEADERS)> {
    let base = module_base(module)?;
    let dos = &*(base as *const IMAGE_DOS_HEADER);
    if dos.e_magic != 0x5A4D {
        bail!("invalid DOS header");
    }
    let nt = &*((base.add(dos.e_lfanew as usize)) as *const IMAGE_NT_HEADERS);
    if nt.Signature != 0x0000_4550 {
        bail!("invalid PE header");
    }
    Ok((base, nt))
}

unsafe fn code_range(module: &str) -> Result<(*const u8, usize)> {
    let (base, nt) = headers(module)?;
    Ok((
        base.add(nt.OptionalHeader.BaseOfCode as usize),
        nt.OptionalHeader.SizeOfCode as usize,
    ))
}

unsafe fn section_range(module: &str, wanted: &str) -> Result<(*const u8, usize)> {
    let (base, nt) = headers(module)?;
    let section_ptr = (nt as *const IMAGE_NT_HEADERS as usize
        + std::mem::size_of::<IMAGE_NT_HEADERS>())
        as *const IMAGE_SECTION_HEADER;
    let sections = slice::from_raw_parts(section_ptr, nt.FileHeader.NumberOfSections as usize);
    for section in sections {
        let end = section
            .Name
            .iter()
            .position(|byte| *byte == 0)
            .unwrap_or(section.Name.len());
        let name = std::str::from_utf8(&section.Name[..end]).unwrap_or("");
        if name == wanted {
            let size = *section.Misc.VirtualSize() as usize;
            return Ok((base.add(section.VirtualAddress as usize), size));
        }
    }
    bail!("section {wanted} was not found")
}

unsafe fn unique_match(
    base: *const u8,
    size: usize,
    pattern: &str,
    label: &str,
) -> Result<*mut u8> {
    let needle = parse_pattern(pattern)?;
    if needle.is_empty() || size < needle.len() {
        bail!("invalid or oversized signature for {label}");
    }
    let haystack = slice::from_raw_parts(base, size);
    let mut first = None;
    let mut count = 0usize;
    for offset in 0..=haystack.len() - needle.len() {
        if needle
            .iter()
            .enumerate()
            .all(|(index, expected)| expected.map_or(true, |byte| haystack[offset + index] == byte))
        {
            count += 1;
            first.get_or_insert(offset);
            if count > 1 {
                break;
            }
        }
    }
    if count != 1 {
        bail!("signature gate failed in {label}: expected one match, found {count}");
    }
    Ok(base.add(first.unwrap()) as *mut u8)
}

fn parse_pattern(pattern: &str) -> Result<Vec<Option<u8>>> {
    pattern
        .split_whitespace()
        .map(|token| {
            if token == "?" || token == "??" {
                Ok(None)
            } else {
                u8::from_str_radix(token, 16)
                    .map(Some)
                    .with_context(|| format!("invalid signature byte {token}"))
            }
        })
        .collect()
}
