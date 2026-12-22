package top.yeetfactory.health.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ReadinessTest {
    private val month = (1L..20).map { day(tuesday.minusDays(it), hrv = 50.0 + it % 5, resting = 55 + (it % 3).toInt()) }

    @Test fun `a normal morning scores the starting value`() {
        val ready = Readiness.of(day(tuesday, hrv = 52.0, resting = 56), month, night(tuesday, -60, 440), 480, 30, 30.0)
        assertEquals(Readiness.START, ready?.score)
    }

    @Test fun `better recovery scores higher and every point has a reason`() {
        val ready = Readiness.of(day(tuesday, hrv = 60.0, resting = 53), month, night(tuesday, -60, 360), 480, 90, 30.0)!!
        assertTrue(ready.reasons.first { it.kind == Readiness.Kind.HRV }.points > 0)
        assertTrue(ready.reasons.first { it.kind == Readiness.Kind.RESTING }.points > 0)
        assertTrue(ready.reasons.first { it.kind == Readiness.Kind.SLEEP }.points < 0)
        assertTrue(ready.reasons.first { it.kind == Readiness.Kind.LOAD }.points < 0)
        assertEquals(Readiness.START + ready.reasons.sumOf { it.points }, ready.score)
    }

    @Test fun `there is no score without enough mornings to compare with`() {
        assertNull(Readiness.of(day(tuesday, hrv = 52.0, resting = 56), month.take(4), null, 480, null, null))
    }

    @Test fun `there is no score for a night the band was off`() {
        assertNull(Readiness.of(day(tuesday), month, null, 480, 30, 30.0))
    }
}

class SleepTest {
    @Test fun `two apps writing one night count once, and stages win`() {
        val plain = night(tuesday, -70, 450, "other", stages = false)
        val staged = night(tuesday, -60, 440)
        assertEquals(listOf(staged), Sleep.distinct(listOf(plain, staged)))
    }

    @Test fun `a nap doesn't replace the night`() {
        val night = night(tuesday, -60, 440)
        val nap = night(tuesday, 840, 880)
        assertEquals(night, Sleep.main(Sleep.distinct(listOf(nap, night)))[tuesday])
    }

    @Test fun `awake time doesn't count as sleep`() {
        assertEquals(480, night(tuesday, -60, 440).asleepMinutes)
    }

    @Test fun `overlapping stages are cut and matching ones joined`() {
        val spans = listOf(StageSpan(Stage.LIGHT, 0, 600), StageSpan(Stage.LIGHT, 600, 900), StageSpan(Stage.DEEP, 800, 1200))
        assertEquals(listOf(StageSpan(Stage.LIGHT, 0, 900), StageSpan(Stage.DEEP, 900, 1200)), Sleep.tidy(spans))
    }

    @Test fun `bedtimes on both sides of midnight average correctly`() {
        val nights = listOf(-30, -20, 10, 20, 30).mapIndexed { i, start -> night(tuesday.minusDays(i.toLong()), start, 420) }
        assertEquals(10, Sleep.usualBedtime(nights, utc))
        assertEquals(420 - 480 - 15, Sleep.bedBy(nights, 480, utc))
    }
}

class WorkoutsTest {
    private val route = (0..200).map { GeoPoint(it * 10L, 12.0 + it * 0.0001, 77.0) }

    @Test fun `the same run from two apps is kept once with everything either knew`() {
        val band = Workout("a", 0, 2520, WorkoutKind.RUN, source = "band", beats = listOf(Beat(0, 120)), route = route)
        val strava = Workout("b", 30, 2500, WorkoutKind.RUN, title = "Evening run", source = "strava", distance = 7100.0)
        val run = Workouts.distinct(listOf(strava, band)).single()
        assertEquals("a", run.id)
        assertEquals("Evening run", run.title)
        assertEquals(7100.0, run.distance)
        assertEquals("band\nstrava", run.source)
    }

