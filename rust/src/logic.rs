//! The rules behind the home screen.
use sha2::{Digest, Sha256};
use std::io::{self, Read, Write};

// ---- Numbers, rounded as Java rounds them, so every figure on the screen stays the same ----

/// Halves go up, and what is not a number is 0.
pub fn round(v: f64) -> i64 {
    let down = v.floor();
    (if v - down >= 0.5 { down + 1.0 } else { down }) as i64
}

/// Java's `%.nf`: rounds the digits a person would read, so 12.25 is 12.3. Rust rounds the exact binary value instead.
pub fn fixed(v: f64, decimals: usize) -> String {
    if !v.is_finite() { return if v.is_nan() { "NaN".into() } else if v > 0.0 { "Infinity".into() } else { "-Infinity".into() }; }
    let shown = v.abs().to_string();
    let (whole, part) = shown.split_once('.').unwrap_or((&shown, ""));
    let mut digits: Vec<u8> = whole.bytes().chain(part.bytes().chain(std::iter::repeat(b'0')).take(decimals)).collect();
    if part.as_bytes().get(decimals).is_some_and(|d| *d >= b'5') {
        let nines = digits.iter().rev().take_while(|d| **d == b'9').count();
        let turn = digits.len() - nines;
        digits[turn..].fill(b'0');
        if turn == 0 { digits.insert(0, b'1'); } else { digits[turn - 1] += 1; }
    }
    let digits: String = digits.into_iter().map(char::from).collect();
    let (whole, part) = digits.split_at(digits.len() - decimals);
    format!("{}{whole}{}{part}", if v.is_sign_negative() { "-" } else { "" }, if decimals > 0 { "." } else { "" })
}

// ---- Air quality, on India's scale (CPCB breakpoints, 24 hour averages in µg/m³) ----
const PM25: [(f64, f64); 6] = [(30.0, 50.0), (60.0, 100.0), (90.0, 200.0), (120.0, 300.0), (250.0, 400.0), (380.0, 500.0)];
const PM10: [(f64, f64); 6] = [(50.0, 50.0), (100.0, 100.0), (250.0, 200.0), (350.0, 300.0), (430.0, 400.0), (510.0, 500.0)];
pub const AQI_TOP: [i32; 6] = [50, 100, 200, 300, 400, 500];
pub const AQI_WORD: [&str; 6] = ["good", "satisfactory", "moderate", "poor", "very poor", "severe"];
pub const AQI_COLOUR: [u32; 6] = [0xFF4FA84B, 0xFF9CC24A, 0xFFE8CF2E, 0xFFEE9330, 0xFFE2392F, 0xFFA01C4C];
/// The US scale, used outside India.
pub const US_TOP: [i32; 6] = [50, 100, 150, 200, 300, 500];
pub const US_WORD: [&str; 6] = ["good", "moderate", "poor", "unhealthy", "very bad", "hazardous"];

fn sub_index(v: f64, table: &[(f64, f64)]) -> f64 {
    let (mut lo, mut index) = (0.0, 0.0);
    for &(top, at_top) in table {
        if v <= top { return index + (v - lo) * (at_top - index) / (top - lo); }
        (lo, index) = (top, at_top);
    }
    500.0
}

/// None when not known: India's rule asks for at least 16 of the 24 hours.
fn average(hours: &[f64]) -> Option<f64> {
    let known: Vec<f64> = hours.iter().copied().filter(|h| *h >= 0.0).collect();
    (known.len() >= 16).then(|| known.iter().sum::<f64>() / known.len() as f64)
}

/// 0 means not known.
pub fn aqi(pm25: &[f64], pm10: &[f64]) -> i32 {
    let (a, b) = (average(pm25), average(pm10));
    if a.is_none() && b.is_none() { return 0; }
    let worst = a.map_or(0.0, |v| sub_index(v, &PM25)).max(b.map_or(0.0, |v| sub_index(v, &PM10)));
    round(worst).max(1) as i32
}

pub fn band(aqi: i32, top: &[i32]) -> usize { top.iter().position(|t| aqi <= *t).unwrap_or(top.len() - 1) }

