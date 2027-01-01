//! The words themselves. `<SOUND>` and the like stand for the lists at the top.

pub const MUSIC: &str = "गाना|गाने|गानों|गीत|म्यूजिक|संगीत|सांग|सॉन्ग|सोंग|ट्रैक|songs?|music|track|tunes?";
pub const SOUND: &str = "आवाज|आवास|वॉल्यूम|वाल्यूम|साउंड|ध्वनि|स्पीकर|volume|sound|speakers?";
pub const SCREEN: &str = "स्क्रीन|डिस्प्ले|screen|display";
pub const DO: &str = "कर|करो|करें|करे|करना|करिए|कीजिए|दो|दे|दीजिए|दें";
pub const STOP: &str = "बंद|रोक|रोको|रोकें|रोकिए|रुको|स्टॉप|पॉज|stop|pause|off|enough|no more";
pub const START: &str = "चलाओ|चला|चलाना|चलाएं|चलाए|चलाइए|बजाओ|बजा|बजाएं|बजाना|लगाओ|लगा|लगाएं|लगाना|सुनाओ|सुनना|सुनाएं|शुरू|चालू|प्ले|play|start|resume|put on|hear|listen";
pub const OPEN: &str = "खोलो|खोल|खोलें|खोलना|खोलिए|ओपन|चालू|चलाओ|चला|चलाएं|लगाओ|लगा|दिखाओ|दिखा|शुरू|स्टार्ट|प्ले|सुनाओ|open|launch|start|show|switch to|turn on|play";
pub const HOME_IS: &str = "घर|होम|home|my house";
pub const WORK_IS: &str = "ऑफिस|दफ्तर|काम पर|office|work|workplace";
pub const LEAVE: &str = "मोड लो|मोडो|bring|चलो|चलना|चलें|चलते|चलिए|जाना|जाओ|जाऊं|ले चल|ले जा|पहुंचना|पहुंचा|पहुंचाओ|रास्ता|नेविगेट|डायरेक्शन|navigate|directions|drive|take|go|head|get|way|reach|route|late";

/// What each `<NAME>` stands for.
pub const NAMES: &[(&str, &str)] = &[("<MUSIC>", MUSIC), ("<SOUND>", SOUND), ("<SCREEN>", SCREEN), ("<DO>", DO), ("<STOP>", STOP), ("<START>", START), ("<OPEN>", OPEN), ("<HOME_IS>", HOME_IS), ("<WORK_IS>", WORK_IS), ("<LEAVE>", LEAVE)];