    @Test fun `two workouts back to back stay separate`() {
        val run = Workout("a", 0, 1800, WorkoutKind.RUN)
        val stretch = Workout("b", 1790, 2400, WorkoutKind.YOGA)
        assertEquals(2, Workouts.distinct(listOf(run, stretch)).size)
    }

    @Test fun `each kilometre is timed, and a short last one keeps its real length`() {
        val splits = Workouts.splits(route)
        // 200 steps of about 11.1 m, ten seconds each: 2.2 km at about 15 minutes a kilometre.
        assertEquals(3, splits.size)
        assertEquals(899, splits[0].seconds)
        assertEquals(0.22, splits[2].km, 0.01)
        assertEquals(splits[0].pace.toDouble(), splits[2].pace.toDouble(), 2.0)
    }

    @Test fun `the band's distance wins over the route's`() {
        assertEquals(4000.0, Workouts.covered(route, 4000.0).last(), 0.001)
    }

    @Test fun `thinning keeps the ends`() {
        val thin = Workouts.thin((0..999).toList(), 10)
        assertEquals(10, thin.size)
        assertEquals(0 to 999, thin.first() to thin.last())
    }

    @Test fun `zones count measured time only`() {
        val zones = Zones(190)
        val time = zones.seconds(listOf(Beat(0, 150), Beat(60, 150), Beat(1000, 100)))
        assertEquals(60L, time[Zone.HARD])
        assertEquals(60L, time.values.sum())
        assertEquals(Zone.PEAK, zones.of(171))
        assertEquals(zones.start(Zone.PEAK) - 1, zones.end(Zone.HARD))
    }
}

class LiveHeartTest {
    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    @Test fun `a simple packet has a heart rate and no gaps`() {
        assertEquals(HeartRatePacket(78, emptyList(), null), HeartRatePacket.parse(bytes(0x00, 78)))
    }

    @Test fun `beat gaps are read after the energy field`() {
        val packet = HeartRatePacket.parse(bytes(0x1E, 80, 1, 2, 0x00, 0x03, 0x00, 0x04))
        assertEquals(HeartRatePacket(80, listOf(0.75, 1.0), true), packet)
    }

    @Test fun `a wide heart rate and a loose band are understood`() {
        assertEquals(HeartRatePacket(260, emptyList(), false), HeartRatePacket.parse(bytes(0x05, 4, 1)))
    }

    @Test fun `a broken packet is ignored`() {
        assertNull(HeartRatePacket.parse(bytes(0x01, 78)))
        assertNull(HeartRatePacket.parse(ByteArray(0)))
    }

    @Test fun `variation ignores missed beats`() {
        val gaps = List(12) { if (it % 2 == 0) 0.80 else 0.84 }
        assertEquals(40, Beats.variation(gaps))
        assertEquals(40, Beats.variation(gaps + 1.7))
        assertNull(Beats.variation(gaps.take(5)))
    }
}

class InsightsTest {
    @Test fun `a clear difference is found`() {
        val found = Insights.compare((0..19).toList(), { (if (it % 2 == 0) 60.0 else 50.0) + it % 3 }) { it % 2 == 0 }
        assertEquals(10.0, found!!.apart, 0.5)
    }

    @Test fun `noise and small groups are not patterns`() {
        assertNull(Insights.compare((0..19).toList(), { (it * 7 % 20).toDouble() }) { it < 10 })
        assertNull(Insights.compare((0..19).toList(), { if (it < 3) 90.0 else 50.0 }) { it < 3 })
    }
}

class NoticesTest {
    private fun facts(
        hour: Int,
        last: Long? = seconds(tuesday, hour),
        resting: List<Int?> = listOf(55, 55, 55),
        sent: Set<String> = emptySet(),
        workouts: List<Workout> = emptyList(),
    ) = Notices.Facts(
        now = tuesday.atTime(hour, 0),
        zone = utc,
        on = NoticeKind.entries.toSet(),
        sent = sent,
        lastBeat = last,
        lastNight = night(tuesday, -60, 420),
        readiness = null,
        workouts = workouts,
        resting = resting,
        usualResting = Range(54.0, 55.0, 56.0),
        hasBand = true,
    )

