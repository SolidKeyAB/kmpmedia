package com.solidkey.painpoints.depth

import com.solidkey.painpoints.ai.OGAiVector
import com.solidkey.painpoints.fx.OGClouds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OGSkyCloudsTest {

    @Test
    fun cloud_is_off_by_default_everywhere() {
        assertNull(OGAtmosphereSpec().cloud)
        for (a in listOf(OGAtmospheres.Dawn, OGAtmospheres.Night, OGAtmospheres.Alien, OGAtmospheres.Overcast)) assertNull(a.cloud)
        assertNull(OGScrollLayer().cloud)
        for (s in listOf(OGScrollDepthSpec(), OGScrollDepths.Jungle, OGScrollDepths.Space, OGScrollDepths.Cave)) {
            for (l in s.layers) assertNull(l.cloud)
        }
    }

    @Test
    fun specs_without_cloud_encode_without_the_field() {
        val json = OGAiVector.json
        val atm = json.encodeToString(OGAtmosphereSpec.serializer(), OGAtmosphereSpec())
        val layer = json.encodeToString(OGScrollLayer.serializer(), OGScrollLayer())
        assertEquals(false, "cloud" in atm, atm)
        assertEquals(false, "cloud" in layer, layer)
    }

    @Test
    fun cloud_round_trips_through_json() {
        val json = OGAiVector.json
        val atm = OGAtmosphereSpec(cloud = OGClouds.CUMULUS)
        assertEquals(atm, json.decodeFromString(OGAtmosphereSpec.serializer(), json.encodeToString(OGAtmosphereSpec.serializer(), atm)))
        val layer = OGScrollLayer(OGScrollLayerStyle.CLOUDS, cloud = OGClouds.BANK)
        assertEquals(layer, json.decodeFromString(OGScrollLayer.serializer(), json.encodeToString(OGScrollLayer.serializer(), layer)))
    }

    @Test
    fun resolving_colours_with_a_cloud_needs_no_graphics_backend() {
        OGAtmosphereSpec(cloud = OGClouds.CUMULUS).resolveColors()
        OGScrollLayer(OGScrollLayerStyle.CLOUDS, cloud = OGClouds.BANK).resolveColors()
    }

    @Test
    fun cloud_rect_is_centred_and_two_and_a_half_to_one() {
        val r = cloudRect(100f, 50f, 40f)
        assertEquals(100f, r.center.x, 1e-4f)
        assertEquals(50f, r.center.y, 1e-4f)
        assertEquals(80f, r.width, 1e-4f)
        assertEquals(2.5f, r.width / r.height, 1e-4f)
    }
}