/// The first row whose every part is found wins. "!" means the part must be missing, and "^" that its first choice must start the sentence.
pub const ROWS: &[&[&str]] = &[
    &["unknown", "मत|नहीं करना|don t|dont|do not|didn t|did not|ईमेल|मेल|मैसेज|याद दिला|याद दिलाना|याद दिलाओ|अलार्म|कैलेंडर|मीटिंग|e?mails?|message|remind|reminder|alarm|calendar|meeting"],
    &["unmute", "अनम्यूट|unmute"],
    &["unmute", "आवाज|साउंड|sound", "चालू|ऑन|on|वापस|खोलो", "!mute|म्यूट"],
    &["timer off", "टाइमर|timer", "<STOP>"],
    &["timer", "टाइमर|timer", "!बजे|मिनट|घंटे|minutes?|hours?"],
    &["louder", "<SOUND>|<MUSIC>", "बढा|बढाओ|बढाएं|बढाना|बढाइए|बढ़ाकर|बढाकर|ऊंचा|ऊंची|अप|up|increase|raise|louder|more|higher"],
    &["louder", "louder|speak up|crank"],
    &["louder", "सुनाई|सुन|hear", "नहीं|cannot|can t|barely|hardly|not"],
    &["louder", "<SOUND>|<MUSIC>", "कम है|धीमी है|धीमा है|too low|very low|is low|too quiet|too soft|is quiet|so quiet|not loud"],
    &["quieter", "<SOUND>|<MUSIC>", "कम|धीमी|धीमा|धीमे|धीरे|घटाओ|घटा|घटाएं|नीचे|डाउन|down|lower|reduce|decrease|less|softer|quieter"],
    &["quieter", "quieter|softer|too loud|so loud|very loud"],
    &["louder", "<SOUND>|<MUSIC>", "(?:तेज|ज्यादा|फुल|लाउड) (?:<DO>)"],
    &["quieter", "<SOUND>|<MUSIC>", "तेज|ज्यादा|लाउड|loud"],
    &["mute", "म्यूट|mute|चुप|खामोश|शांत रहो|शांति|silence|be quiet|shut up|hush"],
    &["mute", "<SOUND>", "<STOP>|no"],
    &["previous", "<MUSIC>", "पिछला|पिछले|पिछली|पहले वाला|पीछे|प्रीवियस|लास्ट|फिर से|दोबारा|दोहराओ|previous|last|back|again|repeat|before"],
    &["previous", "previous|प्रीवियस|पिछला वाला"],
    &["next", "<MUSIC>", "अगला|अगले|अगली|नेक्स्ट|बदलो|बदल|बदलें|बदलना|चेंज|दूसरा|दूसरे|कोई और|और कोई|स्किप|आगे|next|skip|change|another|different|else", "!<SOUND>"],
    &["next", "something else|कुछ और|next one|skip|स्किप|अगला वाला"],
    &["next", "<MUSIC>", "अच्छा नहीं|पसंद नहीं|बेकार|बोरिंग|बकवास|boring|bad|hate|do not like"],
    &["pause", "<MUSIC>", "<STOP>|हटाओ"],
    &["pause", "पॉज|pause"],
    &["dark", "डार्क मोड|डार्क मूड|नाइट मूड|नाइट मोड|dark mode|night mode|नाइट मॉड"],
    &["light", "लाइट मोड|लाइट मूड|डे मूड|डे मोड|light mode|day mode|डे मॉड"],
    &["light", "<SCREEN>", "दिख नहीं|नहीं दिख|दिखाई नहीं|लाइट|ब्राइट|उजाला|बढाओ|बढा|too dark|too dim|bright|brighter|light|cannot see|can t see|cannot read|can t read|glare", "!बहुत ब्राइट|ज्यादा ब्राइट|too bright|very bright|so bright"],
    &["dark", "<SCREEN>", "आंख|आंखों|डार्क|काली|काला|अंधेरा|कम|चमक|तेज|ब्राइट|dark|dim|bright|darker"],
    &["fuel", "टंकी", "खाली|फुल|भर|भरवानी"],
    &["fuel", "पेट्रोल|डीजल|सीएनजी|सी एन जी|ईंधन|फ्यूल|petrol|diesel|cng|fuel|gas station|refuel|fill up|tank", "!क्राइम"],
    &["parking", "पार्किंग|पार्क करना|पार्क करनी|पार्क करूं|parking|park the car|i park|to park"],
    &["parking", "गाडी|कार", "खडी|पार्क|लगाने|लगाऊं", "कहां|जगह|करनी|करना"],
    &["air", "प्रदूषण|पॉल्यूशन|एक्यूआई|ए क्यू आई|pollution|air quality"],
    &["air", "हवा", "कैसी|साफ|खराब|क्वालिटी"],
    &["weather", "मौसम|वेदर|तापमान|टेंपरेचर|टेम्परेचर|weather|temperature|umbrella|छाता"],
    &["weather", "बारिश|rain|raining|fog|कोहरा", "क्या|होगी|होगा|है|will|is|any|does|do"],
    &["weather", "गर्मी|ठंड|ठंडी|सर्दी|hot|cold", "कितनी|कितना|how|outside|बाहर"],
    &["time", "टाइम|समय|time", "क्या|बताओ|बता|बताइए|हुआ|what|tell|now|check", "!इस समय|साथ|में|लगेगा|लगेंगे|कब|zone"],
    &["time", "^कितने बजे|अभी कितने बजे|कितना बजा|कितने बज|कितने बज गए|how late is it"],
    &["speed", "स्पीड|रफ्तार|speed", "क्या|कितनी|बताओ"],
    &["speed", "how fast|my speed|what speed"],
    &["trip", "कितनी|कितना|कितने|how far|how many|how much", "गाडी चलाई|चलाई|चली|चले|किलोमीटर|दूरी|driven|drive|covered|gone|kilometres|kilometers|km", "!से|लगेगा|दूर है|to"],
    &["trip", "distance today|distance driven|distance covered"],
    &["carplay", "कारप्ले|कार प्ले|कार प्लेयर|carplay|car play"],
    &["carplay", "आईफोन|iphone|i phone|मेरा फोन|my phone", "जोडो|कनेक्ट|connect"],
    &["apps", "सारे ऐप|सारे ऐप्स|सभी ऐप|ऐप्स|ऑल ऐप्स|all apps|my apps"],
    &["settings", "सेटिंग|सेटिंग्स|settings?"],
    &["open:Radio", "रेडियो|एफएम|एफ एम|radio|fm"],
    &["open:Videos", "वीडियो|videos?", "<OPEN>|देखना|देखनी|देखो|watch"],
    &["open:Maps", "मैप|मैप्स|नक्शा|maps?", "<OPEN>"],
    &["open:Phone", "फोन|कॉल|phone|call", "करना|करनी|लगाना|लगाओ|मिलाओ|make a|make|<OPEN>"],
    &["help", "क्या कर सकते|क्या क्या कर|क्या बोल|हेल्प|मदद|help|what can you do|what can i say"],
    &["play", "<MUSIC>", "<START>|<DO>|some"],
    &["open:Music", "<MUSIC>", "<OPEN>"],
    &["cancel", "रहने दो|रहने दे|छोडो|छोड दो|कैंसिल|रद्द|कुछ नहीं|जाने दो|never mind|cancel|go back|close this"],
];

