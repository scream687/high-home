//! Spike 001 only: the rules, asked from Java. Goes away once the real screens are here.
use crate::{logic::Show, orders, weather};
use jni::{JNIEnv, objects::{JClass, JString}, sys::jstring};

fn answers(said: &str, saved: &str) -> String {
    let apps = ["Music", "Radio", "Videos", "Phone", "Maps", "YouTube", "Spotify"];
    let known = said.lines().filter(|s| orders::read(s, &apps).what != "unknown").count();
    let sky = weather::parse(saved, Show::default()).map_or("none".into(), |w| format!("{} {} {}", w.aqi, w.sky.text, w.hours.len()));
    format!("{known} understood, weather {sky}")
}

#[unsafe(no_mangle)]
extern "system" fn Java_app_carhome_launcher_Rules_answers<'a>(mut env: JNIEnv<'a>, _: JClass<'a>, said: JString<'a>, saved: JString<'a>) -> jstring {
    let mut text = |s: &JString| env.get_string(s).map(String::from).unwrap_or_default();
    let out = answers(&text(&said), &text(&saved));
    env.new_string(out).map_or(std::ptr::null_mut(), |s| s.into_raw())
}
