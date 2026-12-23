"""A pretend WHOOP 4.0 or 5.0 for testing the Android app's syncing on an emulator.

It advertises, pairs, answers the commands the app sends and hands over saved history the way a strap does:
a chunk is only forgotten once the app acknowledges it. It can also misbehave on request, which a real strap
will not do on cue. Control it with one-line commands on a TCP port (see README.md). It is not a full strap:
anything the app does not need for connecting and syncing is ignored.

The message layouts come from docs/PROTOCOL_WHOOP4.md, docs/PROTOCOL_WHOOP5.md and docs/PROTOCOL_TRANSPORT.md.
The history records are the real worn ones already used as test vectors (v24 in decoder_oracle.json for the 4.0,
v18 in Whoop5HistoricalTests.swift for the 5.0), with time and heart rate replaced.
"""

import argparse
import asyncio
import json
import pathlib
import struct
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent.parent / "linux-capture"))
from whoop_frame import crc8, crc16_modbus, crc32  # noqa: E402

RECORD = bytes.fromhex(
    "aa6400a12f18054c1c0a023ed0266a5037805418016d022b0234020000000000006b07ff0085593c1f65cebed7b3e63eb85a5f3f"
    "000080401f65cebed7b3e63eb85a5f3f500264025d03640229014009010c020c00000000000f0001c4020000000000008fdeb278"
)
RECORD_5 = bytes.fromhex(
    "aa01740001003fb12f1280733d8401b69f266a66460066025a0265020000000000007b0a8d656463ff0012163cf6a439bf2924fd3e"
    "d763fe3e3200aa000000000000000000f7000901f10b0007010c020c0000000000000000000000000000000000000000000000010065"
    "6f1e1e0000009d61a7c00000003e862817"
)


def uuids(gen: int) -> list[str]:
    """The service, the command write, then command replies, events and data. A 5.0 has one channel more."""
    head, tail = ("6108000", "-8d6d-82b8-614a-1c8cb0f8dcc6") if gen == 4 else ("fd4b000", "-cce1-4033-93ce-002d5875f58a")
    return [head + n + tail for n in ("12345" if gen == 4 else "123457")]


CMD_NAMES = {3: "TOGGLE_REALTIME_HR", 7: "REPORT_VERSION_INFO", 10: "SET_CLOCK", 11: "GET_CLOCK",
             20: "ABORT_HISTORY", 22: "SEND_HISTORY", 23: "HISTORY_ACK", 26: "GET_BATTERY",
             34: "GET_DATA_RANGE", 35: "GET_HELLO", 63: "SEND_RAW", 145: "GET_HELLO"}
SUCCESS, PENDING = 1, 2


def frame(inner: bytes, gen: int = 4) -> bytes:
    """Wrap type+seq+body in the envelope. Inside it both straps speak nearly the same."""
    if gen == 5:
        inner += bytes(-len(inner) % 4)
        head = b"\xaa\x01" + struct.pack("<H", len(inner) + 4) + b"\x01\x00"
        return head + struct.pack("<H", crc16_modbus(head)) + inner + struct.pack("<I", crc32(inner))
    length = struct.pack("<H", len(inner) + 4)
    return b"\xaa" + length + bytes([crc8(length)]) + inner + struct.pack("<I", crc32(inner))


def unframe(data: bytes, gen: int = 4) -> bytes | None:
    """What frame() wrapped, or None if it was damaged on the way."""
    start = 4 if gen == 4 else 8
    if len(data) < start + 7 or data[0] != 0xAA or crc32(data[start:-4]) != struct.unpack("<I", data[-4:])[0]:
        return None
    return data[start:-4]


def history_record(unix: int, bpm: int, gen: int = 4) -> bytes:
    body = bytearray(RECORD[4:-4] if gen == 4 else RECORD_5[8:-4])
    body[7:11] = struct.pack("<I", unix)
    if gen == 4:
        body[17] = bpm
    else:
        body[3:7] = struct.pack("<I", unix & 0xFFFFFF)  # counts up by one per record
        body[14] = body[29] = bpm
    return frame(bytes(body), gen)


def metadata(kind: int, unix: int = 0, cursor: int = 0, gen: int = 4) -> bytes:
    """HISTORY_START (1), HISTORY_END (2) or HISTORY_COMPLETE (3)."""
    return frame(bytes([49, 0, kind]) + struct.pack("<IHIII", unix, 0, 0, cursor, 1), gen)