// ---- Units ----
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum Units { #[default] Metric, Us, Uk }

impl Units {
    /// In the order they are saved in.
    pub const ALL: [Units; 3] = [Units::Metric, Units::Us, Units::Uk];

    pub fn of(country: &str) -> Units {
        match country { "US" | "LR" => Units::Us, "GB" => Units::Uk, _ => Units::Metric }
    }

    pub fn name(self) -> &'static str {
        match self { Units::Metric => "km, km/h, °C", Units::Us => "Miles, mph, °F", Units::Uk => "Miles, mph, °C" }
    }

    fn gallon(self) -> f64 { if self == Units::Us { 3.785411784 } else { 4.54609 } }
}

/// How figures are shown. CNG is sold by the kilogram everywhere, so with it only the distance follows the units.
#[derive(Clone, Copy, Debug, Default)]
pub struct Show { pub units: Units, pub h24: bool }

impl Show {
    fn metric(self) -> bool { self.units == Units::Metric }
    pub fn dist(self, km: f64) -> f64 { if self.metric() { km } else { km / 1.609344 } }
    pub fn dist_unit(self) -> &'static str { if self.metric() { "km" } else { "mi" } }
    pub fn speed_unit(self) -> &'static str { if self.metric() { "km/h" } else { "mph" } }
    pub fn deg(self, celsius: f64) -> String { format!("{}°", round(if self.units == Units::Us { celsius * 9.0 / 5.0 + 32.0 } else { celsius })) }
    pub fn volume(self, amount: f64, cng: bool) -> f64 { if cng || self.metric() { amount } else { amount / self.units.gallon() } }
    pub fn volume_unit(self, cng: bool) -> &'static str { if cng { "kg" } else if self.metric() { "L" } else { "gal" } }
    pub fn economy(self, kmpl: f64, cng: bool) -> f64 { if cng || self.metric() { self.dist(kmpl) } else { self.dist(kmpl) * self.units.gallon() } }
    pub fn economy_unit(self, cng: bool) -> &'static str {
        match (cng, self.metric()) { (true, true) => "km per kg", (true, false) => "miles per kg", (false, true) => "km per litre", (false, false) => "miles per gal" }
    }
    pub fn hour(self, h: i32) -> String {
        if self.h24 { return format!("{h:02}:00"); }
        format!("{} {}", if h % 12 == 0 { 12 } else { h % 12 }, if h < 12 { "AM" } else { "PM" })
    }
}

// ---- The layout: seven panels that fill any screen ----

/// Drawn for 1280x660 (or 912x1046 upright) and then enlarged or reduced as a whole to the largest size that fits.
/// Whatever is left over is shared between the panels, so there are no bars at the sides.
#[derive(Clone, Copy, Debug)]
pub struct Grid {
    /// Real pixels for each layout unit.
    pub scale: f32,
    /// The size of the display in layout units.
    pub w: i32,
    pub h: i32,
    /// x, y, width and height of an open page: all but the row of apps on the left, or all of an upright display.
    pub sheet: [i32; 4],
}

impl Grid {
    pub fn new(width: i32, height: i32) -> Grid {
        let (x, y) = (width as f32, height as f32);
        let (wide, up) = ((x / 1280.0).min(y / 660.0), (x / 912.0).min(y / 1046.0));
        let upright = up > wide;
        let scale = wide.max(up).max(0.1);
        let w = ((x / scale) as i32).max(if upright { 912 } else { 1280 });
        let h = ((y / scale) as i32).max(if upright { 1046 } else { 660 });
        Grid { scale, w, h, sheet: if upright { [12, 12, w - 24, h - 24] } else { [130, 12, w - 148, h - 24] } }
    }
}

// ---- Weather: an alert only when it matters, most dangerous first ----
#[derive(Clone, Debug, PartialEq)]
pub struct Sky {
    /// None when there is nothing to warn about.
    pub alert: Option<&'static str>,
    pub text: String,
    pub icon: &'static str,
}

fn snowy(code: i32) -> bool { matches!(code, 71..=77 | 85 | 86) }