pub const OTHERS: &str = "(?:के|उसके|उनके|तेरे|तुम्हारे|आपके) घर|homework|home work";
pub const LETS: &str = "टेक मी|गो|ड्राइव|let s go|lets go";
pub const BEFORE: &str = "^ (?:(?:अरे|यार|भाई|प्लीज|कृपया|अब|अभी|चलो|मुझे|मुझको|हमें|हमको|हम|मैं|गाडी|जल्दी|जल्दी से|जरा|आज|please|now|can you|i want to|i need to|i have to|let s|lets|we should|just) )+";
pub const AFTER: &str = " (?:(?:की तरफ|की ओर|तक|के लिए|पर|में|को|का|की|के|जाने का|जाने के लिए) )*(?:ले चलो|ले चल|ले जाओ|ले चलिए|चलना है|चलो|चलें|चलते हैं|चलिए|जाना है|जाना|जाऊं|पहुंचना है|पहुंचा दो|पहुंचाओ|(?:जाने का |का )?रास्ता(?: बताओ| दिखाओ| बता दो| दिखा दो| क्या है)?|नेविगेट(?: करो| कर दो)?|डायरेक्शन(?: दिखाओ| दो| बताओ)?)(?: यार| भाई| प्लीज| मुझे| है)* $";
pub const TOWARD: &str = " (?:navigate to|take me to|drive to|drive me to|directions to|route to|go to|get to|get me to|way to|head to|नेविगेट टू|नेविगेट तो|नेविगेट करो|नेविगेट करोड|टेक मी टू|टेक मी तो|गो टू|ड्राइव टू) (?:the |द )?(.+?)(?: please| now| प्लीज)? $";
pub const NOT_A_PLACE: &str = "सो|सोने|भूल|जल्दी|धीरे|सब|तुम|आप|वो|वह|आगे|पीछे|ऊपर|नीचे|बाहर|अंदर|यहां|वहां|कहां|साथ|क्या|कब|क्यों|कैसे|नहीं|अच्छा|ठीक|हो|आ|मर|उठ|बैठ|कल|परसों|बाद|मिल|it|that|this|him|her|them|sleep|स्लीप|चूत|चूतिया|लंड|गांड|चोद|nigger|fuck|fucking|dick|bed|[^ ]+ने";
pub const YOUTUBE: &str = "यूट्यूब|यू ट्यूब|youtube|you tube";
pub const FROM: &str = "अआइईउऊऋएऐओऔऑकखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहािीुूृेैोौॉंः";
pub const TO: &str = "a aa i ee u oo ri e ai o au o k kh g gh n ch chh j jh n t th d dh n t th d dh n p ph b bh m y r l v sh sh s h aa i ee u oo ri e ai o au o n h";

