//! What a freely spoken sentence means, in Hindi, English or both. It looks for a few telling words in any order, so no sentence has to be
//! said in one exact way. The Hindi model writes English words in Hindi letters, so those are in the lists too.
//! The words are written as [`plain`] leaves them: without the dot under a letter.
use crate::orders::Order;
use crate::tables::*;
use regex_lite::Regex;
use std::collections::HashSet;
use std::sync::LazyLock;
use unicode_normalization::UnicodeNormalization;
use unicode_properties::{GeneralCategory, GeneralCategoryGroup, UnicodeGeneralCategory};

/// Puts the lists in for their names.
fn spelled(list: &str) -> String { NAMES.iter().fold(list.to_string(), |s, (name, words)| s.replace(name, words)) }

fn pattern(p: &str) -> Regex { Regex::new(p).expect("the patterns are fixed, and the tests build every one") }

/// Finds any of these as whole words, in a sentence with a space at each end.
fn words(any: &str) -> Regex {
    let any = spelled(any);
    match any.strip_prefix('^').and_then(|a| a.split_once('|')) {
        Some((first, rest)) => pattern(&format!("(?:^ {first}| (?:{rest})) ")),
        None => pattern(&format!(" (?:{any}) ")),
    }
}

struct Part { missing: bool, words: Regex }

static MEANT: LazyLock<Vec<Vec<Part>>> = LazyLock::new(|| {
    let part = |p: &&str| Part { missing: p.starts_with('!'), words: words(p.trim_start_matches('!')) };
    ROWS.iter().map(|row| row[1..].iter().map(part).collect()).collect()
});
static HOME: LazyLock<Regex> = LazyLock::new(|| words(HOME_IS));
static WORK: LazyLock<Regex> = LazyLock::new(|| words(WORK_IS));
static ENDS_THERE: LazyLock<Regex> = LazyLock::new(|| pattern(&format!(" (?:{HOME_IS}|{WORK_IS}) $")));
static GONE: LazyLock<Regex> = LazyLock::new(|| words(LEAVE));
static OTHERS_HOME: LazyLock<Regex> = LazyLock::new(|| words(OTHERS));
static LETS_GO: LazyLock<Regex> = LazyLock::new(|| words(LETS));
// Before the place and after it. What is left between is the place.
static BEFORE_IT: LazyLock<Regex> = LazyLock::new(|| pattern(BEFORE));
static AFTER_IT: LazyLock<Regex> = LazyLock::new(|| pattern(AFTER));
static TOWARD_IT: LazyLock<Regex> = LazyLock::new(|| pattern(TOWARD));
/// "Chalo" and "jaana hai" are said about much more than places.
static NO_PLACE: LazyLock<Regex> = LazyLock::new(|| words(NOT_A_PLACE));
static VERB: LazyLock<Regex> = LazyLock::new(|| words(OPEN));
static TUBE: LazyLock<Regex> = LazyLock::new(|| words(YOUTUBE));

/// Length as Java counts it.
pub(crate) fn units16(s: &str) -> usize { s.encode_utf16().count() }

/// Words only, in one spelling: no capitals, no signs, no dot under a letter, and one nasal mark.
pub fn plain(s: &str) -> String {
    let word = |c: char| matches!(c.general_category_group(), GeneralCategoryGroup::Letter | GeneralCategoryGroup::Mark) || c.general_category() == GeneralCategory::DecimalNumber;
    let s = s.nfd().collect::<String>().to_lowercase().replace("[unk]", " ").replace('\u{093c}', "").replace('\u{0901}', "\u{0902}");
    let s: String = s.chars().map(|c| if word(c) { c } else { ' ' }).collect();
    s.split(' ').filter(|w| !w.is_empty()).collect::<Vec<_>>().join(" ")
}

pub fn read(heard: &str, apps: &[impl AsRef<str>]) -> Order {
    let h = format!(" {} ", plain(heard));
    if refused(&h) { return Order::unknown(); }
    if GONE.is_match(&h) || LETS_GO.is_match(&h) {
        let place = TOWARD_IT.captures(&h).and_then(|c| c.get(1)).map_or_else(|| between(&h), |to| to.as_str().trim().to_string());
        let longer = place.split(' ').count() > 2 && !ENDS_THERE.is_match(&format!(" {place} ")); // "Home Town Cafe" is not home.
        if !longer && !OTHERS_HOME.is_match(&h) {
            if HOME.is_match(&h) { return Order::just("home"); }
            if WORK.is_match(&h) { return Order::just("work"); }
        }
        let order = row(&h);
        if order.what == "fuel" || order.what == "parking" { return order; }
        if !place.is_empty() && !NO_PLACE.is_match(&format!(" {place} ")) { return Order::with("go", place); }
        if order.what != "unknown" { return order; }
    }
    let order = row(&h);
    if order.what == "unknown" || order.what == "play" { app(&h, apps).unwrap_or(order) } else { order }
}

