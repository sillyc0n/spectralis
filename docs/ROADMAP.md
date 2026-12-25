# Roadmap

- [x] **M1 Foundation:** project, menu, interactive bench, theme, persistence, tests
  - [x] Installs and launches on a physical device (Xiaomi, Android 14)
- [x] **M2 First simulation:** ray tracer, reflection, beams, receiver readings, angle overlay; turn a mirror to hit a target
- [x] **M3 First lessons:** `:learning` module, lesson format, five reflection lessons, saved progress
- [x] **M4 Refraction:** transparent blocks and prisms, Snell, Fresnel, total internal reflection, four lessons
- [x] **M5 Dispersion:** Sellmeier materials, flint glass, white lamp, spectrum, three lessons
- [x] **M6 Campaign:** chapters, review questions, hints that adapt, mastery
- [x] **M7 Engineering projects:** four specifications, limited parts, live measurement, saved designs
- [ ] **M8 Wave optics**

## Known gaps

- The simulation is steady state, so "run and pause" is a light switch in the ⋮ menu. Real pausing needs time, which
  waves bring in M8.
- Moving a part by drag has no equivalent for screen readers; turning does. *Straight lines* needs it.
- A beam that meets the exact tip of a prism goes straight on. A real beam has width and would be split by the two faces.
- Lessons are in English only. Diffuse reflection and curved mirrors, from the brief's chapter 2, are not covered.
- Judge smoothness on a real phone. On a 120 Hz phone (8 ms a frame) late frames fell from 27% to 2.7% once light was
  drawn as one mesh. Emulators run at 60 Hz and hid the problem.

## Open questions

- Languages beyond English (all text is already in `strings.xml`).
- Target age group, which sets the reading level of lessons.
- Audio.