impl Show {
    /// `rain` and `codes` are 15 minute steps: [0] is the 15 minutes up to now, [1] the next 15 minutes, up to [4].
    /// Visibility in metres, NaN when unknown.
    #[allow(clippy::too_many_arguments)]
    pub fn sky(self, temp: f64, code: i32, visibility: f64, gust: f64, day: bool, rain: &[f64], codes: &[i32]) -> Sky {
        let t = self.deg(temp);
        let cold = temp <= 1.0;
        let storm = if code >= 95 { Some(0) } else { codes.iter().take(5).position(|c| *c >= 95) };
        let wet = rain.iter().take(5).skip(1).position(|r| *r >= 0.2).map(|i| i + 1);
        let falling = rain.first().copied().unwrap_or(0.0);
        let raining = falling >= 0.1;
        let warn = |alert, text, icon| Sky { alert: Some(alert), text, icon };
        if visibility < 500.0 {
            let see = (round(visibility * if self.metric() { 1.0 } else { 1.0936 } / 10.0) * 10).max(10);
            return warn(if visibility < 200.0 { "Dense fog" } else { "Fog" }, format!("See {see} {}, {t}", if self.metric() { "m" } else { "yd" }), "fog");
        }
        if let Some(step) = storm { return warn(if step == 0 { "Storm now" } else { "Storm soon" }, format!("{}, {t}", when(step, "Drive slowly")), "storm"); }
        if matches!(code, 56 | 57 | 66 | 67) { return warn("Icy rain", format!("Slippery, {t}"), "snow"); }
        if snowy(code) { return warn("Snow", format!("Now, {t}"), "snow"); }
        if raining && cold { return warn("Icy roads", format!("Slippery, {t}"), "snow"); }
        if raining && falling >= 1.9 { return warn("Heavy rain", format!("Now, {t}"), "rain"); }
        if let (false, Some(step)) = (raining, wet) {
            return warn(if cold { "Snow soon" } else { "Rain soon" }, format!("{}, {t}", when(step, "")), if cold { "snow" } else { "rain" });
        }
        if gust >= 50.0 { return warn("Strong wind", format!("{} {}, {t}", round(self.dist(gust)), self.speed_unit()), "wind"); }
        if temp >= 42.0 { return warn("Very hot", format!("{t} outside"), "hot"); }
        Sky { alert: None, text: word(code).into(), icon: icon(code, day) }
    }
}

fn when(step: usize, now: &str) -> String {
    match step { 0 => now.into(), 1 => "In a few min".into(), _ => format!("In {} min", (step - 1) * 15) }
}

pub fn word(code: i32) -> &'static str {
    match code {
        ..=1 => "Clear", 2 => "Some cloud", 3 => "Cloudy", ..=48 => "Misty", ..=57 => "Drizzle",
        ..=67 => "Rain", ..=77 => "Snow", ..=82 => "Rain", ..=86 => "Snow", _ => "Storm",
    }
}

pub fn icon(code: i32, day: bool) -> &'static str {
    match code { ..=1 => if day { "sun" } else { "moon" }, ..=3 => "cloud", ..=48 => "fog", 95.. => "storm", c if snowy(c) => "snow", _ => "rain" }
}

/// Day or night, from the sun's height above the horizon.
pub fn is_day(now: i64, lat: f64, lon: f64) -> bool {
    let d = now as f64 / 86_400_000.0 - 10957.5; // Days since noon on 1 January 2000, UTC.
    let g = (357.529 + 0.98560028 * d).to_radians();
    let q = 280.459 + 0.98564736 * d;
    let l = (q + 1.915 * g.sin() + 0.020 * (2.0 * g).sin()).to_radians();
    let e = 23.439_f64.to_radians();
    let (ra, dec) = ((e.cos() * l.sin()).atan2(l.cos()), (e.sin() * l.sin()).asin());
    let hour = ((18.697374558 + 24.06570982441908 * d) % 24.0 * 15.0 + lon).to_radians() - ra;
    let la = lat.to_radians();
    (la.sin() * dec.sin() + la.cos() * dec.cos() * hour.cos()).asin().to_degrees() > -0.833
}

// ---- Kilometres driven, remembered with their time so fuel used since any refuel can be worked out ----
#[derive(Clone, Debug, Default)]
pub struct DriveLog {
    marks: Vec<(i64, f64)>,
    pub total: f64,
}

