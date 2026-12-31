//! The rules behind the home screen, from LogicTest.java.
use carhome::logic::*;

const DRY: [f64; 5] = [0.0; 5];
const CALM: [i32; 5] = [0; 5];
const METRIC: Show = Show { units: Units::Metric, h24: false };
const US: Show = Show { units: Units::Us, h24: false };
const UK: Show = Show { units: Units::Uk, h24: false };

fn h(v: f64) -> [f64; 24] { [v; 24] }
fn sky(t: f64, code: i32, see: f64, gust: f64, rain: &[f64], codes: &[i32]) -> Sky { METRIC.sky(t, code, see, gust, true, rain, codes) }
fn alert(t: f64, code: i32, see: f64, gust: f64, rain: &[f64], codes: &[i32]) -> Option<&'static str> { sky(t, code, see, gust, rain, codes).alert }
#[track_caller]
fn near(want: f64, got: f64, by: f64) { assert!((want - got).abs() <= by, "wanted {want}, got {got}"); }

#[test]
fn aqi_matches_indian_bands() {
    assert_eq!(aqi(&h(30.0), &h(20.0)), 50);
    assert_eq!(aqi(&h(60.0), &h(20.0)), 100);
    assert_eq!(aqi(&h(120.0), &h(20.0)), 300);
    assert_eq!(aqi(&h(10.0), &h(250.0)), 200);
    near(412.0, aqi(&h(266.0), &h(289.0)).into(), 1.0); // Delhi, 24 December 2026
    assert_eq!(aqi(&h(900.0), &h(900.0)), 500);
    assert_eq!(AQI_WORD[band(412, &AQI_TOP)], "severe");
    assert_eq!(AQI_WORD[band(100, &AQI_TOP)], "satisfactory");
    assert_eq!(AQI_WORD[band(101, &AQI_TOP)], "moderate");
}

#[test]
fn aqi_needs_enough_hours() {
    let mut few = h(f64::NAN);
    few[..15].fill(100.0);
    assert_eq!(aqi(&few, &h(f64::NAN)), 0);
    few[15] = 100.0;
    assert!(aqi(&few, &h(f64::NAN)) > 0);
    assert_eq!(aqi(&h(f64::NAN), &h(50.0)), 50);
}

#[test]
fn us_air_quality() {
    assert_eq!(US_WORD[band(50, &US_TOP)], "good");
    assert_eq!(US_WORD[band(51, &US_TOP)], "moderate");
    assert_eq!(US_WORD[band(151, &US_TOP)], "unhealthy");
    assert_eq!(US_WORD[band(900, &US_TOP)], "hazardous");
}

#[test]
fn calm_weather_has_no_alert() {
    let s = sky(24.0, 0, 5000.0, 16.0, &DRY, &CALM);
    assert_eq!((s.alert, s.text.as_str(), s.icon), (None, "Clear", "sun"));
    assert_eq!(METRIC.sky(12.0, 0, 5000.0, 5.0, false, &DRY, &CALM).icon, "moon");
    assert_eq!(alert(41.9, 0, 5000.0, 49.0, &DRY, &CALM), None);
    assert_eq!(alert(20.0, 45, 900.0, 5.0, &DRY, &CALM), None);
    assert_eq!(alert(20.0, 0, f64::NAN, 5.0, &DRY, &CALM), None, "unknown visibility is not fog");
    assert_eq!(alert(20.0, 61, 5000.0, 5.0, &[0.5, 0.5, 0.5, 0.0, 0.0], &CALM), None, "light rain already falling is no news");
}

