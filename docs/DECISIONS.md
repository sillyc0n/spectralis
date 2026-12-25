# Decisions

**1. Few modules, not thirteen.** Three rules need compiler enforcement: physics knows nothing of lessons or
Android, lessons know nothing of Android, and storage knows nothing of UI. More modules would cost build time and enforce nothing new.

**2. Compose Canvas for the bench.** It is a 2D scene of a few hundred lines. OpenGL ES would add shaders,
context loss and text rendering for no visible gain. `BenchRenderer` keeps it replaceable. *Revisit if* a
mid-range phone misses 60 fps with M5's dispersed beams.

**3. API 26 minimum, API 37 target.** 26 gives adaptive icons without fallbacks. `compileSdk` is 37.2 because
the current Compose libraries require it.

**4. 2D physics in SI doubles.** One unit system prevents conversion bugs. 2D matches what players see and
manipulate; its limits are listed in PHYSICS_MODEL.md.

**5. Stored JSON has its own types.** Refactoring `:optics` can't corrupt saved work, at the cost of a small
mapping layer.

**6. Scenes as JSON in Room, not a table per component.** Scenes are always read and written whole, and
the same format will serve levels.

**7. No dependency injection framework.** `SpectralisApplication` creates two objects.

**8. A menu, not a bottom bar.** The bench needs the full screen. It always lists all five sections;
those without content say so.

**9. No fake light.** Every beam on screen is a segment from the tracer. Colour and glow are display only.

**10. The Gradle wrapper is pinned by SHA-256.** URL validation is off because its short timeout failed on the
redirect to GitHub; the checksum is the stronger check.

**11. Trace on the main thread, once per change.** Work is capped by the tracer's limits. *Revisit* if M5's many
wavelengths make dragging stutter.

**12. The laboratory is the bench.** It fills the screen. A + button adds parts; a small bar with one slider and
Remove appears only while a part is selected; everything else is in the ⋮ menu. Parts turn in whole degrees by a
ring that can be grabbed anywhere, because a single handle was small and could end up off screen. The 25 mm grid
shows only while a part is being moved. Screen readers get turning as actions on the bench.

**13. Realistic drawing, honest light.** Parts are shaded and shadowed under one fixed room light, but each outline is
exactly the housing that blocks light. Bloom and landing spots are decoration on traced beams and add no paths.
Everything is drawn with gradients, so there are no image files and it stays sharp at any zoom.

**14. Lesson files are Java resources in `:learning`,** not Android assets, so plain unit tests play exactly the files
that ship.

**15. Only the first guess is made in the dark.** Otherwise "predict" is just steering by eye. After a miss the light
stays on and the player steers to the target. Until Milestone 6 every new try was dark again, and a player found
that impossible to finish.

**16. Database version 2** adds progress by automatic migration; a device test starts from a real version 1 file.

**17. Every boundary splits the ray.** Showing the faint reflections is honest and lets all power be accounted for.
Beams below 1/2500 of their source's power (1/200 for one colour of a spectrum) are traced but not drawn.

**18. The medium is found by position, not by counting entries and exits.** Counting breaks when parts touch,
overlap, or contain the laser.

**19. White light is traced as 31 separate wavelengths** and drawn as one beam wherever they share a path. The
engine knows nothing of screen colours; mixing happens in `Beams` and `mixedColour`, in the app.

**20. Flint glass was added because ordinary glass spreads colours by about 1°,** too little to see on a phone.
Exaggerating the dispersion of ordinary glass instead would have been false.

**21. Light is drawn as one triangle mesh** on Android 10 and later. On a phone the limit was the number of commands,
not the number of pixels. Older versions can't draw meshes in hardware and keep the plain path.

**22. A round of review is an ordinary lesson** put together from the questions that are due, so it needs no second
player, screen or set of rules.

**23. Database version 3** adds memories by automatic migration.

**24. Turning targets are at least 2° wide,** checked by a test, unless the bench displays the exact angle asked for.
Playing by tapping known answers had hidden targets that were too narrow for a finger.

**25. A project is the laboratory with rules,** not a new mode. The same view model, bench and controls take a
`BenchRules`. Finished projects are stored beside finished lessons under `project/<id>`, so the database is unchanged.

**26. Every project ships with a proven design in its tests,** including one degree of error in any part, and with
careless designs that must fail for the reason the text gives.

**27. In a project nothing covers the bench on a tall screen.** Requirements sit above it and controls below, both at
a constant height, because selecting a part happens in the middle of a drag and the bench must not move then.

**28. The app is SPECTRALIS, id `com.spectralis.app`.** It began as Photon Lab, `com.photonlab.app`. Android treats the
new id as another app, so progress in the old one stays there. The id can't change after a store release.

**29. Releases are built and signed on GitHub from a version tag,** with a key of their own. The version comes from the
tag only. Gradle never sees the key: a separate step signs the finished file. Builds signed with a debug key can't be
updated by a release and must be uninstalled first.

**30. Waves have their own bench.** Slits a few micrometres wide and mirrors a few centimetres wide don't fit on one
picture, and a wave simulation of the whole bench would need about 10¹² points. Showing interference by a trick in
the ray tracer would have been false.

**31. The field is summed, not stepped through time.** The sum over a slit is the difference of two stored running
sums, so moving a slider costs a few milliseconds. Time stepping would need a warm-up after every change.

**32. The picture and the screen share directions.** The strip shows just the part of the screen that the right edge of
the picture points at, so bright directions meet bright lines.

**33. `--serial` is handled by `gradlew`,** which sets `ANDROID_SERIAL`. The Android plugin's tasks have no such option
and Gradle won't let another type of task take their name. An upgrade of the wrapper writes `gradlew` anew, so that part
must be put back then.

**34. Wave setups are saved in the table of experiments,** under `waves/…`, with a format of their own. A new table would
have needed a new database version for four numbers.

**35. Specifications came from a search with the engine,** not from guesses: list what works, then set limits that leave
several designs but not the careless ones. The search dropped one idea, an even split at a steep angle, because the
blocks are too short for it.

**36. Projects have several hints, and the last gives a design away.** One vague hint left a player stuck on *Watch the
beam*, where a block as it comes is too thick at every angle. `ProjectTest` checks that the settings in the hints work.

**37. A ray that meets a corner is halved.** Moving the lamps off the grid would have hidden the fault in some scenes; the
laboratory lets parts be put anywhere, so it is solved in the engine.

**38. The bench says why light stays white.** A prism at 0° or of diamond only reflects light inside itself, and white light
leaves white. That is right, but it looked like a fault. So in projects with white light a new prism comes turned to
65°, where glass and flint both spread colours, and a line above the bench says what the prism does (`prismEffect`).

**39. A lens is two circles of glass, not an ideal element.** An ideal lens would have been a few lines, but it would bend
rays by decree. This way the curve, the glass and the colour all matter as they really do, and outer rays miss the focus.

**40. Lens lessons use a rail.** Moving freely, a player would have to find the axis as well as the distance. On a rail only
the distance is left, which is what the lesson is about, and two buttons can do what a drag does.

**41. The bench doesn't draw the faint reflections of ray boxes and point lamps.** Five rays leave over twenty of them at one
lens. They are still calculated, and they still count in every reading.

**42. Every slider and angle also has − and + buttons.** A finger can't hit one millimetre or one degree on a small screen. A
tap is one unit, the same as the last digit shown, and holding repeats it. In a narrow panel they sit above the slider.
