use std::cell::Cell;
use std::mem::size_of;
use std::sync::atomic::{AtomicUsize, Ordering};

use anyhow::{bail, Context, Result};
use ilhook::x64::Registers;
use winapi::um::memoryapi::VirtualQuery;
use winapi::um::winnt::{MEMORY_BASIC_INFORMATION, MEM_COMMIT, PAGE_GUARD, PAGE_NOACCESS};

use super::{MhyContext, MhyModule, ModuleType};
use crate::util;

pub struct GachaRoute;

const WRAPPER_RVA: usize = 0x651_9570;
const REQUEST_BLOCK_RVA: usize = 0xB6F_8455;
const REQUEST_TYPE_HOOK_RVA: usize = 0xB6F_845C;
const REQUEST_METHOD_HOOK_RVA: usize = 0xB6F_8471;
const SHOP_GACHA_CALLER_RVA: usize = 0x84BD_E50;
const GACHA_TAB_ROUTE_CALLBACK_RVA: usize = 0x7C04_420;
const GACHA_PRIMARY_CALLBACK_RETURN_RVA: usize = 0x8592_F06;
const GACHA_TAB_SHOP_OVERLAY_RETURN_RVA: usize = 0x8592_F34;
const GACHA_TYPE_HOOK_RVA: usize = 0x9C45_E7B;
const GACHA_METHOD_HOOK_RVA: usize = 0x9C45_E8A;
const GACHA_EXCHANGE_STACK_RVAS: [usize; 2] = [0x7C00_468, 0x7C00_400];
const METADATA_INITIALIZER_RVA: usize = 0x54_F660;
const SOURCE_TYPE_SLOT_RVA: usize = 0x3C37_DE8;
const SOURCE_METHOD_SLOT_RVA: usize = 0x3C37_DF0;
const GACHA_TYPE_SLOT_RVA: usize = 0x3C37_FF8;
const GACHA_METHOD_SLOT_RVA: usize = 0x3C38_000;
const SOURCE_METADATA_TOKEN: u32 = 0x898A;
const GACHA_METADATA_TOKEN: u32 = 0x899B;

const WRAPPER_SIGNATURE: &[u8] = &[
    0x41, 0x56, 0x56, 0x57, 0x53, 0x48, 0x83, 0xEC, 0x28, 0x49, 0x89, 0xCE, 0x48, 0x8B, 0x05,
];
const REQUEST_BLOCK_SIGNATURE: &[u8] = &[
    0x48, 0x8B, 0x0D, 0x8C, 0xF9, 0x53, 0xF8, 0xE8, 0x7F, 0x57, 0x3E, 0xFA, 0x4C, 0x8B, 0x0D, 0x88,
    0xF9, 0x53, 0xF8, 0x48, 0x89, 0xF9, 0x48, 0x89, 0xC2, 0x45, 0x31, 0xC0, 0xE8, 0x1A, 0xE8, 0x6E,
    0xFA,
];
const SHOP_GACHA_CALLER_SIGNATURE: &[u8] = &[
    0x56, 0x57, 0x53, 0x48, 0x83, 0xEC, 0x30, 0x48, 0x89, 0xCE, 0x80, 0x3D, 0xE1, 0xF3, 0x66,
    0xFB, 0x00, 0x0F, 0x85, 0x2F, 0x01, 0x00, 0x00,
];
const GACHA_TAB_ROUTE_CALLBACK_SIGNATURE: &[u8] = &[
    0x56, 0x53, 0x48, 0x83, 0xEC, 0x28, 0x89, 0xD3, 0x48, 0x89, 0xCE, 0x80, 0x3D, 0x5B, 0x7C,
    0xF2, 0xFB, 0x00, 0x75, 0x26,
];
const GACHA_TYPE_HOOK_SIGNATURE: &[u8] = &[
    0xE8, 0x60, 0x7D, 0xE9, 0xFB, 0x4C, 0x8B, 0x0D, 0x79, 0x21, 0xFF, 0xF9,
];
const GACHA_METHOD_HOOK_SIGNATURE: &[u8] = &[
    0x48, 0x89, 0xC2, 0x45, 0x31, 0xC0, 0x48, 0x83, 0xC4, 0x30, 0x5B, 0x5D, 0x5F, 0x5E,
];