    private fun kinds(facts: Notices.Facts) = Notices.due(facts).map { it.kind }

    @Test fun `the summary comes once in the morning`() {
        assertEquals(listOf(NoticeKind.MORNING), kinds(facts(7)))
        assertEquals(emptyList<NoticeKind>(), kinds(facts(7, sent = setOf("morning:$tuesday"))))
        assertEquals(emptyList<NoticeKind>(), kinds(facts(13)))
    }

    @Test fun `a high resting heart rate needs three days in a row`() {
        assertEquals(emptyList<NoticeKind>(), kinds(facts(13, resting = listOf(62, 62, 55))))
        assertEquals(emptyList<NoticeKind>(), kinds(facts(13, resting = listOf(62, null, 62))))
        assertEquals(listOf(NoticeKind.RESTING), kinds(facts(13, resting = listOf(62, 61, 60))))
    }

    @Test fun `a silent band is mentioned after six hours, once, and never at night`() {
        val last = seconds(tuesday, 9)
        assertEquals(emptyList<NoticeKind>(), kinds(facts(14, last)))
        assertEquals(listOf(NoticeKind.SYNC), kinds(facts(16, last)))
        assertEquals(emptyList<NoticeKind>(), kinds(facts(16, last, sent = setOf("sync:$last"))))
        assertEquals(emptyList<NoticeKind>(), kinds(facts(23, last)))
    }

    @Test fun `a band that's off at ten gets a nudge`() {
        assertEquals(listOf(NoticeKind.WEAR), kinds(facts(22, seconds(tuesday, 20))))
        assertEquals(emptyList<NoticeKind>(), kinds(facts(22)))
    }

    @Test fun `a workout that just synced gets a recap`() {
        val run = Workout("a", seconds(tuesday, 12), seconds(tuesday, 13), WorkoutKind.RUN)
        assertEquals(listOf(NoticeKind.WORKOUT), kinds(facts(14, workouts = listOf(run))))
    }
}

class FormatTest {
    private val format = Format(use24 = false, locale = Locale.US)

    @Test fun `times wrap past midnight in both clocks`() {
        assertEquals("10:58 pm", format.clock(-62))
        assertEquals("12:05 am", format.clock(5))
        assertEquals("22:58", Format(true, locale = Locale.US).clock(-62))
        assertEquals("12 pm", format.hour(12))
        assertEquals("12 am", format.hour(24))
    }

    @Test fun `numbers read naturally`() {
        assertEquals("11,284", format.number(11284))
        assertEquals("7h 05m", format.span(425))
        assertEquals("24 min", format.span(24))
        assertEquals("1:04:10", format.stopwatch(3850))
        assertEquals("−0.2", format.signed(-0.2, 1))
        assertEquals("0.0", format.signed(-0.04, 1))
        assertEquals("4 min ago", format.ago(250))
        assertEquals("9:39", Format(false, miles = true, locale = Locale.US).pace(360.0))
    }
}

class HealthTest {
    private val days = (0L..29).map { day(tuesday.minusDays(it), hrv = 50.0 + it % 4, resting = 55, steps = 4000 + (it * 100).toInt()) }
    private val nights = (0L..29).map { night(tuesday.minusDays(it), -60, 440) }
    private val health = Health(tuesday.atTime(17, 40), utc, Settings(), days, nights, emptyList(), emptyList())

    @Test fun `today is compared with the days before it`() {
        assertEquals(60, health.usualHeart.middle(100))
        assertNotNull(health.range(Signal.HRV))
        assertNotNull(health.readiness(tuesday))
        assertNull(health.readiness(tuesday.minusDays(29)))
    }

