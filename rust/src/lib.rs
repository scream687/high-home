//! High Home. The rules have no Android in them, so `cargo test` checks them on a computer.
pub mod fuel;
pub mod logic;
pub mod meaning;
pub mod orders;
mod tables;
pub mod weather;

#[cfg(target_os = "android")]
mod spike;
