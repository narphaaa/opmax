package com.opmax.ui

import android.app.Application
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, application = Application::class)
class RemovedCoachTest {
    private val app: Context = RuntimeEnvironment.getApplication()
    private fun file(name: String) = app.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Test fun the_key_and_settings_go_and_nothing_else_does() {
        file("noop_ai_secure_prefs").edit().putString("key", "secret").commit()
        file("noop_coach_brief").edit().putBoolean("enabled", true).commit()
        file("noop_widget").edit().putString("coachBriefText", "Take it easy").putInt("charge", 60).commit()
        OpmaxPrefs.of(app).edit().putString("noop.coachSystemPrompt", "hi").putBoolean("noop.onboarded", true).commit()

        RemovedCoach.clear(app)

        assertTrue(file("noop_ai_secure_prefs").all.isEmpty())
        assertTrue(file("noop_coach_brief").all.isEmpty())
        assertEquals(setOf("charge"), file("noop_widget").all.keys)
        assertFalse(OpmaxPrefs.of(app).contains("noop.coachSystemPrompt"))
        assertTrue(OpmaxPrefs.of(app).getBoolean("noop.onboarded", false))
    }

    @Test fun the_today_card_is_skipped_and_the_others_keep_their_order() = assertEquals(
        listOf(DashboardCard.STRESS, DashboardCard.SLEEP),
        DashboardCardPrefs.decodeEnabled("""["stress","coach","sleep"]"""),
    )

    @Test fun a_phone_that_never_used_it_is_left_alone() = RemovedCoach.clear(app)
}
