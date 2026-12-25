//! Lo justo de libmpv, cargada al arrancar (libmpv.so.2 / libmpv-2.dll).

use libloading::Library;
use std::ffi::{CStr, CString, c_char, c_int, c_void};

type Handle = *mut c_void;

pub struct Mpv {
    handle: Handle,
    command: unsafe extern "C" fn(Handle, *const *const c_char) -> c_int,
    set_property: unsafe extern "C" fn(Handle, *const c_char, *const c_char) -> c_int,
    get_property: unsafe extern "C" fn(Handle, *const c_char) -> *mut c_char,
    free: unsafe extern "C" fn(*mut c_void),
    wait_event: unsafe extern "C" fn(Handle, f64) -> *const c_int,
    destroy: unsafe extern "C" fn(Handle),
    // Los punteros de arriba viven mientras la biblioteca siga cargada.
    _lib: Library,
}

impl Mpv {
    pub fn new() -> Option<Self> {
        let names: &[&str] = if cfg!(windows) { &["libmpv-2.dll", "mpv-2.dll"] } else { &["libmpv.so.2"] };
        // SAFETY: se carga libmpv y las firmas son las de mpv/client.h (API 2.x).
        unsafe {
            let lib = names.iter().find_map(|n| Library::new(*n).ok())?;
            let create: unsafe extern "C" fn() -> Handle = *lib.get(b"mpv_create\0").ok()?;
            let initialize: unsafe extern "C" fn(Handle) -> c_int = *lib.get(b"mpv_initialize\0").ok()?;
            let set_option: unsafe extern "C" fn(Handle, *const c_char, *const c_char) -> c_int =
                *lib.get(b"mpv_set_option_string\0").ok()?;
            let command = *lib.get(b"mpv_command\0").ok()?;
            let set_property = *lib.get(b"mpv_set_property_string\0").ok()?;
            let get_property = *lib.get(b"mpv_get_property_string\0").ok()?;
            let free = *lib.get(b"mpv_free\0").ok()?;
            let wait_event = *lib.get(b"mpv_wait_event\0").ok()?;
            let destroy: unsafe extern "C" fn(Handle) = *lib.get(b"mpv_terminate_destroy\0").ok()?;

            // mpv no arranca si los decimales no van con punto.
            libc::setlocale(libc::LC_NUMERIC, c"C".as_ptr());
            let handle = create();
            if handle.is_null() {
                return None;
            }
            let ao = std::env::var("SKALD_AO").ok();
            let mut options = vec![
                ("config", "no"),
                ("terminal", "no"),
                ("load-scripts", "no"),
                ("ytdl", "no"),
                ("vid", "no"),
                ("audio-display", "no"),
                ("idle", "yes"),
                ("gapless-audio", "yes"),
                ("prefetch-playlist", "yes"),
                ("audio-client-name", "Skald"),
            ];
            if let Some(ao) = &ao {
                options.push(("ao", ao));
            }
            for (name, value) in options {
                let (name, value) = (CString::new(name).ok()?, CString::new(value).ok()?);
                set_option(handle, name.as_ptr(), value.as_ptr());
            }
            if initialize(handle) < 0 {
                destroy(handle);
                return None;
            }
            Some(Mpv { handle, command, set_property, get_property, free, wait_event, destroy, _lib: lib })
        }
    }

    pub fn command(&self, args: &[&str]) {
        let owned: Vec<CString> = args.iter().filter_map(|a| CString::new(*a).ok()).collect();
        let mut pointers: Vec<*const c_char> = owned.iter().map(|a| a.as_ptr()).collect();
        pointers.push(std::ptr::null());
        // SAFETY: lista terminada en nulo de cadenas vivas durante la llamada.
        unsafe { (self.command)(self.handle, pointers.as_ptr()) };
    }

    pub fn set(&self, name: &str, value: &str) {
        let (Ok(name), Ok(value)) = (CString::new(name), CString::new(value)) else {
            return;
        };
        // SAFETY: cadenas válidas y handle inicializado.
        unsafe { (self.set_property)(self.handle, name.as_ptr(), value.as_ptr()) };
    }

    pub fn get(&self, name: &str) -> Option<String> {
        let name = CString::new(name).ok()?;
        // SAFETY: mpv devuelve una cadena propia o nulo; se libera con mpv_free.
        unsafe {
            let value = (self.get_property)(self.handle, name.as_ptr());
            if value.is_null() {
                return None;
            }
            let text = CStr::from_ptr(value).to_string_lossy().into_owned();
            (self.free)(value.cast());
            Some(text)
        }
    }

    pub fn number(&self, name: &str) -> Option<f64> {
        self.get(name)?.parse().ok()
    }

    /// Vacía la cola de eventos: el estado se consulta por propiedades.
    pub fn drain(&self) {
        // SAFETY: con espera 0 devuelve siempre un evento; su primer campo es el id (0 = ninguno).
        unsafe { while *(self.wait_event)(self.handle, 0.0) != 0 {} }
    }
}

impl Drop for Mpv {
    fn drop(&mut self) {
        // SAFETY: handle creado en new() y no usado después.
        unsafe { (self.destroy)(self.handle) };
    }
}
