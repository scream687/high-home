//! Turns a spoken sentence into words with tinyasr, for Ears.java. The sound is listened to in two steps, as a car display is slow:
//! a small model hears when the driver starts and stops talking, then the large one reads the whole sentence once.

use tinyasr::{Models, Transcription, Vad, VadState};

/// Samples in one step of the speech detector, at 16 kHz: 32 ms.
pub const STEP: usize = 512;
/// How many readings of a sentence are weighed against each other: the engine's own choice.
const BEAM: usize = 4;
const START: f32 = 0.5;
const GOES_ON: f32 = 0.35;
/// Steps of speech before it counts, so a click or a bump doesn't. About 0.2 s.
const ENOUGH: u32 = 6;
/// Steps of quiet that end the sentence. About 0.8 s: people pause inside a sentence too.
const PAUSE: u32 = 25;

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Now { Waiting, Talking, Done }

/// Where the sentence is, from how likely each step is speech.
#[derive(Default)]
pub struct Turn { spoken: u32, quiet: u32 }

impl Turn {
    pub fn step(&mut self, speech: f32) -> Now {
        let started = self.spoken >= ENOUGH;
        if speech >= if self.spoken > 0 { GOES_ON } else { START } {
            self.spoken += 1;
            self.quiet = 0;
        } else {
            self.quiet += 1;
            if !started && self.quiet > 5 { self.spoken = 0; }
        }
        if self.spoken < ENOUGH { Now::Waiting } else if self.quiet >= PAUSE { Now::Done } else { Now::Talking }
    }
}

pub struct Ears { vad: Vad, state: VadState, turn: Turn, files: (String, String), loaded: Option<(String, Models)>, threads: usize }

impl Ears {
    /// vad is the path of silero_vad.onnx.
    pub fn new(vad: &str, threads: usize) -> Result<Ears, String> {
        let b = std::fs::read(vad).map_err(|e| e.to_string())?;
        Ok(Ears { vad: Vad::from_onnx(&b)?, state: VadState::new(), turn: Turn::default(), files: (vad.into(), String::new()), loaded: None, threads })
    }

    /// Loads a model, unless it is the one in memory. Only one is kept: two would need too much.
    pub fn load(&mut self, model: &str) -> Result<(), String> {
        if self.loaded.as_ref().is_some_and(|l| l.0 == model) { return Ok(()); }
        self.loaded = None;
        let mut m = Models::load_file(model, &self.files.0)?;
        m.set_threads(self.threads);
        self.loaded = Some((model.into(), m));
        Ok(())
    }

    pub fn start(&mut self) { self.state = VadState::new(); self.turn = Turn::default(); }

    /// The next STEP samples.
    pub fn step(&mut self, pcm: &[i16]) -> Now {
        let x: Vec<f32> = pcm.iter().map(|s| *s as f32 / 32768.0).collect();
        if x.len() != STEP { return Now::Waiting; }
        let p = self.vad.chunk(&mut self.state, &x);
        self.turn.step(p)
    }

    /// The words of a whole sentence. names are words to listen for, such as the apps on this display.
    pub fn words(&self, pcm: &[i16], language: &str, names: &str) -> Result<String, String> {
        let m = &self.loaded.as_ref().ok_or("No model")?.1;
        let x: Vec<f32> = pcm.iter().map(|s| *s as f32 / 32768.0).collect();
        let mut t = Transcription::new(m, language, BEAM)?;
        if !names.is_empty() { t.set_context(&[(names, 1.0)], tinyasr::DEFAULT_CONTEXT_SCORE); }
        t.push(&x);
        t.finish();
        Ok(t.flatten().map(|w| w.text).collect::<Vec<_>>().join(" "))
    }
}

/// What Ears.java calls. A panic here ends the listening process only, and the home screen says it couldn't listen.
#[cfg(target_os = "android")]
mod java {
    use super::{Ears, Now};
    use jni::{JNIEnv, objects::{JClass, JShortArray, JString}, sys::{jint, jlong, jstring}};

    fn text(e: &mut JNIEnv, s: &JString) -> String { e.get_string(s).map(Into::into).unwrap_or_default() }

    fn samples(e: &JNIEnv, a: &JShortArray, n: jint) -> Vec<i16> {
        let mut b = vec![0i16; n.max(0) as usize];
        if e.get_short_array_region(a, 0, &mut b).is_err() { let _ = e.exception_clear(); b.clear(); }
        b
    }

    fn fail<T>(e: &mut JNIEnv, why: &str, or: T) -> T { let _ = e.throw_new("java/io/IOException", why); or }

    /// The Java side keeps the number, and uses it from one thread only until it calls close.
    fn ears<'a>(at: jlong) -> &'a mut Ears { unsafe { &mut *(at as *mut Ears) } }

    #[unsafe(no_mangle)]
    pub extern "system" fn Java_app_carhome_launcher_Ears_open(mut e: JNIEnv, _: JClass, vad: JString, threads: jint) -> jlong {
        let vad = text(&mut e, &vad);
        match Ears::new(&vad, threads.max(1) as usize) { Ok(x) => Box::into_raw(Box::new(x)) as jlong, Err(w) => fail(&mut e, &w, 0) }
    }

    #[unsafe(no_mangle)]
    pub extern "system" fn Java_app_carhome_launcher_Ears_load(mut e: JNIEnv, _: JClass, at: jlong, model: JString) {
        let model = text(&mut e, &model);
        if let Err(w) = ears(at).load(&model) { fail(&mut e, &w, ()) }
    }

    #[unsafe(no_mangle)]
    pub extern "system" fn Java_app_carhome_launcher_Ears_start(_: JNIEnv, _: JClass, at: jlong) { ears(at).start(); }

    #[unsafe(no_mangle)]
    pub extern "system" fn Java_app_carhome_launcher_Ears_step(e: JNIEnv, _: JClass, at: jlong, pcm: JShortArray) -> jint {
        let b = samples(&e, &pcm, super::STEP as jint);
        match ears(at).step(&b) { Now::Waiting => 0, Now::Talking => 1, Now::Done => 2 }
    }

    #[unsafe(no_mangle)]
    pub extern "system" fn Java_app_carhome_launcher_Ears_words(mut e: JNIEnv, _: JClass, at: jlong, pcm: JShortArray, n: jint, language: JString, names: JString) -> jstring {
        let (b, language, names) = (samples(&e, &pcm, n), text(&mut e, &language), text(&mut e, &names));
        match ears(at).words(&b, &language, &names) {
            Ok(s) => e.new_string(s).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut()),
            Err(w) => fail(&mut e, &w, std::ptr::null_mut()),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn run(t: &mut Turn, p: f32, n: u32) -> Now { (0..n).map(|_| t.step(p)).last().unwrap() }

    #[test]
    fn quiet_never_ends_a_sentence_that_has_not_begun() { assert_eq!(run(&mut Turn::default(), 0.0, 500), Now::Waiting); }

    #[test]
    fn a_click_is_not_speech() {
        let mut t = Turn::default();
        for _ in 0..20 { run(&mut t, 0.9, 2); assert_eq!(run(&mut t, 0.0, 10), Now::Waiting); }
    }

    #[test]
    fn a_short_pause_goes_on_and_a_long_one_ends_it() {
        let mut t = Turn::default();
        assert_eq!(run(&mut t, 0.9, 30), Now::Talking);
        assert_eq!(run(&mut t, 0.1, PAUSE - 1), Now::Talking);
        assert_eq!(run(&mut t, 0.9, 5), Now::Talking);
        assert_eq!(run(&mut t, 0.1, PAUSE), Now::Done);
    }
}
