//! Hears recordings as the app would: hear VAD HINDI ENGLISH NAMES, with the paths of 16 kHz WAV files on standard input.
//! Writes the path, the second at which the sentence was taken as over, and what the Hindi and the English model heard.
use ears::{Ears, Now, STEP};

fn main() -> Result<(), String> {
    let a: Vec<String> = std::env::args().skip(1).collect();
    let files: Vec<String> = std::io::stdin().lines().map_while(Result::ok).collect();
    let mut e = Ears::new(&a[0], 3)?;
    let mut heard = Vec::new();
    for f in &files {
        let b = std::fs::read(f).map_err(|e| e.to_string())?;
        let all: Vec<i16> = b[44..].chunks_exact(2).map(|s| i16::from_le_bytes([s[0], s[1]])).collect();
        e.start();
        let (mut n, mut began) = (all.len(), false);
        for (i, s) in all.chunks_exact(STEP).enumerate() {
            match e.step(s) { Now::Done => { n = (i + 1) * STEP; break; } Now::Talking => began = true, Now::Waiting => {} }
        }
        heard.push((f, if began { all[..n].to_vec() } else { Vec::new() }, Vec::new()));
    }
    for (model, language) in [(&a[1], "hi"), (&a[2], "en")] {
        e.load(model)?;
        for h in &mut heard { let w = if h.1.is_empty() { String::new() } else { e.words(&h.1, language, &a[3])? }; h.2.push(w); }
    }
    for (f, pcm, w) in heard { println!("{f}\t{:.2}\t{}\t{}", pcm.len() as f32 / 16000.0, w[0], w[1]); }
    Ok(())
}