#[derive(Clone, Copy, PartialEq, Eq)]
enum RouteState {
    Idle,
    ShopToGachaArmed,
    ShopToGachaTypeChanged,
    GachaToShopArmed,
    GachaToShopTypeChanged,
}

std::thread_local! {
    static ROUTE_STATE: Cell<RouteState> = const { Cell::new(RouteState::Idle) };
}

static MODULE_BASE: AtomicUsize = AtomicUsize::new(0);
static LAST_GACHA_PRIMARY_OWNER: AtomicUsize = AtomicUsize::new(0);

impl MhyModule for MhyContext<GachaRoute> {
    unsafe fn init(&mut self) -> Result<()> {
        let base = util::module_base(self.assembly_name)? as usize;
        verify_signature(base + WRAPPER_RVA, WRAPPER_SIGNATURE)
            .context("Gacha wrapper signature mismatch")?;
        verify_signature(base + REQUEST_BLOCK_RVA, REQUEST_BLOCK_SIGNATURE)
            .context("Gacha request block signature mismatch")?;
        verify_signature(base + SHOP_GACHA_CALLER_RVA, SHOP_GACHA_CALLER_SIGNATURE)
            .context("Shop gacha caller signature mismatch")?;
        verify_signature(
            base + GACHA_TAB_ROUTE_CALLBACK_RVA,
            GACHA_TAB_ROUTE_CALLBACK_SIGNATURE,
        )
        .context("Gacha tab route callback signature mismatch")?;
        verify_signature(base + GACHA_TYPE_HOOK_RVA, GACHA_TYPE_HOOK_SIGNATURE)
            .context("Gacha type hook signature mismatch")?;
        verify_signature(base + GACHA_METHOD_HOOK_RVA, GACHA_METHOD_HOOK_SIGNATURE)
            .context("Gacha method hook signature mismatch")?;

        for slot in [
            SOURCE_TYPE_SLOT_RVA,
            SOURCE_METHOD_SLOT_RVA,
            GACHA_TYPE_SLOT_RVA,
            GACHA_METHOD_SLOT_RVA,
        ] {
            if !is_readable(base + slot, size_of::<usize>()) {
                bail!("Gacha request slot 0x{:X} is not readable", base + slot);
            }
        }

        // Both request metadata records are lazy in 4.8. Either swapped entry can
        // run before the other request builder has initialized its type and method.
        let initialize_metadata: unsafe extern "win64" fn(u32) =
            std::mem::transmute(base + METADATA_INITIALIZER_RVA);
        initialize_metadata(SOURCE_METADATA_TOKEN);
        initialize_metadata(GACHA_METADATA_TOKEN);
        if read_slot(base, SOURCE_TYPE_SLOT_RVA).is_none()
            || read_slot(base, SOURCE_METHOD_SLOT_RVA).is_none()
            || read_slot(base, GACHA_TYPE_SLOT_RVA).is_none()
            || read_slot(base, GACHA_METHOD_SLOT_RVA).is_none()
        {
            bail!("Shop/gacha request metadata initialization failed");
        }

        MODULE_BASE.store(base, Ordering::Release);
        LAST_GACHA_PRIMARY_OWNER.store(0, Ordering::Release);

        // ilhook writes a 14-byte jump. Both request builders keep the type and
        // MethodInfo rewrites on separate instruction boundaries so their trampolines
        // cannot overlap.
        // Install downstream consumers before either route arm hook.
        self.interceptor.attach(
            base + GACHA_METHOD_HOOK_RVA,
            patch_gacha_request_method_to_shop,
        )?;
        self.interceptor.attach(
            base + GACHA_TYPE_HOOK_RVA,
            patch_gacha_request_type_to_shop,
        )?;
        self.interceptor
            .attach(
                base + REQUEST_METHOD_HOOK_RVA,
                patch_shop_request_method_to_gacha,
            )?;
        self.interceptor
            .attach(
                base + REQUEST_TYPE_HOOK_RVA,
                patch_shop_request_type_to_gacha,
            )?;
        self.interceptor
            .attach(base + SHOP_GACHA_CALLER_RVA, arm_gacha_to_shop)?;
        self.interceptor.attach(
            base + GACHA_TAB_ROUTE_CALLBACK_RVA,
            correct_gacha_tab_route,
        )?;
        self.interceptor
            .attach(base + WRAPPER_RVA, arm_shop_to_gacha)?;
        Ok(())
    }

