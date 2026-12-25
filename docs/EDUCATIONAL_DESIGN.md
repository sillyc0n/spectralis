# Educational design

Three chapters are implemented: twelve lessons, written for about age 12 and up.

## Each phenomenon has three stages

1. **Discover:** play with it; no prior knowledge needed.
2. **Understand:** overlays and an explanation of what was just seen.
3. **Master:** predict, measure, calculate.

An equation appears only once it answers a question the player has already met.

## Competencies

Observation, Explanation and Prediction are recorded separately for each concept.

- Solving a puzzle is evidence of none of them by itself; trial and error can solve puzzles.
- Observation: identify what happened. Explanation: choose or build the reason.
  Prediction: commit to an answer *before* light is switched on.
- Lagging in mathematics never locks the physics path.

## Honesty

Idealised behaviour is labelled in the app. The laboratory never draws a beam the engine didn't compute.

## The reflection chapter

| Lesson | Teaches | Help on the bench |
|---|---|---|
| Straight lines | light travels straight | none |
| Steer the beam | incident and reflected rays | none |
| The normal | what angles are measured from | normal |
| Measure the angles | angle of reflection = angle of incidence | normal and angles |
| Predict | setting a mirror before seeing the light | none until the light is on |

## The refraction chapter

| Lesson | Teaches | Help on the bench |
|---|---|---|
| Into glass | light bends because it slows down | none, then normal |
| How much it bends | refractive index; Snell's law named, not required | normal and angles |
| Trapped light | critical angle and total internal reflection | normal and angles |
| A mirror made of glass | using the critical angle | none, then normal and angles |

Numbers quoted in the text are checked against the engine by a test.

## The colour chapter

| Lesson | Teaches | Help on the bench |
|---|---|---|
| Inside white light | order of the spectrum; why colours separate | none |
| Can it split again? | colours come from the light, not from the prism | none |
| Pick a colour | choosing a wavelength; comparing two glasses | none |

## Help that adapts

- Every wrong option has its own explanation, aimed at the idea that makes it tempting.
- A missed prediction leaves the light on, so the player can always steer to the end. Only the first guess counts.
- "Do" and "predict" steps have two hints. A miss reveals the first, and each tap on Hint the next; the second names
  the setting. A test checks that those settings work.
- Help never lowers a score by itself; only a wrong first answer does.

## Review and mastery

- Each lesson has two review questions that don't appear in the lesson. The first comes a day after it is finished.
- Right first time: the wait grows to 3, 7, 21, then 60 days. Wrong: back to one day.
- A round has at most five questions, longest overdue first.
- A lesson is **remembered** when both of its questions were right first time twice in a row, which takes at least
  two separate days. A later wrong answer takes this away again.
- Many questions are asked in the dark. The light comes on after the right answer, so the bench confirms it.

The waits follow the general finding that spaced recall lasts longer than repetition in one sitting. The exact
numbers are our choice and haven't been tested with players.

## How answers count

- `ask` and `predict` steps count, each towards one competency, in lessons and in reviews.
- Repeating a lesson can improve an answer but not worsen it. A review answer always replaces the one before.
- A wrong answer never blocks the way, and no lesson is locked.
