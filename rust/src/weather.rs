//! Air quality and weather, from what Open-Meteo answered.
use crate::fuel::number;
use crate::logic::{self, Show, Sky};
use tinyjson::JsonValue;

/// One of the next hours.
#[derive(Clone, Debug, PartialEq)]
pub struct Hour { pub time: String, pub icon: &'static str, pub temp: String, pub note: String }

#[derive(Clone, Debug, PartialEq)]
pub struct Weather {
    pub aqi: i32,
    /// India has its own air quality scale; everywhere else uses the US one.
    pub india: bool,
    pub temp: f64,
    pub sky: Sky,
    pub at: i64,
    pub hours: Vec<Hour>,
}

/// The two answers and the time, as one text to save. `air` is missing when only the weather came.
pub fn together(sky: &str, air: Option<&str>, at: i64) -> String {
    format!("{{\"sky\":{sky}{},\"at\":{at}}}", air.map(|a| format!(",\"air\":{a}")).unwrap_or_default())
}

type Json = JsonValue;
fn at<'a>(v: &'a Json, k: &str) -> Option<&'a Json> { v.get::<std::collections::HashMap<String, Json>>()?.get(k) }
fn num(v: &Json, k: &str) -> Option<f64> { at(v, k).and_then(number) }
fn list<'a>(v: &'a Json, k: &str) -> Option<&'a [Json]> { at(v, k)?.get::<Vec<Json>>().map(Vec::as_slice) }
fn text(v: &Json) -> Option<&str> { v.get::<String>().map(String::as_str) }
fn numbers(v: &[Json], missing: f64) -> Vec<f64> { v.iter().map(|n| number(n).unwrap_or(missing)).collect() }
fn last_day(v: &[Json]) -> Vec<f64> { numbers(&v[v.len().saturating_sub(24)..], f64::NAN) }

/// None when it is not an answer this app understands.
pub fn parse(saved: &str, show: Show) -> Option<Weather> {
    let both: Json = saved.parse().ok()?;
    let f = at(&both, "sky")?;
    let (now, quarter) = (at(f, "current")?, at(f, "minutely_15")?);
    let temp = num(now, "temperature_2m")?;
    // The list starts on the hour; keep from the quarter that is ending now.
    let times = list(quarter, "time")?;
    let time_now = at(now, "time").and_then(text)?;
    let from = times.iter().take(times.len().saturating_sub(1)).take_while(|t| text(t).is_some_and(|t| t < time_now)).count();
    let rain = numbers(list(quarter, "precipitation")?.get(from..)?, 0.0);
    let codes: Vec<i32> = numbers(list(quarter, "weather_code")?.get(from..)?, 0.0).into_iter().map(|c| c as i32).collect();
    let sky = show.sky(temp, num(now, "weather_code").unwrap_or(0.0) as i32, num(now, "visibility").unwrap_or(f64::NAN), num(now, "wind_gusts_10m").unwrap_or(0.0), num(now, "is_day").unwrap_or(1.0) as i32 == 1, &rain, &codes);
    let india = matches!(at(f, "timezone").and_then(text), Some("Asia/Kolkata" | "Asia/Calcutta"));
    let aqi = match at(&both, "air") {
        None | Some(Json::Null) => 0,
        Some(air) if india => {
            let h = at(air, "hourly")?;
            logic::aqi(&last_day(list(h, "pm2_5")?), &last_day(list(h, "pm10")?))
        }
        Some(air) => logic::round(num(at(air, "current")?, "us_aqi").unwrap_or(0.0)) as i32,
    };
    Some(Weather { aqi, india, temp, sky, at: num(&both, "at")? as i64, hours: hours(f, temp, show)? })
}

fn hours(f: &Json, temp_now: f64, show: Show) -> Option<Vec<Hour>> {
    let hour = at(f, "hourly")?;
    let (times, codes, see, chances, temps) = (list(hour, "time")?, list(hour, "weather_code")?, list(hour, "visibility")?, list(hour, "precipitation_probability")?, list(hour, "temperature_2m")?);
    let (lat, lon, shift) = (num(f, "latitude")?, num(f, "longitude")?, num(f, "utc_offset_seconds").unwrap_or(0.0) as i64);
    let get = |v: &[Json], k: usize| v.get(k).and_then(number);
    times.iter().enumerate().skip(1).take(6).map(|(k, t)| {
        let (at, h) = moment(text(t)?)?;
        let code = get(codes, k).unwrap_or(0.0) as i32;
        let chance = get(chances, k).unwrap_or(0.0) as i32;
        let fog = get(see, k).is_some_and(|v| v < 500.0);
        let falls = if logic::icon(code, true) == "snow" { "Snow" } else { "Rain" };
        Some(Hour {
            time: show.hour(h),
            icon: if fog { "fog" } else { logic::icon(code, logic::is_day(at - shift * 1000, lat, lon)) },
            temp: show.deg(get(temps, k).unwrap_or(temp_now)),
            note: if fog { "Fog".into() } else if chance >= 20 { format!("{falls} {chance}%") } else { logic::word(code).into() },
        })
    }).collect()
}

/// "2026-12-31T08:00" as milliseconds, before the time zone is taken off, and its hour.
fn moment(t: &str) -> Option<(i64, i32)> {
    let part = |from: usize, to: usize| t.get(from..to)?.parse::<i64>().ok();
    let (y, m, d, h, min) = (part(0, 4)?, part(5, 7)?, part(8, 10)?, part(11, 13)?, part(14, 16)?);
    // Days since 1970, counting years from March so a leap day comes last.
    let (y, m) = if m <= 2 { (y - 1, m + 9) } else { (y, m - 3) };
    let days = y * 365 + y.div_euclid(4) - y.div_euclid(100) + y.div_euclid(400) + (m * 153 + 2) / 5 + d - 1 - 719_468;
    Some((((days * 24 + h) * 60 + min) * 60_000, h as i32))
}
