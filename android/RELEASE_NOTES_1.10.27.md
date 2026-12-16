# PRIME TRADE Android 1.10.27

Version code: 93

## Arcade visual upgrade
- Shared Canvas crystal tiles now use a deeper extruded side wall, layered bevels, a stronger contact shadow, reflective face facets and a moving glass glint. The shared renderer improves compatible block, number, memory and Tetris artwork without changing game rules.
- Every Game Zone emblem now has a subtle low-amplitude hover, tilt and orbit-light animation. The PRIME ARCADE lobby adds a rotating perspective-projected six-face prism behind its medallion.
- Chess now animates the moving piece across the perspective board with a short lifted arc and a grounded shadow. This is applied to human and computer moves.
- The existing reduced-motion preference disables the new continuous emblem motion and chess travel animation.

## Compatibility and performance
- The upgrade remains native Android Canvas / vector rendering with perspective projection and Android hardware-accelerated views. It is an enhanced 2.5D presentation, not a new full 3D engine or polygon-mesh renderer.
- Existing offline game rules, cached authorization, personal-best records and online Friendly Arena requirements are unchanged.
- CI compilation, lint, emulator checks and real-device visual review must pass before this APK is treated as release-ready.