#[test]
fn alerts() {
    let fog = sky(9.0, 45, 150.0, 5.0, &DRY, &CALM);
    assert_eq!((fog.alert, fog.text.as_str()), (Some("Dense fog"), "See 150 m, 9°"));
    assert_eq!(alert(9.0, 45, 200.0, 5.0, &DRY, &CALM), Some("Fog"));
    assert_eq!(alert(9.0, 45, 499.0, 5.0, &DRY, &CALM), Some("Fog"));
    let rain = sky(24.0, 3, 5000.0, 5.0, &[0.0, 0.0, 0.0, 0.4, 1.0], &CALM);
    assert_eq!((rain.alert, rain.text.as_str()), (Some("Rain soon"), "In 30 min, 24°"));
    assert_eq!(alert(24.0, 65, 5000.0, 5.0, &[3.0; 5], &CALM), Some("Heavy rain"));
    assert_eq!(alert(27.0, 3, 5000.0, 5.0, &[0.0, 0.0, 1.0, 1.0, 1.0], &[3, 3, 95, 95, 95]), Some("Storm soon"));
    assert_eq!(alert(27.0, 96, 5000.0, 90.0, &DRY, &CALM), Some("Storm now"));
    assert_eq!(alert(45.0, 0, 5000.0, 50.0, &DRY, &CALM), Some("Strong wind"));
    assert_eq!(alert(42.0, 0, 5000.0, 10.0, &DRY, &CALM), Some("Very hot"));
    assert_eq!(alert(9.0, 95, 100.0, 90.0, &[5.0; 5], &CALM), Some("Dense fog"), "fog comes first");
}

#[test]
fn winter_alerts() {
    assert_eq!(alert(-2.0, 73, 5000.0, 5.0, &DRY, &CALM), Some("Snow"));
    assert_eq!(icon(73, true), "snow");
    assert_eq!(alert(0.0, 66, 5000.0, 5.0, &DRY, &CALM), Some("Icy rain"));
    assert_eq!(alert(1.0, 61, 5000.0, 5.0, &[0.5, 0.0, 0.0, 0.0, 0.0], &CALM), Some("Icy roads"));
    assert_eq!(alert(-1.0, 3, 5000.0, 5.0, &[0.0, 0.0, 1.0, 1.0, 1.0], &CALM), Some("Snow soon"));
}

#[test]
fn sunrise_and_sunset_in_delhi() { // 24 Dec: about 7:11 and 17:30. 21 June: about 5:24 and 19:22.
    let winter = 1_798_050_600_000; // Midnight in India on 24 December 2026.
    let summer = 1_781_980_200_000; // And on 21 June 2026.
    for (midnight, hour, minute, day) in [(winter, 7, 3, false), (winter, 7, 19, true), (winter, 17, 22, true), (winter, 17, 38, false), (summer, 5, 16, false), (summer, 5, 32, true), (summer, 19, 14, true), (summer, 19, 30, false)] {
        assert_eq!(is_day(midnight + (hour * 60 + minute) * 60_000, 28.6, 77.2), day, "{hour}:{minute}");
    }
}

#[test]
fn kilometres_since_a_refuel() {
    let mut l = DriveLog::default();
    assert_eq!(l.since(0), 0.0);
    for i in 1..=1000 { l.add(i * 1000, 0.05); } // 50 km
    near(50.0, l.since(0), 1e-6);
    near(25.0, l.since(500_000), 2.1);
    near(0.0, l.since(2_000_000), 2.1);
    let mut back = DriveLog::parse(&l.save());
    near(l.total, back.total, 0.001);
    near(l.since(500_000), back.since(500_000), 0.002);
    back.forget_before(500_000);
    assert!(back.len() < l.len());
    near(l.since(500_000), back.since(500_000), 0.002);
}

#[test]
fn drive_log_survives_bad_data() {
    assert_eq!(DriveLog::parse("").total, 0.0);
    assert_eq!(DriveLog::parse("12.5;1000:x").total, 12.5);
    let mut l = DriveLog::default();
    l.add(5_000_000, 3.0);
    l.add(1_000, 3.0); // clock jumped back
    assert_eq!((l.total, l.since(0)), (6.0, 6.0));
}

