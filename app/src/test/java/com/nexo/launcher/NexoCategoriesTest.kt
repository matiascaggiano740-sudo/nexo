package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class NexoCategoriesTest {
    @Test fun packageClassificationIsOfflineAndStable() {
        assertEquals("Comunicación", nexoOfflineCategory("com.whatsapp", 0))
        assertEquals("Redes Sociales", nexoOfflineCategory("com.instagram.android", 0))
        assertEquals("Multimedia", nexoOfflineCategory("com.spotify.music", 0))
        assertEquals("Mapas y viajes", nexoOfflineCategory("unknown", 6))
    }
}