/// Exact sentences. The first match wins, so longer sentences come before the words inside them.
pub const SAY: &[(&str, &[&str])] = &[
    ("previous", &["go back to the last track", "go back to the last song", "previous song", "last song", "previous track", "last track", "previous"]),
    ("cancel", &["never mind", "cancel", "go back", "close this"]),
    ("help", &["what can you do", "what can i say", "help"]),
    ("carplay", &["open car play", "start car play", "connect my phone", "connect my i phone", "car play"]),
    ("timer off", &["stop the parking timer", "stop parking timer"]),
    ("timer", &["start the parking timer", "start parking timer", "parking timer"]),
    ("parking", &["find parking", "find me parking", "nearest parking", "where can i park"]),
    ("fuel", &["find a petrol pump", "nearest petrol pump", "petrol pump", "petrol station", "find fuel", "fuel station", "i need petrol", "i need fuel"]),
    ("home", &["take me home", "drive home", "navigate home", "go home", "navigate to home"]),
    ("work", &["take me to work", "navigate to work", "go to work", "take me to the office", "take me to office", "go to office"]),
    ("unmute", &["sound on", "unmute", "turn the sound on"]),
    ("mute", &["mute", "be quiet", "sound off", "turn the sound off"]),
    ("louder", &["volume up", "louder", "turn it up", "increase the volume", "increase volume"]),
    ("quieter", &["volume down", "quieter", "softer", "turn it down", "reduce the volume", "reduce volume", "decrease volume"]),
    ("next", &["next song", "skip this song", "next track", "change the song", "skip", "next"]),
    ("pause", &["pause the music", "stop the music", "pause music", "stop music", "pause"]),
    ("play", &["play some music", "play music", "play the music", "resume music", "resume", "play"]),
    ("air", &["how is the air quality", "what is the air quality", "how is the air", "air quality", "pollution"]),
    ("weather", &["how is the weather", "what is the weather", "will it rain", "how hot is it", "weather", "temperature"]),
    ("time", &["what time is it", "what is the time", "tell me the time"]),
    ("speed", &["how fast am i going", "what is my speed", "my speed"]),
    ("trip", &["how far have i driven", "how far did i drive", "distance today"]),
    ("dark", &["dark mode", "night mode", "make it dark"]),
    ("light", &["light mode", "day mode", "make it bright"]),
    ("apps", &["show all apps", "all apps", "show my apps"]),
    ("settings", &["open settings", "settings"]),
];

/// Not the only sentences that work: a second guess for short ones that free listening got wrong. It counts only when one of them was heard exactly.
pub const COMMON: &[&str] = &[
        "गाना बदलो", "अगला गाना", "नेक्स्ट सांग", "नेक्स्ट गाना लगाओ", "गाना चेंज करो", "पिछला गाना", "प्रीवियस सांग", "लास्ट सांग",
        "गाना चलाओ", "म्यूजिक चलाओ", "प्ले म्यूजिक", "प्ले सांग", "म्यूजिक बंद करो", "गाना बंद करो", "गाना रोको", "स्टॉप म्यूजिक",
        "पॉज म्यूजिक", "वॉल्यूम बढ़ाओ", "आवाज बढ़ाओ", "आवाज तेज करो", "वॉल्यूम अप", "वॉल्यूम कम करो", "आवाज कम करो", "आवाज धीमी करो",
        "वॉल्यूम डाउन", "म्यूट करो", "म्यूट कर दो", "आवाज बंद करो", "आवाज चालू करो", "घर चलो", "घर ले चलो", "टेक मी होम",
        "गो होम", "ऑफिस चलो", "ऑफिस ले चलो", "टेक मी टू ऑफिस", "पेट्रोल पंप ढूंढो", "पेट्रोल पंप कहां है", "पेट्रोल भरवाना है", "सीएनजी पंप ढूंढो",
        "पार्किंग कहां है", "पार्किंग ढूंढो", "पार्किंग टाइमर चालू करो", "टाइमर बंद करो", "रेडियो चलाओ", "रेडियो खोलो", "ओपन रेडियो", "वीडियो चलाओ",
        "ओपन वीडियो", "कार प्ले खोलो", "कार प्ले चलाओ", "ओपन कार प्ले", "मैप खोलो", "ओपन मैप्स", "यूट्यूब खोलो", "ओपन यूट्यूब",
        "सेटिंग खोलो", "ओपन सेटिंग", "स्क्रीन डार्क करो", "डार्क मोड", "नाइट मोड", "लाइट मोड", "स्क्रीन लाइट करो", "मौसम कैसा है",
        "आज मौसम कैसा है", "बारिश होगी क्या", "टाइम क्या हुआ है", "कितने बजे हैं", "टाइम बताओ", "हेल्प", "कैंसिल", "रहने दो",
];