    unsafe fn de_init(&mut self) -> Result<()> {
        LAST_GACHA_PRIMARY_OWNER.store(0, Ordering::Release);
        MODULE_BASE.store(0, Ordering::Release);
        self.interceptor.hooks.clear();
        Ok(())
    }

    fn get_module_type(&self) -> ModuleType {
        ModuleType::GachaRoute
    }
}

unsafe extern "win64" fn arm_shop_to_gacha(registers: *mut Registers, _: usize) {
    let self_pointer = (*registers).rcx as usize;
    let matched =
        read_u32(self_pointer, 0x38) == Some(18) && read_u32(self_pointer, 0x44) == Some(0x424);
    #[cfg(feature = "diagnostics")]
    {
        let return_address = read_usize((*registers).rsp as usize).unwrap_or(0);
        let base = MODULE_BASE.load(Ordering::Acquire);
        crate::logging::log(format!(
            "GachaRoute shop request: matched={matched}, return_rva=0x{:X}, self=0x{self_pointer:X}, rdx=0x{:X}, r8=0x{:X}, r9=0x{:X}",
            return_address.saturating_sub(base),
            (*registers).rdx,
            (*registers).r8,
            (*registers).r9
        ));
    }
    if matched {
        LAST_GACHA_PRIMARY_OWNER.store(0, Ordering::Release);
        let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::ShopToGachaArmed));
    }
}

unsafe extern "win64" fn arm_gacha_to_shop(_: *mut Registers, _: usize) {
    LAST_GACHA_PRIMARY_OWNER.store(0, Ordering::Release);
    let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::GachaToShopArmed));
}

unsafe extern "win64" fn correct_gacha_tab_route(registers: *mut Registers, _: usize) {
    let base = MODULE_BASE.load(Ordering::Acquire);
    let return_address = read_usize((*registers).rsp as usize).unwrap_or(0);
    let owner = (*registers).rcx as usize;
    let route_flag = (*registers).rdx;

    if is_gacha_primary_callback(base, return_address, route_flag) {
        LAST_GACHA_PRIMARY_OWNER.store(owner, Ordering::Release);
        #[cfg(feature = "diagnostics")]
        crate::logging::log(format!(
            "GachaRoute recorded primary callback: owner=0x{owner:X}, return_rva=0x{:X}",
            return_address.saturating_sub(base)
        ));
        return;
    }

    let primary_owner = LAST_GACHA_PRIMARY_OWNER.load(Ordering::Acquire);
    if !is_repeated_gacha_secondary(
        base,
        return_address,
        route_flag,
        owner,
        primary_owner,
    ) {
        if is_gacha_secondary_callback(base, return_address, route_flag) {
            LAST_GACHA_PRIMARY_OWNER.store(0, Ordering::Release);
        }
        return;
    }

    if LAST_GACHA_PRIMARY_OWNER
        .compare_exchange(owner, 0, Ordering::AcqRel, Ordering::Acquire)
        .is_err()
    {
        return;
    }

    // A secondary callback for the same owner immediately after native wish
    // initialization is the duplicated banner-tab route. Keeping flag 0 would
    // open ShopMall above the initialized wish page. Dust exchange has no such
    // primary marker and must keep flag 0 so its shop remains above the wish UI.
    (*registers).rdx = 1;
    #[cfg(feature = "diagnostics")]
    crate::logging::log(format!(
        "GachaRoute corrected repeated tab callback: owner=0x{owner:X}, return_rva=0x{:X}",
        return_address.saturating_sub(base)
    ));
}

fn is_gacha_primary_callback(base: usize, return_address: usize, route_flag: u64) -> bool {
    route_flag == 1
        && base
            .checked_add(GACHA_PRIMARY_CALLBACK_RETURN_RVA)
            .is_some_and(|expected| return_address == expected)
}

fn is_gacha_secondary_callback(base: usize, return_address: usize, route_flag: u64) -> bool {
    route_flag == 0
        && base
            .checked_add(GACHA_TAB_SHOP_OVERLAY_RETURN_RVA)
            .is_some_and(|expected| return_address == expected)
}

