# Strap syncing: what we took, what we fixed, what we left

Everything here is about the Android app. Based on the original app's code at `2a1de7609` (see ATTRIBUTION.md). Every pull request was read line by line
before it was taken, and each commit keeps its author.

## Fixed here

| what went wrong | now |
|---|---|
| Slow to tap Pair: the app hung up after 7 seconds and took the question with it | waits as long as the phone does (30 seconds), then asks again |
| Pairing gave up without a word | says so, and what to tap |
| Strap off your wrist for over a day: saved nights moved to the wrong day | dated by the strap's own clock |
| Link dropped halfway through a sync: the rest waited for the 15 minute timer | goes on as soon as the strap is back |
| A slow sync was restarted every 60 seconds and never finished | left alone while records keep coming |
| Strap took the request and sent nothing: looked connected, no new nights | asked again, then reconnected |
| The same on a 5.0: "Syncing" forever, because its own events counted as history | the same |
| Another app on the phone uses the strap too: nights split between the two | Today says so |
| "Live heart rate off" was read as "newest record is from right now" | ignored |
| Strap that reconnected without a scan was treated as a 5.0 | gets its real model |
| Heart rate of 0 (not worn) counted as a reading | ignored |
| Bluetooth turned off and on again: never came back | reconnects as soon as it is on |
| Phone restarted, or killed or updated the app: nothing until you opened it | starts and reconnects by itself |
| Wrong strap clock and a dropped link: older nights lost their right date | the wrong clock is remembered until those nights are in |
| Looked for the strap once, then gave up | looks again after 30 seconds, then less often, up to every 15 minutes |
| Tapped Pair just as the time ran out: hung up anyway | the strap gets time to answer |
| A 5.0 that never finished connecting retried forever | stops, as it was meant to |
| Strap removed and added again: last night could hide behind the old one | the two are compared over that night only |

Found while reading the pull requests, not about syncing: Rest said 1% in Insights, an edited night showed no
efficiency, Stress kept loading after a failed read, scores stayed old after bad days were cleared, and Fitbit sleep
files named by date were skipped.

## When it needs you

Today shows one card, and tapping it does the fix. The notification says the same.

| card | when | tap |
|---|---|---|
| Bluetooth isn't allowed | access refused or taken away | asks, or opens settings after two refusals |
| Bluetooth is off | | turns it on |
| Your strap needs pairing again | pairing was given up | shows how |
| Another app is using your strap | it was connected before us, or a 5.0 sends history we didn't ask for | checks again |
| Connect your strap | a backup was put back, but this app has had no strap yet | looks for it |
| No new data for 2 days | newest saved reading is a day old or more | looks for the strap, or starts a new connection |
| This app was closed for 7 hours | the phone or someone closed it, and it was looking after a strap | battery settings |

"No new data" goes by the newest reading, not by the last sync. A sync can finish with nothing in it, and a 4.0 often
copies a whole night without saying it is done.

## Taken from the original app's open pull requests

| | by | what for |
|---|---|---|
| #2875 | andynilson | crash on Android 8 to 13 |
| #2909, #2910, #2911 | johannesdwicahyo | removing a strap and adding it again |
| #2750 | christophersarmiento | 5.0 labelled as a 4.0. Changed: written on every connect, not only after a scan |
| #2802 | DX23876 | reconnecting after pairing gave up |
| #2747 | UtkuDenizAltiok | damaged heart rate messages |
| #3002 | PelaGB17 | wrong clock text on a 5.0 |
| #2816, #2829 | solpxlb, kavemang | stuck history. Changed: see below |
| #2849 | goodgord | short sleep lost across a gap |
| #2649 | kavemang | early bedtimes |
| #2941, #2939, #2723 | matthiasthomas | sleep efficiency units, dates west of UTC |
| #2944 | ssthormess | sleep efficiency of the night you picked |
| #2888 | msff | slow re-scoring |
| #2705, #2725, #2706, #2776 | kavemang | speed, failed Stress reads, workout edits, deleted sleep |
| #2950 | BraedenBDev | new weight or height not used |
| #2999 | pipiche38 | battery alerts name the strap |
| #2837 | fadkeprasad | power saving was ignored by some syncs |
| #2992 | coder-kuttappan | file import |
| #2691, #2773, #2876 | kavemang, andynilson | tests |

#2829 gave a sync 60 seconds to store something, so a slow one could be restarted forever. It never got its retries
back either, and did nothing about a strap that goes silent. The deadline is now 5 minutes without anything new, the
retries come back once something is stored, and a silent strap is asked again and then reconnected.

## Taken from opmax_forge

DX23876's fork (linked in ATTRIBUTION.md) has the same licence as this app.

- `4d714ad7e`, and the strap parts of `1a8e84150` and `234d5aef5`: a subscribe that never finished left the strap
  connected all night without a sync.
- The event 34 mix-up, found in `4c29648d4`. It also dates history by the strap's clock, which we had reached on
  our own.

## Left out

| | why |
|---|---|
| #2532 | wakes the phone every 15 minutes for one message a day |
| #2598 | adds to a screen we replaced |
| #2891 | large, and can leave old scores on screen |
| #2960, #2986 | disagree with each other about skin temperature, and nobody has settled it |
| #2707 | new feature with new permissions |
| #2937 | tool upgrade with new downloads, no need yet |
| #2976 | commands sent before the 4.0 listens. The iPhone app does that, this one subscribes first |
| old imports | nights imported before #2941 keep an efficiency of 92 where 0.92 is meant. Fixing them needs a new database version, which would clash with the original app's next one. Import the file again instead |
| #957 | hides identifiers in exports. The log already does that now. The raw capture is still raw, and its header says so |
| #2751, #2753, #2913, #2915, #2977 | iPhone and Mac only |

[OpenStrap](https://github.com/OpenStrap/edge) is AGPL, which can't be mixed with this app's licence. Read, nothing copied.
zhoop changes the iPhone app's look only.

## Checking it

`Tools/fake-strap` pretends to be a WHOOP 4.0 or 5.0 for the emulator and can misbehave on request.

On a pretend 5.0. "Before" is the original syncing, watched for 3 minutes each time
(7 for the silent one).

| what we did to it | before | now |
|---|---|---|
| dropped the link halfway | still waiting | caught up in 14 s |
| walked away and came back | still waiting | 6 s |
| Bluetooth off and on | still waiting | 7 s |
| strap went silent halfway | never got that far: after the drop that starts this test it was still waiting | 58 s |
| 75 seconds per chunk | still waiting | finished, 4 min |
| restarted the phone, app not opened | not connected | 9 s |
| killed the app | 9 s | 8 s |
| strap stopped answering writes for a while | 14 s | 3 s |

Nothing was lost in any of these, before or now: the strap keeps what it hasn't handed over. "Still waiting" means the
next try was left to the 15 minute timer. A strap that refuses every request is asked six times over three connections,
and after that by the timer.

Moving from another app: back up there, put it back here, close the other app, connect. 3,900 of 3,900 readings.

Start it with a clock that is 3 days behind, drop the link three times: every reading arrives, on the right day.

Not checked: a real strap, and the iPhone app, which has none of the fixes above.