class Flash:
    """What the strap has saved: one record a second, forgotten only when acknowledged."""

    def __init__(self, start: int, end: int, chunk: int):
        self.first = start
        self.start, self.end, self.chunk = start, end, chunk

    def next_chunk(self):
        """(cursor, seconds) of the oldest unacknowledged chunk, or None. The cursor is its last second."""
        stop = min(self.start + self.chunk, self.end)
        return (stop, range(self.start, stop)) if stop > self.start else None

    def acknowledge(self, cursor: int) -> bool:
        expected = self.next_chunk()
        if expected is None or expected[0] != cursor:
            return False
        self.start = cursor
        return True


class Faults:
    """Ways to misbehave. All off by default."""

    def __init__(self):
        self.silent_after = None        # stop sending history after N more chunks, keep sending events
        self.never_start = False        # accept the history request, then send only events
        self.lose_ack_reply_after = None  # stop answering writes after N more acknowledgements
        self.chunk_seconds = 0.0        # spread each chunk over this long
        self.repeat_chunk = False       # take the acknowledgement but send the same chunk again
        self.repeat_every = 5.0

    def clear(self):
        self.__init__()


class Strap:
    """Protocol only: takes command frames, returns what to send. No Bluetooth, so it can be unit tested."""

    def __init__(self, flash: Flash, send, log=lambda *_: None, clock_behind: int = 0, gen: int = 4):
        self.gen = gen
        self.flash, self.faults, self.send, self.log = flash, Faults(), send, log
        self.task = None
        self.acked = asyncio.Event()
        self.write_gate = asyncio.Event()
        self.write_gate.set()
        self.counts = {}
        self.chunks_sent = self.acks = self.bad_acks = 0
        self.clock_behind = clock_behind   # until SET_CLOCK
        self.behind = clock_behind         # what was saved before that keeps the wrong time
        self.clock_set_at = None

    def reset_link(self):
        if self.task:
            self.task.cancel()
        self.task = None
        self.write_gate.set()

    def stamp(self, second: int) -> int:
        """The time a saved second carries."""
        return second if self.clock_set_at is not None and second >= self.clock_set_at else second - self.behind

    async def reply(self, seq: int, cmd: int, result: int, body: bytes = b""):
        await self.send("cmd", frame(bytes([36, seq, cmd, seq, result]) + body, self.gen))

    async def on_command(self, data: bytes):
        inner = unframe(data, self.gen)
        if inner is None:
            self.log("bad frame", data.hex())
            return
        seq, cmd, body = inner[1], inner[2], inner[3:]
        name = CMD_NAMES.get(cmd, str(cmd))
        self.counts[name] = self.counts.get(name, 0) + 1
        if cmd != 23:
            self.log("<-", name, body.hex())
        if cmd == 22:
            await self.reply(seq, cmd, PENDING)
            if self.task is None or self.task.done():
                self.task = asyncio.ensure_future(self.send_history())
        elif cmd == 23:
            await self.on_ack(body)
        elif cmd == 20:
            self.reset_link()
        elif cmd == 34:
            newest = max(self.flash.start, self.flash.end - 1)
            await self.reply(seq, cmd, SUCCESS, b"\x00" * 3 + struct.pack("<I", self.stamp(newest)) + b"\x00" * 36)
        elif cmd == 11:
            await self.reply(seq, cmd, SUCCESS, struct.pack("<II", int(time.time()) - self.clock_behind, 0))
        elif cmd == 10:
            if self.clock_behind:
                self.clock_behind, self.clock_set_at = 0, int(time.time())
            await self.reply(seq, cmd, SUCCESS)
        elif cmd == 26:
            await self.reply(seq, cmd, SUCCESS, struct.pack("<H", 800) if self.gen == 4 else bytes([80, 0]))
        elif cmd == 145:
            name = b"WHOOP 5AG0000001"
            await self.reply(seq, cmd, SUCCESS, (bytes(14) + name).ljust(91, b"\0") + bytes([50, 41, 1, 0]))
        else:
            await self.reply(seq, cmd, SUCCESS)

    async def on_ack(self, body: bytes):
        cursor = struct.unpack("<I", body[1:5])[0]
        if self.faults.repeat_chunk:
            self.acked.set()
        elif self.flash.acknowledge(cursor):
            self.acks += 1
            self.acked.set()
        else:
            self.bad_acks += 1
            self.log("acknowledgement for something else:", cursor)
        if self.faults.lose_ack_reply_after is not None:
            self.faults.lose_ack_reply_after -= 1
            if self.faults.lose_ack_reply_after < 0:
                self.log("no longer answering writes")
                self.write_gate.clear()

    async def send_history(self):
        if self.faults.never_start:
            self.log("history requested, sending nothing")
            return
        await self.send("data", metadata(1, int(time.time()), gen=self.gen))
        while (chunk := self.flash.next_chunk()) is not None:
            if self.faults.silent_after is not None:
                self.faults.silent_after -= 1
                if self.faults.silent_after < 0:
                    self.log("history goes silent at", chunk[0])
                    return
            cursor, seconds = chunk
            for unix in seconds:
                await self.send("data", history_record(self.stamp(unix), 50 + unix % 30, self.gen))
                await asyncio.sleep(self.faults.chunk_seconds / len(seconds))
            self.acked.clear()
            self.chunks_sent += 1
            await self.send("data", metadata(2, seconds[-1], cursor, self.gen))
            await self.acked.wait()
            if self.faults.repeat_chunk:
                await asyncio.sleep(self.faults.repeat_every)
        await self.send("data", metadata(3, int(time.time()), gen=self.gen))
        self.log("history complete")

    async def send_event(self):
        await self.send("event", frame(bytes([48, 0, 3]) + struct.pack("<BIH", 0, int(time.time()), 0) + b"\x00" * 6,
                                       self.gen))

    def status(self) -> dict:
        return {"first": self.flash.first, "oldest": self.flash.start, "newest": self.flash.end, "left": self.flash.end - self.flash.start,
                "chunks_sent": self.chunks_sent, "acks": self.acks, "bad_acks": self.bad_acks,
                "commands": self.counts}


