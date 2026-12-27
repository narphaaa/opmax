# How Opmax should feel

The rules behind the Android app's own screens (Today, Body, Workouts, History, What helps you, Last week,
Settings). If a change breaks one of these, the change is wrong, however clever it is.

## Why people stop using a tracker

Studies of people who gave theirs up keep finding the same reasons: they had learnt all they were going to learn
from it, it got boring, or it was more hassle than it was worth. About a third stop within six months. So the job
is not to nag. It is to keep having something new and true to say, and to ask for almost nothing back.

## The rules

1. **One big thing first.** Today opens with one sentence and one picture. Everything else is below it.
2. **It fits the time of day.** Last night in the morning. From four hours before bed, when to be asleep by.
3. **It gets better the longer you wear it.** See the next part.
4. **A number always says what it is measured against.** Every bar has its own number and name, every line is
   labelled, and there are seven bars at most.
5. **If you can tap it, it looks like it.** Rows and cards that open something have an arrow.
6. **Small print stays small.** Two lines, and the rest when you tap.
7. **Nobody gets told off.** A missed day is a gap, not a failure. A bad night is one night.

## What keeps it worth opening

| Where | What it does | When it speaks |
| --- | --- | --- |
| The note on Today | One thing worth knowing: a best in weeks, a big bounce back, a slow change, a round number of nights | Only when it is true today. Otherwise it isn't there |
| Any of these yesterday? | One tap a morning for the things you choose to track | Until you answer. It can be switched off |
| What helps you | Your average recovery with and without each thing, plus late nights, hard days, weekends and reaching your sleep goal, which need no answers at all | After 5 nights with it and 5 without |
| Last week | One page: sleep, recovery, activity, the best day and one thing to try | On Today from Monday to Wednesday, in History always |
| Widgets | Sleep, recovery and activity on the home screen, in your theme | Always |
| Morning message | Last night in one line | Off until you switch it on |

## Honest numbers

Ten or so habits are compared at once, so by luck alone one of them would often look important. Something is only
called "helps" or "hurts" when all three are true:

- at least 5 nights with it and 5 without
- at least 3 points of recovery between them
- less than a 1 in 100 chance that it is luck

With too few nights the page says "Still learning" and how many it has. With enough nights but a gap that could be luck, it says "Not sure yet" and shows both numbers. It also says that a pattern doesn't prove one
thing causes the other. The code is in `ui/LearnLogic.kt` and the tests in `LearnLogicTest.kt`.

## Left out on purpose

- **Daily streaks.** They work until the day they break, and then people quit. There is a count of good weeks, shown
  only while it is going.
- **Badges, points and leaderboards.** They reward opening the app instead of sleeping.
- **"You haven't opened Opmax today."** No message is ever sent just to get someone back.
- **Alarming red for one bad night.** Worrying about sleep makes sleep worse.
- **"Do more of this" about a bad habit.** Opmax never asks for more nights with alcohol to finish a comparison.

## Settings

One short list, most used first, and each row opens its own page (`ui/SettingsList.kt`). A new setting goes on the
page where someone would look for it. If only a tester would want it, it goes under Advanced. `SettingsPageTest`
fails if a page can't be reached or has nothing on it.