impl DriveLog {
    /// Keeps whatever was readable.
    pub fn parse(saved: &str) -> DriveLog {
        let mut log = DriveLog::default();
        for part in saved.split(';').filter(|p| !p.is_empty()) {
            let Some((time, at)) = part.split_once(':') else {
                let Ok(total) = part.parse() else { break };
                log.total = total;
                continue;
            };
            let (Ok(time), Ok(at)) = (time.parse(), at.parse()) else { break };
            log.mark(time, at);
        }
        if let Some(last) = log.marks.last() { log.total = log.total.max(last.1); }
        log
    }

    pub fn save(&self) -> String {
        self.marks.iter().fold(fixed(self.total, 3), |saved, (time, at)| saved + &format!(";{time}:{}", fixed(*at, 3)))
    }

    pub fn add(&mut self, time: i64, km: f64) {
        if self.marks.is_empty() { self.mark(time, self.total); }
        self.total += km;
        if self.marks.last().is_some_and(|m| self.total - m.1 >= 2.0) { self.mark(time, self.total); }
    }

    /// A new time earlier than the last one means the clock moved back; the kilometres still count.
    fn mark(&mut self, time: i64, at: f64) {
        let time = self.marks.last().map_or(time, |m| m.0.max(time));
        self.marks.push((time, at));
    }

    pub fn since(&self, as_of: i64) -> f64 {
        self.marks.iter().rev().find(|m| m.0 <= as_of).or(self.marks.first()).map_or(0.0, |m| self.total - m.1)
    }

    /// Forgets the detail from before the last refuel, which is never needed again.
    pub fn forget_before(&mut self, as_of: i64) {
        let old = self.marks.iter().skip(1).take_while(|m| m.0 <= as_of).count();
        self.marks.drain(..old.max(self.marks.len().saturating_sub(3000)));
    }

    pub fn len(&self) -> usize { self.marks.len() }
    pub fn is_empty(&self) -> bool { self.marks.is_empty() }
}

