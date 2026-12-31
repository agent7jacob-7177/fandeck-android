# Signature moments: the approved demo

Approved on 2026-12-31. The rules are in `docs/CARD_FEEL.md`, section 5; this folder is the source of the sounds and the exact motion.

- `sounds.py` makes the three sounds with numpy and scipy (`siuuu`, `night`, `silencer`). In the app they are `crowd_siuuu`, `bedtime_notes` and `stomps_hush`: 24 kHz, lowered by a factor of 0.72, the level in the demo. New sounds are made the same way, at a similar loudness.
- `demo.html` draws any moment of the demo with `draw(t)`; its numbers are pixels at density 2.625. `SC` has the scenes, the easing curves are those of `OverlaySpec`.
- `prep.py`, `shoot.py` and `mix.py` cut the emulator screenshots, render the frames and mix the sound. The screenshots and the video show players' photos and are not in the repository.
