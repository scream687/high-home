//! What FuelLog says about the car, as it was saved.
use std::collections::HashMap;
use tinyjson::JsonValue;

#[derive(Clone, Debug, Default)]
pub struct Fuel(HashMap<String, JsonValue>);

impl Fuel {
    /// Empty when it can't be read.
    pub fn parse(saved: &str) -> Fuel { Fuel(saved.parse::<JsonValue>().ok().and_then(|v| v.try_into().ok()).unwrap_or_default()) }

    pub fn has(&self, k: &str) -> bool { self.0.contains_key(k) }
    /// NaN when missing.
    pub fn num(&self, k: &str) -> f64 { self.0.get(k).and_then(number).unwrap_or(f64::NAN) }
    pub fn time(&self, k: &str) -> i64 { self.num(k) as i64 }
    pub fn text(&self, k: &str) -> &str { self.0.get(k).and_then(|v| v.get::<String>()).map_or("", String::as_str) }
    pub fn kmpl(&self) -> f64 { if self.has("kmpl") { self.num("kmpl") } else { 0.0 } }
    pub fn tank(&self) -> f64 {
        let known = self.num("tank_litres");
        if known > 0.0 { known } else if self.cng() { 9.0 } else { 40.0 }
    }
    /// The figures are about CNG, so every "litre" is a kilogram. A Fuel Log from before 1.3 doesn't say.
    pub fn cng(&self) -> bool { self.text("fuel_unit") == "kg" }

    /// Litres (kg of CNG) now: what FuelLog knew, less what the car has used since. None when nothing is logged yet.
    pub fn litres(&self, km_since: f64) -> Option<f64> {
        let used = if self.kmpl() > 0.0 { km_since / self.kmpl() } else { 0.0 };
        self.has("litres_left").then(|| (self.num("litres_left") - used).max(0.0))
    }
}

/// A number, or a number written as text, as Android's own reader takes them.
pub(crate) fn number(v: &JsonValue) -> Option<f64> {
    match v { JsonValue::Number(n) => Some(*n), JsonValue::String(s) => s.trim().parse().ok(), _ => None }
}
