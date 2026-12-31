//! Answers each question the way the Rust version does. See test/compare/Answers.java.
use carhome::{logic::*, meaning, orders, weather};
use std::fmt::Write;

const APPS: [&str; 21] = ["Music", "Radio", "Videos", "Phone", "Maps", "YouTube", "Spotify", "WhatsApp", "Camera", "Gallery", "Chrome", "NewPipe", "Metrolist", "Auxio", "LocalSend", "Calculator", "DiPlay", "Settings", "Café Ñandú", "क्रिकेट", "日本"];
const FEW: [&str; 3] = ["Maps", "Videos", "Phone"];

fn d(s: &str) -> f64 { s.parse().unwrap() }
fn ds(s: &str) -> Vec<f64> { s.split(',').map(d).collect() }
fn sky(s: &Sky) -> String { format!("{}/{}/{}", s.alert.unwrap_or("null"), s.text, s.icon) }
/// 12 significant figures: the last bit of a sum may differ between the two languages.
fn n(v: f64) -> String { (format!("{v:.11e}").parse::<f64>().unwrap() + 0.0).to_string() }

fn answer(q: &[&str], show: Show) -> String {
    match q[0] {
        "say" => format!("{}|{}", orders::read(q[1], &APPS), orders::read(q[1], &FEW)),
        "app" => format!("{}|{}", meaning::plain(q[1]), meaning::bones(&meaning::latin(&meaning::plain(q[1])))),
        "char" => { let start: u32 = q[1].parse().unwrap(); (start..start + 256).filter_map(char::from_u32).map(|c| format!("{}={} ", c as u32, meaning::plain(&format!("a{c}b")))).collect() }
        "num" => { let v = d(q[1]); format!("{}|{}|{}|{}|{}|{}|{}{}|{}|{}{}{}|{}{}{}|{}{}{}{}|{},{}", round(v), fixed(v, 0), fixed(v, 1), fixed(v, 2), fixed(v, 3), fixed(v, 6), money("₹", v), money("$", v), show.deg(v), n(show.dist(v)), show.dist_unit(), show.speed_unit(), n(show.volume(v, false)), show.volume_unit(false), show.volume_unit(true), n(show.economy(v, false)), n(show.economy(v, true)), show.economy_unit(false), show.economy_unit(true), lit(v / 100.0, 0), lit(v / 100.0, 3)) }
        "time" => { let (a, b): (i64, i64) = (q[1].parse().unwrap(), q[2].parse().unwrap()); format!("{}|{}|{}|{}|{}|{}", ago(a, b), expiry(b / 86_400_000 - a / 86_400_000), timer(a - b), welcome(a, b), is_day(a, d(q[3]), d(q[4])), show.hour(a.rem_euclid(24) as i32)) }
        "sky" => sky(&show.sky(d(q[1]), q[2].parse().unwrap(), d(q[3]), d(q[4]), q[5] == "1", &ds(q[6]), &q[7].split(',').map(|c| c.parse().unwrap()).collect::<Vec<_>>())),
        "aqi" => aqi(&ds(q[1]), &ds(q[2])).to_string(),
        "grid" => { let g = Grid::new(q[1].parse().unwrap(), q[2].parse().unwrap()); format!("{},{},{:?},{}", g.w, g.h, g.sheet, round(f64::from(g.scale) * 1e4)) }
        "drive" => {
            let (mut l, mut t, mut now, mut b) = (DriveLog::default(), Trip::default(), 0, String::new());
            for kmh in ds(q[1]) { for _ in 0..25 { now += 1000; let km = km_between(1.0, 50.0, (kmh >= 0.0).then_some(kmh / 3.6), 10.0); l.add(now, km); if t.update(now, kmh, km) { write!(b, "{}@{now} ", t.mode as i32).unwrap(); } } }
            write!(b, "{}|{}|{}", t.minutes(), l.save(), round(l.since(now / 2) * 1e6)).unwrap();
            l.forget_before(now / 3);
            format!("{b}|{}|{}", l.len(), DriveLog::parse(&l.save()).save() == l.save())
        }
        "weather" => match weather::parse(&std::fs::read_to_string(q[1]).unwrap(), show) {
            None => "null".into(),
            Some(w) => w.hours.iter().fold(format!("{}|{}|{:?}|{}|{}", w.aqi, w.india, w.temp, w.at, sky(&w.sky)), |b, h| b + &format!("|{},{},{},{}", h.time, h.icon, h.temp, h.note)),
        },
        other => panic!("{other}"),
    }
}

fn main() {
    let a: Vec<String> = std::env::args().collect();
    let mut out = String::new();
    for line in std::fs::read_to_string(&a[1]).unwrap().lines() {
        let q: Vec<&str> = line.split('\t').collect();
        let times = if ["num", "sky", "weather"].contains(&q[0]) { 3 } else { 1 };
        for u in 0..times { out += &answer(&q, Show { units: Units::ALL[u], h24: u == 1 }); out.push('\n'); }
    }
    std::fs::write(&a[2], out).unwrap();
}