#[test]
fn trip_starts_stops_and_survives_a_jam() {
    struct Clock(Trip, i64);
    impl Clock {
        fn tick(&mut self, times: usize, kmh: f64, km: f64) -> bool { (0..times).fold(false, |_, _| { self.1 += 1000; self.0.update(self.1, kmh, km) }) }
    }
    let mut c = Clock(Trip::default(), 0);
    assert!(!c.tick(1, 30.0, 0.0), "one odd reading is not driving");
    assert!(!c.tick(1, 0.0, 0.0));
    c.tick(1, 20.0, 0.005);
    assert!(c.tick(1, 20.0, 0.005));
    assert_eq!(c.0.mode, Mode::Drive);
    c.tick(600, 36.0, 0.01);
    near(6.0, c.0.km, 0.02);
    assert_eq!(c.0.minutes(), 10);
    c.tick(59, 0.0, 0.0);
    assert_eq!(c.0.mode, Mode::Drive, "a short stop is still driving");
    c.tick(2, 0.0, 0.0);
    assert_eq!((c.0.mode, c.0.minutes()), (Mode::Parked, 10));
    c.tick(300, 0.0, 0.0);
    c.tick(2, 20.0, 0.0);
    near(6.0, c.0.km, 0.02); // five minutes in a jam: same trip
    c.tick(700, 0.0, 0.0);
    c.tick(2, 20.0, 0.0);
    near(0.0, c.0.km, 0.001); // after a long stop: new trip
    c.tick(100, -1.0, 0.0);
    assert_eq!(c.0.mode, Mode::Drive, "no signal in an underpass");
}

#[test]
fn distance_ignores_drift_and_jumps() {
    near(0.01, km_between(1.0, 9.0, Some(10.0), 5.0), 1e-9);
    assert_eq!(km_between(1.0, 3.0, Some(0.5), 5.0), 0.0);
    near(0.6, km_between(60.0, 600.0, Some(10.0), 10.0), 1e-9);
    assert_eq!(km_between(10.0, 5000.0, None, 10.0), 0.0, "a jump");
    assert_eq!(km_between(-1.0, 100.0, Some(10.0), 5.0), 0.0);
}

#[test]
fn meter() {
    for r in 0..5 {
        assert_eq!((lit(0.0, r), lit(1.0, r), lit(1.4, r)), (0, 84, 84));
        assert!(lit(0.01, r) >= 1);
    }
    assert!(lit(0.5, 0) > lit(0.5, 4));
}

#[test]
fn welcome_voice() {
    let now = 1_800_000_000_000;
    assert!(welcome(now, 0));
    assert!(!welcome(now, now - 9 * 60_000));
    assert!(welcome(now, now - 10 * 60_000));
    assert!(welcome(1_640_000_000_000, now));
}

#[test]
fn words() {
    assert_eq!((timer(65_000).as_str(), timer(3_665_000).as_str(), timer(-5).as_str()), ("1:05", "1:01:05", "0:00"));
    assert_eq!((expiry(12).as_str(), expiry(-1).as_str(), expiry(0).as_str()), ("Expires in 12 days", "Expired 1 day ago", "Expires today"));
    for (sign, v, want) in [("₹", 102_940.0, "₹1,02,940"), ("₹", 2940.4, "₹2,940"), ("₹", 0.0, "₹0"), ("₹", 999.0, "₹999"), ("₹", 12_345_678.0, "₹1,23,45,678"), ("$", 1_234_567.0, "$1,234,567"), ("₹", 1_234_567.0, "₹12,34,567"), ("$", 950.0, "$950")] {
        assert_eq!(money(sign, v), want);
    }
    let day = 86_400_000;
    assert_eq!((ago(day * 5 + 1, day * 5 - 1).as_str(), ago(day * 9, day * 3).as_str(), ago(0, day * 3).as_str()), ("yesterday", "6 days ago", ""));
}

#[test]
fn figures_round_half_up_as_java_does() {
    assert_eq!((fixed(12.25, 1).as_str(), fixed(1.0005, 3).as_str(), fixed(9.96, 1).as_str(), fixed(-0.04, 1).as_str(), fixed(7.0, 0).as_str()), ("12.3", "1.001", "10.0", "-0.0", "7"));
    assert_eq!((round(-2.5), round(2.5), round(0.499_999_999_999_999_94), round(f64::NAN)), (-2, 3, 0, 0));
}

