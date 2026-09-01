use anyhow::Result;

use crate::interceptor::Interceptor;

mod gacha_route;
pub(crate) mod http;
mod security;

pub use http::Http;
pub use gacha_route::GachaRoute;
pub use security::Security;

#[derive(Default)]
pub struct ModuleManager {
    modules: Vec<Box<dyn MhyModule>>,
}

unsafe impl Sync for ModuleManager {}
unsafe impl Send for ModuleManager {}

impl ModuleManager {
    pub unsafe fn enable(&mut self, module: impl MhyModule + 'static) -> Result<()> {
        let mut boxed_module = Box::new(module);
        boxed_module.init()?;
        self.modules.push(boxed_module);
        Ok(())
    }

    #[allow(dead_code)]
    pub unsafe fn disable(&mut self, module_type: ModuleType) {
        if let Some(index) = self
            .modules
            .iter()
            .position(|module| module.get_module_type() == module_type)
        {
            let mut module = self.modules.remove(index);
            let _ = module.as_mut().de_init();
        }
    }
}

#[derive(Copy, Clone, Debug, PartialEq, Eq)]
pub enum ModuleType {
    GachaRoute,
    Http,
    Security,
}

pub trait MhyModule {
    unsafe fn init(&mut self) -> Result<()>;
    unsafe fn de_init(&mut self) -> Result<()>;
    fn get_module_type(&self) -> ModuleType;
}

pub struct MhyContext<T> {
    pub assembly_name: &'static str,
    pub interceptor: Interceptor,
    _phantom: std::marker::PhantomData<T>,
}

impl<T> MhyContext<T> {
    pub const fn new(assembly_name: &'static str) -> Self {
        Self {
            assembly_name,
            interceptor: Interceptor::new(),
            _phantom: std::marker::PhantomData,
        }
    }
}
