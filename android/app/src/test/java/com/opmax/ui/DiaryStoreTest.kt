package com.opmax.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiaryStoreTest {
    @Test fun choicesComeBackInTheSameOrder() {
        assertEquals(listOf("Did you use a sauna?", "Cold \"plunge\""), DiaryStore.decode("""["Did you use a sauna?","Cold \"plunge\""]"""))
    }

    @Test fun trackingNothingIsRemembered() = assertEquals(emptyList<String>(), DiaryStore.decode("[]"))

    @Test fun nothingSavedOrDamagedMeansTheUsualQuestions() {
        assertNull(DiaryStore.decode(null))
        assertNull(DiaryStore.decode("[\"cut off"))
    }
}