fn is_repeated_gacha_secondary(
    base: usize,
    return_address: usize,
    route_flag: u64,
    owner: usize,
    primary_owner: usize,
) -> bool {
    owner != 0
        && owner == primary_owner
        && is_gacha_secondary_callback(base, return_address, route_flag)
}

unsafe extern "win64" fn patch_shop_request_type_to_gacha(
    registers: *mut Registers,
    _: usize,
) {
    let armed = ROUTE_STATE
        .try_with(|state| state.get() == RouteState::ShopToGachaArmed)
        .unwrap_or(false);
    if !armed {
        return;
    }

    let base = MODULE_BASE.load(Ordering::Acquire);
    let (Some(source), Some(target)) = (
        read_slot(base, SOURCE_TYPE_SLOT_RVA),
        read_slot(base, GACHA_TYPE_SLOT_RVA),
    ) else {
        let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::Idle));
        return;
    };
    if (*registers).rcx as usize != source {
        let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::Idle));
        return;
    }

    if ROUTE_STATE
        .try_with(|state| state.set(RouteState::ShopToGachaTypeChanged))
        .is_err()
    {
        return;
    }
    (*registers).rcx = target as u64;
}

unsafe extern "win64" fn patch_shop_request_method_to_gacha(
    registers: *mut Registers,
    _: usize,
) {
    let type_changed = ROUTE_STATE
        .try_with(|state| state.get() == RouteState::ShopToGachaTypeChanged)
        .unwrap_or(false);
    if !type_changed {
        return;
    }

    let base = MODULE_BASE.load(Ordering::Acquire);
    let (Some(source), Some(target)) = (
        read_slot(base, SOURCE_METHOD_SLOT_RVA),
        read_slot(base, GACHA_METHOD_SLOT_RVA),
    ) else {
        let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::Idle));
        return;
    };
    if (*registers).r9 as usize == source {
        (*registers).r9 = target as u64;
    }
    let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::Idle));
}

unsafe extern "win64" fn patch_gacha_request_type_to_shop(
    registers: *mut Registers,
    _: usize,
) {
    let armed = ROUTE_STATE
        .try_with(|state| state.get() == RouteState::GachaToShopArmed)
        .unwrap_or(false);
    let base = MODULE_BASE.load(Ordering::Acquire);
    let exchange_route = !armed
        && GACHA_EXCHANGE_STACK_RVAS
            .iter()
            .all(|rva| stack_contains((*registers).rsp as usize, base + rva));
    #[cfg(feature = "diagnostics")]
    {
        let stack = (0..24)
            .filter_map(|index| {
                read_usize((*registers).rsp as usize + index * size_of::<usize>())
                    .map(|value| (index, value))
            })
            .filter_map(|(index, value)| {
                let rva = value.checked_sub(base)?;
                (rva < 0x2000_0000).then_some(format!("{index}:0x{rva:X}"))
            })
            .collect::<Vec<_>>()
            .join(",");
        crate::logging::log(format!(
            "GachaRoute gacha builder: armed={armed}, exchange_route={exchange_route}, rcx=0x{:X}, rsp=0x{:X}, stack_rvas=[{stack}]",
            (*registers).rcx,
            (*registers).rsp
        ));
    }
    if !armed && !exchange_route {
        return;
    }
    LAST_GACHA_PRIMARY_OWNER.store(0, Ordering::Release);

    let (Some(source), Some(target)) = (
        read_slot(base, GACHA_TYPE_SLOT_RVA),
        read_slot(base, SOURCE_TYPE_SLOT_RVA),
    ) else {
        let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::Idle));
        return;
    };
    if (*registers).rcx as usize != source {
        let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::Idle));
        return;
    }

    if ROUTE_STATE
        .try_with(|state| state.set(RouteState::GachaToShopTypeChanged))
        .is_err()
    {
        return;
    }
    (*registers).rcx = target as u64;
}

