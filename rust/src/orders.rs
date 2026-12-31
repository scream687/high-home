//! What the driver can say, and what each sentence means. Plain rules, so the same words always do the same thing.
use crate::meaning::{self, plain, units16};
pub use crate::tables::COMMON;
use crate::tables::SAY;
use std::fmt;

/// What to do, and for "open" and "go" with what.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Order { pub what: &'static str, pub with: String }

impl Order {
    pub fn just(what: &'static str) -> Order { Order { what, with: String::new() } }
    pub fn with(what: &'static str, with: impl Into<String>) -> Order { Order { what, with: with.into() } }
    pub fn unknown() -> Order { Order::just("unknown") }
}

impl fmt::Display for Order {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        if self.with.is_empty() { f.write_str(self.what) } else { write!(f, "{}:{}", self.what, self.with) }
    }
}

const OPEN: [&str; 3] = ["open", "launch", "start"];

pub fn read(heard: &str, apps: &[impl AsRef<str>]) -> Order {
    if meaning::refused(heard) { return Order::unknown(); }
    let h = format!(" {} ", plain(heard));
    for app in apps {
        let name = plain(app.as_ref());
        if !name.is_empty() && OPEN.iter().any(|o| h.contains(&format!(" {o} {name} "))) { return Order::with("open", app.as_ref()); }
    }
    let place = |what: &str| what == "home" || what == "work";
    for (what, say) in SAY.iter().filter(|(what, _)| place(what)) {
        if say.iter().any(|s| h.ends_with(&format!(" {s} "))) { return Order::just(what); }
    }
    for (what, say) in SAY.iter().filter(|(what, _)| !place(what)) {
        // One word alone means little in a long sentence.
        if say.iter().any(|s| h.contains(&format!(" {s} ")) && (s.contains(' ') || units16(&h) < s.len() + 8)) { return Order::just(what); }
    }
    meaning::read(heard, apps)
}
