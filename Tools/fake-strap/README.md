# Fake strap

A pretend WHOOP 4.0 or 5.0 for the Android emulator. The real app connects to it over the emulator's own Bluetooth,
pairs, and downloads saved history. It keeps every chunk until the app acknowledges it, like a real strap, so
if the app acknowledges something it didn't save, you can see it.

It's for checking syncing. It is not proof that a real strap works, and it only answers what the app needs.

## Run it

```
python3 -m venv .venv && .venv/bin/pip install bumble==0.0.236 grpcio protobuf
emulator -avd <name>                  # a Google APIs image, API 33 or newer
.venv/bin/python fake_strap.py        # half an hour of saved history
.venv/bin/python fake_strap.py --gen 5    # the same as a 5.0
```

Install the `full` build and connect from the app. Android asks to pair, sometimes only as a notification.

## Break it

One command per connection, on port 7404: `echo "silent-after 3" | nc -q1 localhost 7404`

| command | what the strap does |
|---|---|
| `status` | says what it still holds and what the app asked for |
| `silent-after N` | stops sending history after N more chunks, still looks connected |
| `never-start` | accepts the history request and sends nothing |
| `lose-ack-reply-after N` | stops answering writes after N more acknowledgements |
| `chunk-seconds S` | takes S seconds over each chunk |
| `repeat-chunk` | sends the same chunk again and again |
| `record N` | saves N more seconds of history (start with `--ends-hours-ago 24` so they aren't in the future) |
| `live on`, `live off` | heart rate and events |
| `drop` | disconnects, can be found again |
| `leave`, `return` | walks out of range, comes back |
| `good` | behaves again |

Start it with `--clock-behind-days 3 --recording` for a strap whose clock is wrong until the app sets it.

To check nothing was lost, every second from `first` up to `oldest` in `status` has been acknowledged, so it has
to be in the app's `hrSample` table.

## Tests

`python3 -m unittest test_fake_strap` (no Bluetooth or extra packages needed)
