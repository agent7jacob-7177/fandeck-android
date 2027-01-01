# Signature moments: the approved demo

Approved on 2026-12-31. The rules are in `docs/CARD_FEEL.md`, section 5; this folder is the source of the sounds and the exact motion.

- `sounds.py` makes all the sounds with numpy and scipy, one function each. The three of the demo (`siuuu`,
  `night`, `silencer`) are written to `snd/`; in the app they are `crowd_siuuu`, `bedtime_notes` and `stomps_hush`:
  24 kHz, lowered by a factor of 0.72, the level in the demo. Their files in the app are the approved ones: do not
  replace them. The other functions write straight into the app's folder, 24 kHz, at the loudness of `crowd_siuuu`
  (-21.9 LUFS). A shouted word is a crowd of formant-synthesised fans.
- `demo.html` draws any moment of the demo with `draw(t)`; its numbers are pixels at density 2.625. `SC` has the scenes, the easing curves are those of `OverlaySpec`.
- `prep.py`, `shoot.py` and `mix.py` cut the emulator screenshots, render the frames and mix the sound. The screenshots and the video show players' photos and are not in the repository.
