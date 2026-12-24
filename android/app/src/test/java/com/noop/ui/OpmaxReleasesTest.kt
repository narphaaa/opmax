package com.noop.ui

import com.noop.BuildConfig
import com.noop.update.UpdateCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class OpmaxReleasesTest {
    @Test fun the_version_is_the_same_everywhere() {
        assertEquals(OpmaxReleases.VERSION, OpmaxReleases.releases.first().version)
        assertEquals(OpmaxReleases.VERSION, BuildConfig.VERSION_NAME.substringBefore("-"))
        assertFalse(UpdateCheck.isNewer(OpmaxReleases.VERSION, BuildConfig.VERSION_NAME))
    }

    @Test fun a_test_build_and_the_real_app_can_sit_side_by_side() {
        assertEquals("app.opmax", BuildConfig.APPLICATION_ID.removeSuffix(".debug").removeSuffix(".demo"))
    }
}