/// Said not to, or about something this display can't do: then no other guess should be tried either.
pub fn refused(heard: &str) -> bool { MEANT[0][0].words.is_match(&format!(" {} ", plain(heard))) }

fn row(h: &str) -> Order {
    let found = MEANT.iter().skip(1).position(|parts| parts.iter().all(|p| p.words.is_match(h) != p.missing));
    let Some(i) = found else { return Order::unknown() };
    match ROWS[i + 1][0].split_once(':') { Some((what, with)) => Order::with(what, with), None => Order::just(ROWS[i + 1][0]) }
}

fn between(h: &str) -> String {
    let Some(end) = AFTER_IT.find(h) else { return String::new() };
    BEFORE_IT.replace(&format!("{} ", &h[..end.start()]), " ").trim().to_string()
}

// ---- App names: written in English letters on the display, heard in Hindi ones ----

fn app(h: &str, apps: &[impl AsRef<str>]) -> Option<Order> {
    if !VERB.is_match(h) { return None; }
    let spoken = latin(h);
    let said: Vec<&str> = spoken.trim().split(' ').collect();
    // "You tube" may come as two words.
    let runs: HashSet<String> = (0..said.len()).flat_map(|i| (i + 1..=said.len().min(i + 4)).map(move |k| (i, k))).map(|(i, k)| bones(&said[i..k].concat())).collect();
    let mut best = None;
    let mut most = 1; // One letter fits by chance.
    for app in apps.iter().map(AsRef::as_ref) {
        let b = bones(&latin(&plain(app)).replace(' ', ""));
        if units16(&b) > most && runs.contains(&b) { (best, most) = (Some(app), units16(&b)); }
    }
    // Without its own app, whatever plays videos here.
    best.or_else(|| TUBE.is_match(h).then_some("Videos")).map(|app| Order::with("open", app))
}

/// Hindi letters as people type them: गाना becomes gaanaa. English letters stay.
pub fn latin(s: &str) -> String {
    let mut out = String::new();
    let mut chars = s.chars().peekable();
    while let Some(c) = chars.next() {
        match FROM.chars().position(|f| f == c) {
            Some(at) => out.push_str(TO.split(' ').nth(at).unwrap_or("")),
            None if c != '\u{094d}' => out.push(c),
            None => {}
        }
        let bare = chars.peek().is_some_and(|then| matches!(then, '\u{0904}'..='\u{0939}' | '\u{0902}'));
        if matches!(c, '\u{0915}'..='\u{0939}') && bare { out.push('a'); }
    }
    out
}

/// Changes or drops each letter after a look at its neighbours, as they were before.
fn each(s: &str, change: impl Fn(Option<char>, char, Option<char>) -> Option<char>) -> String {
    let c: Vec<char> = s.chars().collect();
    (0..c.len()).filter_map(|i| change(i.checked_sub(1).map(|p| c[p]), c[i], c.get(i + 1).copied())).collect()
}

fn is_in(c: Option<char>, any: &str) -> bool { c.is_some_and(|c| any.contains(c)) }

/// The consonants, with those that sound alike made one: YouTube and यूट्यूब both give ytb.
pub fn bones(latin: &str) -> String {
    let s = latin.replace("ph", "f").replace("chr", "kr").replace("chl", "kl").replace("ck", "k").replace("tion", "shn");
    let s = each(&s, |before, c, _| (!(c == 'y' && before.is_some_and(|b| b.is_ascii_lowercase()) || c == 'w' && is_in(before, "aeiou"))).then_some(c));
    let s = each(&s, |_, c, then| Some(match c { 'c' if is_in(then, "eiy") => 's', 'c' if then != Some('h') => 'k', _ => c }));
    let s = s.replace('q', "k").replace('x', "ks").replace('w', "v").replace('z', "j");
    let s = each(&s, |before, c, _| (before.is_none_or(|b| b == ' ') || !"aeiouh".contains(c)).then_some(c));
    each(&s, |before, c, _| (!c.is_ascii_lowercase() || before != Some(c)).then_some(c)).trim().to_string()
}