#[test]
fn cng_stays_in_kg() {
    assert_eq!((METRIC.volume_unit(true), METRIC.volume_unit(false), METRIC.economy_unit(true)), ("kg", "L", "km per kg"));
    near(26.0, METRIC.economy(26.0, true), 1e-9);
    near(6.0, US.volume(6.0, true), 1e-9);
    assert_eq!((US.economy_unit(true), US.volume_unit(false)), ("miles per kg", "gal"));
    near(16.2, US.economy(26.0, true), 0.05);
    near(35.3, US.economy(15.0, false), 0.05);
}

#[test]
fn units() {
    assert_eq!((Units::of("US"), Units::of("GB"), Units::of("IN")), (Units::Us, Units::Uk, Units::Metric));
    near(62.1, US.dist(100.0), 0.05);
    near(1.0, US.volume(3.785411784, false), 1e-9);
    assert!(US.dist(-1.0) < 0.0, "no signal stays below zero");
    assert_eq!((US.deg(21.0).as_str(), UK.deg(21.0).as_str()), ("70°", "21°"));
    near(42.4, UK.economy(15.0, false), 0.05);
}

/// Any window a car display could give: panels inside the screen, none smaller than designed.
#[test]
fn panels_fit_every_screen() {
    for w in (320..=3840).step_by(47) {
        for h in (240..=2400).step_by(41) {
            let g = Grid::new(w, h);
            let a = g.sheet;
            assert!(g.w as f32 * g.scale <= (w + 1) as f32 && g.h as f32 * g.scale <= (h + 1) as f32 && a[0] + a[2] <= g.w && a[1] + a[3] <= g.h, "{w}x{h}");
            assert!(g.w >= 912 && g.h >= 660 && a[2] >= 780 && a[3] >= 628, "{w}x{h} too small");
        }
    }
}

fn copy(file: &[u8], size: usize, sum: Option<&str>) -> bool {
    let (mut out, mut done) = (Vec::new(), Vec::new());
    if copy_exactly(&mut &file[..], &mut out, size, sum, |p| done.push(p)).is_err() { return false; }
    assert_eq!(out, file);
    assert_eq!(done.last(), Some(&100), "ends at 100%");
    true
}

#[test]
fn only_the_exact_file_is_installed() {
    let mut file: Vec<u8> = (0..200_000u32).map(|i| (i * 31) as u8).collect();
    let longer = [&file[..], &[0]].concat();
    let sum = "e549418eeef3da47ab5767c03c69bbc1766704860f400b13f9f90bc22942fe80";
    assert!(copy(&file, 200_000, Some(sum)));
    assert!(!copy(&file[..199_999], 200_000, Some(sum)), "cut short");
    assert!(!copy(&longer, 200_000, Some(sum)), "too long");
    file[100_000] = file[100_000].wrapping_add(1);
    assert!(!copy(&file, 200_000, Some(sum)), "one byte changed");
    assert!(copy(&file, 200_000, None), "no sum given");
    assert!(!copy(&file[..199_999], 200_000, None), "no sum given, cut short");
    assert!(copy(b"39", 2, Some("0b918943df0962bc7a1824c0555a389347b4febdc7cf9d1254406d80ce44e3f9")), "a sum keeps its first zeros");
}

#[test]
fn finds_the_newest_release() {
    assert_eq!(release("/mrtanmaypandey/car-home/releases/tag/v1.0.1"), Some("1.0.1"));
    for no in ["/mrtanmaypandey/car-home/releases", "/mrtanmaypandey/car-home/releases/tag/v1.2-beta", "/mrtanmaypandey/car-home/releases/tag/v", "/login", ""] { assert_eq!(release(no), None, "{no}"); }
    assert!(newer("1.1.0", "1.0.1"));
    assert!(newer("1.10.0", "1.9.9"), "numbers, not letters");
    assert!(newer("1.1.1", "1.1"));
    assert!(!newer("1.1", "1.1.0"), "the same");
    assert!(!newer("1.0.1", "1.1.0"));
    assert!(!newer("1.9", "2.0"));
}