    @Test fun `weeks before the data began are left out`() {
        val weeks = health.weeks()
        assertEquals(5, weeks.size)
        assertEquals(55.0, weeks.last().resting!!, 0.0)
        assertEquals(480, weeks.last().sleep)
    }

    @Test fun `the goal is reached in the slot where the steps add up`() {
        val walked =
            health.day(tuesday).copy(
                steps =
                    IntArray(SLOTS).also {
                        it[100] = 6000
                        it[200] = 5000
                    },
            )
        val moved = Health(tuesday.atTime(20, 0), utc, Settings(), listOf(walked), emptyList(), emptyList(), emptyList())
        assertEquals(200, moved.goalSlot(tuesday))
        assertNull(health.goalSlot(tuesday))
    }

    @Test fun `active minutes need a raised heart rate, or brisk steps without one`() {
        val zones = Zones(190)
        val run = Day(tuesday, heart = IntArray(SLOTS).also { it.fill(150, 100, 106) })
        val walk = Day(tuesday, steps = IntArray(SLOTS).also { it.fill(520, 100, 104) })
        assertEquals(30, Active.minutes(run, zones))
        assertEquals(20, Active.minutes(walk, zones))
    }
}

class PulseTest {
    @Test fun `real gaps place the beats, and guessed ones aren't shown as real`() {
        val pulse = Pulse(0.0)
        pulse.hear(75, listOf(0.8, 0.9))
        assertEquals(1, pulse.advance(0.85))
        assertEquals(1, pulse.advance(1.75))
        assertEquals(listOf(0.8, 0.9), pulse.beats.mapNotNull { it.gap })
        assertEquals(1, pulse.advance(2.6))
        assertNull(pulse.beats.last().gap)
    }

    @Test fun `coming back after a pause doesn't race through missed beats`() {
        val pulse = Pulse(0.0)
        pulse.hear(60, emptyList())
        assertTrue(pulse.advance(600.0) < 3)
    }

    @Test fun `breathing fills and empties smoothly`() {
        assertEquals(0f, Breathing.full(0.0), 0.001f)
        assertEquals(1f, Breathing.full(4.0), 0.001f)
        assertEquals(0f, Breathing.full(9.999), 0.001f)
        assertTrue(Breathing.isIn(13.0))
    }
}

class DayViewTest {
    private val health = Sample.health(tuesday, utc)
    private val view = DayView(health, tuesday)

    @Test fun `sleep, a run and quiet hours are told apart`() {
        assertEquals("Asleep", view.word(30))
        assertEquals("Running", view.word(slotOf(tuesday.atTime(16, 20))))
        assertEquals("Resting", view.word(slotOf(tuesday.atTime(14, 0))).takeIf { it != "Moving" } ?: "Resting")
    }

    @Test fun `comparing with usual reads naturally`() {
        assertEquals("about usual for this time", Compare.heart(78, 76))
        assertEquals("12 below your usual at this time", Compare.heart(60, 72))
        assertEquals("", Compare.heart(60, null))
        assertEquals("1 above usual", Compare.score(76, 75))
    }

    @Test fun `the sample person has everything the screens show`() {
        assertNotNull(health.readiness(tuesday))
        assertNotNull(health.bedBy)
        assertTrue(
            health.workouts
                .first()
                .route.size > 100,
        )
        assertTrue(Series.heart(view.day).any { !it.isNaN() })
    }
}

class BandWithoutDataTest {
    private fun empty(device: DeviceKind) =
        Health(tuesday.atTime(9, 0), utc, Settings(device = device), emptyList(), emptyList(), emptyList(), emptyList())

    @Test fun `someone with a band is never treated as phone-only while its data is on the way`() {
        assertTrue(empty(DeviceKind.BAND).hasHeart)
        assertFalse(empty(DeviceKind.PHONE).hasHeart)
    }
}