async def serve(args):
    from bumble.core import AdvertisingData, UUID
    from bumble.device import Device, DeviceConfiguration
    from bumble.gatt import Characteristic, CharacteristicValue, Service
    from bumble.hci import Address
    from bumble.pairing import PairingConfig, PairingDelegate
    from bumble.transport import open_transport

    def log(*parts):
        print(time.strftime("%H:%M:%S"), *parts, flush=True)

    now = int(time.time())
    end = now - int(args.ends_hours_ago * 3600)
    flash = Flash(end - int(args.hours * 3600), end, args.chunk)

    async with await open_transport(args.transport) as (source, sink):
        name = args.name or ("WHOOP 4C0000001" if args.gen == 4 else "WHOOP 5AG0000001")
        # Android remembers what a paired address offers, so the two must not share one.
        address = args.address or f"C0:FF:EE:00:00:0{args.gen}"
        config = DeviceConfiguration(name=name, address=Address(address),
                                     keystore=f"JsonKeyStore:bumble:{args.keys}")
        device = Device.from_config_with_hci(config, source, sink)
        state = {"connection": None, "advertise": True}

        async def on_write(_connection, value):
            await strap.on_command(bytes(value))
            await strap.write_gate.wait()

        notify = Characteristic.Properties.NOTIFY
        service, command_id, *channel_ids = uuids(args.gen)
        command = Characteristic(command_id, Characteristic.Properties.WRITE | Characteristic.Properties.WRITE_WITHOUT_RESPONSE,
                                 Characteristic.WRITEABLE | Characteristic.WRITE_REQUIRES_ENCRYPTION,
                                 CharacteristicValue(write=on_write))
        channels = {channel: Characteristic(id, notify, Characteristic.READABLE, b"")
                    for channel, id in zip(("cmd", "event", "data", "other"), channel_ids)}
        heart = Characteristic(UUID.from_16_bits(0x2A37), notify, Characteristic.READABLE, b"")
        battery = Characteristic(UUID.from_16_bits(0x2A19), Characteristic.Properties.READ | notify,
                                 Characteristic.READABLE, bytes([80]))
        device.add_services([Service(service, [command, *channels.values()]),
                             Service(UUID.from_16_bits(0x180D), [heart]), Service(UUID.from_16_bits(0x180F), [battery])])

        async def send(channel, data):
            connection = state["connection"]
            if connection is None:
                raise asyncio.CancelledError
            size = connection.att_mtu - 3
            for i in range(0, len(data), size):
                await device.notify_subscriber(connection, channels[channel], data[i:i + size])

        strap = Strap(flash, send, log, int(args.clock_behind_days * 86400), args.gen)
        device.pairing_config_factory = lambda _c: PairingConfig(
            sc=True, mitm=False, bonding=True, identity_address_type=PairingConfig.AddressType.RANDOM,
            delegate=PairingDelegate(PairingDelegate.IoCapability.NO_OUTPUT_NO_INPUT))
        device.advertising_data = bytes(AdvertisingData([
            (AdvertisingData.FLAGS, bytes([6])),
            (AdvertisingData.COMPLETE_LIST_OF_128_BIT_SERVICE_CLASS_UUIDS, bytes(UUID(service)))]))
        device.scan_response_data = bytes(AdvertisingData([(AdvertisingData.COMPLETE_LOCAL_NAME, name.encode())]))

        async def advertise():
            if state["advertise"] and state["connection"] is None and not device.is_advertising:
                await device.start_advertising(auto_restart=False)

        def on_connection(connection):
            log("connected", connection.peer_address)
            state["connection"] = connection
            connection.on("disconnection", on_disconnection)
            connection.on("pairing", lambda *_: log("paired"))
            connection.on("pairing_failure", lambda reason: log("pairing failed", reason))

        def on_disconnection(reason):
            log("disconnected", reason)
            state["connection"] = None
            strap.reset_link()
            asyncio.ensure_future(advertise())

        device.on("connection", on_connection)
        await device.power_on()
        await advertise()
        log("ready", name, json.dumps(strap.status()))

        async def heartbeat():
            while True:
                await asyncio.sleep(1)
                flash.end = max(flash.end, int(time.time()) if args.recording else flash.end)
                if (connection := state["connection"]) and args.live:
                    try:
                        await device.notify_subscriber(connection, heart, bytes([0, 60 + int(time.time()) % 8]))
                        if int(time.time()) % args.event_every == 0:
                            await strap.send_event()
                    except (asyncio.CancelledError, Exception):  # the link went away mid-send
                        pass

        async def control(reader, writer):
            while line := (await reader.readline()).decode().split():
                verb, value = line[0], (line[1] if len(line) > 1 else None)
                faults, answer = strap.faults, "ok"
                if verb == "status":
                    answer = json.dumps({**strap.status(), "connected": state["connection"] is not None})
                elif verb == "good":
                    faults.clear()
                    strap.write_gate.set()
                elif verb == "silent-after":
                    faults.silent_after = int(value)
                elif verb == "never-start":
                    faults.never_start = True
                elif verb == "lose-ack-reply-after":
                    faults.lose_ack_reply_after = int(value)
                elif verb == "chunk-seconds":
                    faults.chunk_seconds = float(value)
                elif verb == "repeat-chunk":
                    faults.repeat_chunk = True
                elif verb == "live":
                    args.live = value != "off"
                elif verb == "record":
                    flash.end += int(value)
                elif verb == "drop":
                    if state["connection"]:
                        await state["connection"].disconnect()
                elif verb == "leave":
                    state["advertise"] = False
                    if state["connection"]:
                        await state["connection"].disconnect()
                    elif device.is_advertising:
                        await device.stop_advertising()
                elif verb == "return":
                    state["advertise"] = True
                    await advertise()
                else:
                    answer = "unknown command"
                if verb != "status":
                    log("control:", *line, "->", answer)
                writer.write((answer + "\n").encode())
                await writer.drain()
            writer.close()

        await asyncio.start_server(control, "127.0.0.1", args.port)
        await heartbeat()


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("--transport", default="android-netsim")
    parser.add_argument("--gen", type=int, choices=(4, 5), default=4, help="4 for a WHOOP 4.0, 5 for a 5.0")
    parser.add_argument("--name")
    parser.add_argument("--address")
    parser.add_argument("--keys", default="/tmp/fake-strap-keys.json")
    parser.add_argument("--port", type=int, default=7404)
    parser.add_argument("--hours", type=float, default=0.5, help="how much saved history to start with")
    parser.add_argument("--ends-hours-ago", type=float, default=0, help="leaves room for `record`")
    parser.add_argument("--clock-behind-days", type=float, default=0, help="wrong until the app sets it")
    parser.add_argument("--chunk", type=int, default=50, help="records per chunk")
    parser.add_argument("--event-every", type=int, default=15)
    parser.add_argument("--recording", action="store_true", help="keep saving new history while running")
    parser.add_argument("--live", action=argparse.BooleanOptionalAction, default=True)
    asyncio.run(serve(parser.parse_args()))


if __name__ == "__main__":
    main()
