"""The pretend strap has to keep history until it is acknowledged, or it can't show the app losing any."""

import asyncio
import struct
import unittest

from fake_strap import RECORD_5, Flash, Strap, frame, history_record, unframe

START = 1_700_000_000


def command(cmd, body=b"", seq=1):
    return frame(bytes([35, seq, cmd]) + body)


def ack(cursor):
    return command(23, b"\x01" + struct.pack("<II", cursor, 1))


class FakeStrapTest(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        self.sent = []

    def strap(self, seconds=100, chunk=50):
        async def send(channel, data):
            self.sent.append((channel, data))
        return Strap(Flash(START, START + seconds, chunk), send)

    async def settle(self):
        for _ in range(500):
            await asyncio.sleep(0)

    def records(self):
        return [struct.unpack("<I", d[11:15])[0] for c, d in self.sent if c == "data" and d[4] == 47]

    def kinds(self):
        return [d[6] for c, d in self.sent if c == "data" and d[4] == 49]

    def cursors(self):
        return [struct.unpack("<I", d[17:21])[0] for c, d in self.sent if c == "data" and d[4] == 49 and d[6] == 2]

    async def test_hands_over_everything_once_acknowledged(self):
        strap = self.strap()
        await strap.on_command(command(22))
        while 3 not in self.kinds():
            await self.settle()
            if strap.flash.next_chunk():
                await strap.on_command(ack(self.cursors()[-1]))
        self.assertEqual(self.records(), list(range(START, START + 100)))
        self.assertEqual(self.kinds(), [1, 2, 2, 3])
        self.assertIsNone(strap.flash.next_chunk())

    async def test_an_unacknowledged_chunk_is_sent_again_after_a_drop(self):
        strap = self.strap()
        await strap.on_command(command(22))
        await self.settle()
        strap.reset_link()
        await strap.on_command(command(22))
        await self.settle()
        self.assertEqual(self.records(), list(range(START, START + 50)) * 2)
        self.assertEqual(strap.flash.start, START)

    async def test_the_wrong_acknowledgement_forgets_nothing(self):
        strap = self.strap()
        await strap.on_command(ack(START + 77))
        self.assertEqual((strap.flash.start, strap.bad_acks), (START, 1))

    async def test_a_damaged_command_is_ignored(self):
        strap = self.strap()
        damaged = bytearray(ack(START + 50))
        damaged[9] ^= 1
        await strap.on_command(bytes(damaged))
        self.assertEqual((strap.flash.start, self.sent), (START, []))

    async def test_silent_after(self):
        strap = self.strap()
        strap.faults.silent_after = 1
        await strap.on_command(command(22))
        await self.settle()
        await strap.on_command(ack(START + 50))
        await self.settle()
        self.assertEqual(self.records(), list(range(START, START + 50)))
        self.assertNotIn(3, self.kinds())

    async def test_never_start_accepts_the_request_and_sends_nothing(self):
        strap = self.strap()
        strap.faults.never_start = True
        await strap.on_command(command(22))
        await self.settle()
        self.assertEqual([c for c, _ in self.sent], ["cmd"])

    async def test_repeat_chunk_never_moves_on(self):
        strap = self.strap()
        strap.faults.repeat_chunk, strap.faults.repeat_every = True, 0
        await strap.on_command(command(22))
        for _ in range(3):
            await self.settle()
            await strap.on_command(ack(START + 50))
        await self.settle()
        self.assertEqual(set(self.cursors()), {START + 50})
        self.assertGreater(len(self.cursors()), 2)
        self.assertEqual(strap.flash.start, START)
        strap.reset_link()

    async def test_lost_ack_reply_holds_the_write_open(self):
        strap = self.strap()
        strap.faults.lose_ack_reply_after = 0
        await strap.on_command(ack(START + 50))
        self.assertFalse(strap.write_gate.is_set())
        strap.reset_link()
        self.assertTrue(strap.write_gate.is_set())

    async def test_a_wrong_clock_stays_on_what_was_saved_before_it_was_set(self):
        strap = self.strap()
        strap.behind = strap.clock_behind = 3 * 86400
        await strap.on_command(command(11))
        await strap.on_command(command(10))
        await strap.on_command(command(11))
        clocks = [struct.unpack("<I", data[9:13])[0] for channel, data in self.sent if data[6] == 11]
        self.assertAlmostEqual(clocks[1] - clocks[0], 3 * 86400, delta=2)
        self.assertEqual(strap.stamp(START), START - 3 * 86400)
        self.assertEqual(strap.stamp(strap.clock_set_at), strap.clock_set_at)

    async def test_a_5_0_hands_over_everything_too(self):
        async def send(channel, data):
            self.sent.append((channel, data))
        strap = Strap(Flash(START, START + 100, 50), send, gen=5)

        def say(cmd, body=b""):
            return strap.on_command(frame(bytes([35, 1, cmd]) + body, 5))

        def ends():
            return [m for c, d in self.sent if c == "data" and (m := unframe(d, 5))[0] == 49]

        await say(22, b"\0")
        while not (ends() and ends()[-1][2] == 3):
            await self.settle()
            if strap.flash.next_chunk():
                await say(23, b"\x01" + ends()[-1][13:21])
        times = [struct.unpack("<I", d[15:19])[0] for c, d in self.sent if c == "data" and d[8] == 47]
        self.assertEqual((times, strap.bad_acks), (list(range(START, START + 100)), 0))

    async def test_a_5_0_knows_its_own_hello(self):
        strap = self.strap()
        strap.gen = 5
        await strap.on_command(bytes.fromhex("aa0108000001e67123019101363e5c8d"))
        self.assertEqual(strap.counts, {"GET_HELLO": 1})
        self.assertIn(b"WHOOP 5AG", self.sent[0][1])

    def test_5_0_frames_match_a_real_one(self):
        self.assertEqual(frame(RECORD_5[8:-4], 5), RECORD_5)

    def test_record_carries_its_own_time_and_heart_rate(self):
        record = history_record(START, 61)
        self.assertEqual((len(record), struct.unpack("<I", record[11:15])[0], record[21]), (104, START, 61))


if __name__ == "__main__":
    unittest.main()