unsafe extern "win64" fn patch_gacha_request_method_to_shop(
    registers: *mut Registers,
    _: usize,
) {
    let type_changed = ROUTE_STATE
        .try_with(|state| state.get() == RouteState::GachaToShopTypeChanged)
        .unwrap_or(false);
    if !type_changed {
        return;
    }

    let base = MODULE_BASE.load(Ordering::Acquire);
    let (Some(source), Some(target)) = (
        read_slot(base, GACHA_METHOD_SLOT_RVA),
        read_slot(base, SOURCE_METHOD_SLOT_RVA),
    ) else {
        let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::Idle));
        return;
    };
    if (*registers).r9 as usize == source {
        (*registers).r9 = target as u64;
    }
    let _ = ROUTE_STATE.try_with(|state| state.set(RouteState::Idle));
}

unsafe fn verify_signature(address: usize, expected: &[u8]) -> Result<()> {
    if !is_readable(address, expected.len()) {
        bail!("signature address 0x{address:X} is not readable");
    }
    let actual = std::slice::from_raw_parts(address as *const u8, expected.len());
    if actual != expected {
        bail!("signature bytes differ at 0x{address:X}");
    }
    Ok(())
}

unsafe fn read_slot(base: usize, rva: usize) -> Option<usize> {
    if base == 0 {
        return None;
    }
    let slot = base.checked_add(rva)?;
    if !is_readable(slot, size_of::<usize>()) {
        return None;
    }
    let value = (slot as *const usize).read_unaligned();
    (value >= 0x1_0000 && is_readable(value, 1)).then_some(value)
}

unsafe fn read_u32(object: usize, offset: usize) -> Option<u32> {
    if object < 0x1_0000 {
        return None;
    }
    let address = object.checked_add(offset)?;
    if !is_readable(address, size_of::<u32>()) {
        return None;
    }
    Some((address as *const u32).read_unaligned())
}

unsafe fn read_usize(address: usize) -> Option<usize> {
    if address < 0x1_0000 || !is_readable(address, size_of::<usize>()) {
        return None;
    }
    Some((address as *const usize).read_unaligned())
}

unsafe fn stack_contains(stack_pointer: usize, expected: usize) -> bool {
    (0..24).any(|index| {
        read_usize(stack_pointer + index * size_of::<usize>()) == Some(expected)
    })
}

unsafe fn is_readable(address: usize, length: usize) -> bool {
    let mut info: MEMORY_BASIC_INFORMATION = std::mem::zeroed();
    if VirtualQuery(
        address as *const winapi::ctypes::c_void,
        &mut info,
        size_of::<MEMORY_BASIC_INFORMATION>(),
    ) == 0
    {
        return false;
    }

    let region_start = info.BaseAddress as usize;
    let Some(region_end) = region_start.checked_add(info.RegionSize) else {
        return false;
    };
    let Some(request_end) = address.checked_add(length) else {
        return false;
    };

    info.State == MEM_COMMIT
        && info.Protect & (PAGE_GUARD | PAGE_NOACCESS) == 0
        && address >= region_start
        && request_end <= region_end
}

#[cfg(test)]
mod tests {
    use super::{
        is_gacha_primary_callback, is_repeated_gacha_secondary,
        GACHA_PRIMARY_CALLBACK_RETURN_RVA, GACHA_TAB_SHOP_OVERLAY_RETURN_RVA,
    };

    #[test]
    fn corrects_only_the_secondary_callback_for_the_recorded_owner() {
        let base = 0x1000_0000;
        let primary_return = base + GACHA_PRIMARY_CALLBACK_RETURN_RVA;
        let tab_return = base + GACHA_TAB_SHOP_OVERLAY_RETURN_RVA;
        let owner = 0x7000_1234_0000;

        assert!(is_gacha_primary_callback(base, primary_return, 1));
        assert!(!is_gacha_primary_callback(base, primary_return, 0));
        assert!(is_repeated_gacha_secondary(
            base, tab_return, 0, owner, owner
        ));
        assert!(!is_repeated_gacha_secondary(
            base, tab_return, 0, owner, 0
        ));
        assert!(!is_repeated_gacha_secondary(
            base,
            tab_return,
            0,
            owner,
            owner + 1
        ));
        assert!(!is_repeated_gacha_secondary(
            base, tab_return, 1, owner, owner
        ));
        assert!(!is_repeated_gacha_secondary(
            base,
            tab_return - 1,
            0,
            owner,
            owner
        ));
    }
}
