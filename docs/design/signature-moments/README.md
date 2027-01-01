# Signature moments: the approved demo

Approved on 2026-12-31. The rules are in `docs/CARD_FEEL.md`, section 5; this folder is the source of the sounds and the exact motion.

- `sounds.py` makes the sounds without a crowd with numpy and scipy, one function each. The three of the demo
  (`siuuu`, `night`, `silencer`) are written to `snd/`; `night` and `silencer` are `bedtime_notes` and `stomps_hush`
  in the app: 24 kHz, lowered by a factor of 0.72, the level in the demo. Their files in the app are the approved
  ones: do not replace them. The other functions write straight into the app's folder, 24 kHz, at -21.9 LUFS. The
  words of the shouts are defined here too.
- `demo.html` draws any moment of the demo with `draw(t)`; its numbers are pixels at density 2.625. `SC` has the scenes, the easing curves are those of `OverlaySpec`.
- `prep.py`, `shoot.py` and `mix.py` cut the emulator screenshots, render the frames and mix the sound. The screenshots and the video show players' photos and are not in the repository.
- `crowds.py` makes the eleven sounds with a crowd (`crowd_*`, `cheer_thump`, `leap_land`), approved on 2027-01-01; it replaces the crowds of `sounds.py`, `crowd_siuuu` of the demo included. Ten lead fans have a track each, with an own pitch (98 to 385 Hz), mouth, hoarseness and distance; more fans, a far stadium and claps are behind them. The consonants stay nearly together, because the word is lost otherwise; the last vowel ends raggedly. `python crowds.py crowd_vamos` renders one of them again.