// ---- Driving, or parked ----
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum Mode { #[default] Ready, Drive, Parked }

#[derive(Clone, Debug, Default)]
pub struct Trip {
    pub mode: Mode,
    pub km: f64,
    started: i64,
    still: Option<i64>,
    parked: i64,
    last: i64,
    fast: u32,
}

impl Trip {
    /// Times are milliseconds since the display started. `kmh` is below 0 when there is no satellite signal. Returns true on a change.
    pub fn update(&mut self, now: i64, kmh: f64, add_km: f64) -> bool {
        let before = self.mode;
        self.last = now;
        self.fast = if kmh > 8.0 { self.fast + 1 } else { 0 };
        if self.fast >= 2 && self.mode != Mode::Drive {
            // A long red light or jam is still the same trip.
            if self.mode == Mode::Ready || now - self.parked > 10 * 60_000 { (self.km, self.started) = (0.0, now); }
            self.mode = Mode::Drive;
        }
        self.km += add_km;
        if self.mode == Mode::Drive {
            match self.still {
                _ if kmh >= 3.0 => self.still = None,
                None => self.still = Some(now),
                Some(since) if now - since >= if kmh < 0.0 { 120_000 } else { 60_000 } => (self.mode, self.parked) = (Mode::Parked, since),
                Some(_) => {}
            }
        }
        if self.mode != Mode::Drive { self.still = None; }
        self.mode != before
    }

    pub fn minutes(&self) -> i64 {
        let end = match self.mode { Mode::Ready => return 0, Mode::Drive => self.last, Mode::Parked => self.parked };
        round((end - self.started) as f64 / 60_000.0).max(1)
    }
}

/// Kilometres between two position reports. Ignores the small drift GPS shows while standing still. `speed` is in metres a second.
pub fn km_between(seconds: f64, metres: f64, speed: Option<f64>, accuracy: f64) -> f64 {
    if seconds <= 0.0 || seconds > 1800.0 { return 0.0; }
    if let (Some(speed), true) = (speed, seconds <= 5.0) { return if speed < 0.8 { 0.0 } else { speed * seconds / 1000.0 }; }
    // After a gap such as an underpass, use the straight line, if it is believable.
    if accuracy < 50.0 && metres > 50.0 && metres / seconds < 45.0 { metres / 1000.0 } else { 0.0 }
}

// ---- Downloads ----
/// Copies a file and fails unless it is exactly the one expected: its size, and its sum if there is one. Reports the percentage done.
pub fn copy_exactly(from: &mut impl Read, to: &mut impl Write, size: usize, sha256: Option<&str>, mut percent: impl FnMut(i32)) -> io::Result<()> {
    let (mut sum, mut block, mut all, mut last) = (Sha256::new(), vec![0; 65536], 0, 0);
    loop {
        let n = from.read(&mut block)?;
        all += n;
        if n == 0 || all > size { break; }
        sum.update(&block[..n]);
        to.write_all(&block[..n])?;
        let now = (all as u64 * 100 / size as u64) as i32;
        if now != last { last = now; percent(now); }
    }
    let same = || sha256.is_none_or(|want| sum.finalize().iter().map(|b| format!("{b:02x}")).collect::<String>() == want);
    if all == size && same() { Ok(()) } else { Err(io::Error::new(io::ErrorKind::InvalidData, "Not the expected file")) }
}

/// "1.2.3" from an address that ends in /releases/tag/v1.2.3
pub fn release(address: &str) -> Option<&str> {
    let version = address.rsplit('/').next()?.strip_prefix('v')?;
    let number = |part: &str| (1..=6).contains(&part.len()) && part.bytes().all(|b| b.is_ascii_digit());
    (address.contains("/releases/tag/") && version.split('.').count() <= 4 && version.split('.').all(number)).then_some(version)
}

/// Whether version a comes after version b, number by number: 1.10 is after 1.9, and 1.1 is the same as 1.1.0.
pub fn newer(a: &str, b: &str) -> bool {
    let numbers = |v: &str| {
        let mut n: Vec<u32> = v.split('.').map(|p| p.parse().unwrap_or(0)).collect();
        while n.last() == Some(&0) { n.pop(); }
        n
    };
    numbers(a) > numbers(b)
}

// ---- Fuel meter ----
pub const DOTS: i32 = 84;

/// Lit columns of dots for one of the five rows, giving the slanted edge of the design.
pub fn lit(share: f64, row: i32) -> i32 {
    let steps = round(share.clamp(0.0, 1.0) * f64::from(DOTS)) as i32;
    if steps == 0 { return 0; }
    let lean = round(f64::from(4 - row * 2) * (f64::from(DOTS - steps) / 8.0).min(1.0)) as i32;
    (steps + lean).clamp(1, DOTS)
}

// ---- Startup voice ----
/// Plays unless the car was off for under ten minutes. An unset clock says nothing about the gap, so it plays.
pub fn welcome(now: i64, last_alive: i64) -> bool { last_alive == 0 || now < last_alive || now - last_alive >= 10 * 60_000 }

// ---- Words ----
/// Both times already shifted to local time, so "yesterday" changes at midnight here.
pub fn ago(now: i64, then: i64) -> String {
    match now.div_euclid(86_400_000) - then.div_euclid(86_400_000) { ..0 => String::new(), 0 => "today".into(), 1 => "yesterday".into(), days => format!("{days} days ago") }
}

pub fn expiry(days: i64) -> String {
    match days { -1 => "Expired 1 day ago".into(), ..0 => format!("Expired {} days ago", -days), 0 => "Expires today".into(), 1 => "Expires tomorrow".into(), _ => format!("Expires in {days} days") }
}

pub fn timer(ms: i64) -> String {
    let s = (ms / 1000).max(0);
    if s >= 3600 { format!("{}:{:02}:{:02}", s / 3600, s / 60 % 60, s % 60) } else { format!("{}:{:02}", s / 60, s % 60) }
}

/// Whole amounts. Lakh and crore grouping for rupees, thousands for the rest.
pub fn money(sign: &str, v: f64) -> String {
    let step = if sign == "₹" { 2 } else { 3 };
    let digits = round(v.abs()).to_string();
    let mut rest = digits.len().saturating_sub(3);
    let mut out = digits[rest..].to_string();
    while rest > 0 {
        let start = rest.saturating_sub(step);
        out = format!("{},{out}", &digits[start..rest]);
        rest = start;
    }
    format!("{}{sign}{out}", if v <= -0.5 { "-" } else { "" })
}
