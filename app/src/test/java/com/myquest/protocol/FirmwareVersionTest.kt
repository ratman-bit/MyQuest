package com.myquest.protocol

import com.myquest.protocol.profile.FirmwareProfile
import com.myquest.protocol.profile.FirmwareReleases
import com.myquest.protocol.profile.FirmwareVersion
import com.myquest.protocol.profile.QuestModel
import com.myquest.protocol.proto.BuildInfoResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirmwareVersionTest {

    @Test
    fun known_builds_map_to_their_release() {
        assertEquals("v59", FirmwareReleases.labelFor("50670960048600150"))
        assertEquals("v50", FirmwareReleases.labelFor("49845030443200410"))
        assertEquals("v20", FirmwareReleases.labelFor("9041200197600000"))
        assertEquals("v77", FirmwareReleases.labelFor("975580088200610"))
    }

    @Test
    fun point_releases_drop_the_trailing_zero() {
        assertEquals("v2.10", FirmwareReleases.labelFor("52371960000000000"))
        assertEquals("v2.1", FirmwareReleases.labelFor("712720049401570"))
    }

    @Test
    fun builds_of_one_release_share_a_label() {
        assertEquals(
            FirmwareReleases.labelFor("50670960048600150"),
            FirmwareReleases.labelFor("50670960099999999"),
        )
    }

    @Test
    fun unknown_or_malformed_builds_have_no_label() {
        assertNull(FirmwareReleases.labelFor(null))
        assertNull(FirmwareReleases.labelFor(""))
        assertNull(FirmwareReleases.labelFor("12345"))
        assertNull(FirmwareReleases.labelFor("99999990000000000"))
        assertNull(FirmwareReleases.labelFor("eng.build.20240101"))
    }

    @Test
    fun version_label_prefers_the_release_table() {
        val version = FirmwareVersion.parse(BuildInfoResponse(versionIncremental = " 50670960048600150 ", display = "UP1A v62"))
        assertEquals("v59", version.label)
        assertEquals("50670960048600150", version.incremental)
    }

    @Test
    fun version_label_falls_back_to_the_display_string_then_the_build() {
        assertEquals(
            "v62",
            FirmwareVersion.parse(BuildInfoResponse(versionIncremental = "99999990000000000", display = "user v62 release")).label,
        )
        assertEquals(
            "build 99999990000000000",
            FirmwareVersion.parse(BuildInfoResponse(versionIncremental = "99999990000000000")).label,
        )
        assertEquals("unknown", FirmwareVersion.parse(null).label)
    }

    @Test
    fun profile_identifies_the_model_from_the_build() {
        val profile = FirmwareProfile.resolve(
            BuildInfoResponse(product = "hollywood", versionIncremental = "50670960048600150"),
        )
        assertEquals(QuestModel.Quest2, profile.model)
        assertEquals("v59", profile.version.label)
        assertEquals(QuestModel.Quest3S, QuestModel.identify(BuildInfoResponse(device = "panther")))
        assertEquals(QuestModel.Unknown, QuestModel.identify(null))
    }
}
