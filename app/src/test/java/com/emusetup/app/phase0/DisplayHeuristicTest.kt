package com.emusetup.app.phase0

import com.emusetup.app.phase0.model.DeviceBuildInfo
import com.emusetup.app.phase0.model.DisplayModeRecord
import com.emusetup.app.phase0.model.DisplayProductInfoRecord
import com.emusetup.app.phase0.model.DisplayRecord
import com.emusetup.app.phase0.model.DualScreenClassification
import com.emusetup.app.phase0.probe.DeviceProfileMatcher
import com.emusetup.app.phase0.probe.DisplayDualScreenHeuristic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayHeuristicTest {

    private fun sampleBuild(
        manufacturer: String = "GenericOEM",
        model: String = "Handheld One"
    ) = DeviceBuildInfo(
        manufacturer = manufacturer,
        brand = manufacturer,
        model = model,
        device = "generic",
        product = "generic",
        hardware = "qcom",
        board = "taro",
        supportedAbis = listOf("arm64-v8a"),
        androidRelease = "13",
        sdkInt = 33,
        securityPatch = "2024-01-01"
    )

    private fun display(
        id: Int,
        name: String,
        flags: List<String> = emptyList(),
        presentation: Boolean = id != 0,
        sinkLabel: String? = null
    ) = DisplayRecord(
        displayId = id,
        name = name,
        flags = 0,
        decodedFlags = flags,
        inPresentationCategory = presentation,
        state = 2,
        stateLabel = "STATE_ON",
        rotation = 0,
        isValid = true,
        activeMode = DisplayModeRecord(1, 1920, 1080, 60f),
        supportedModesCount = 1,
        densityDpi = 400,
        deviceProductInfo = sinkLabel?.let {
            DisplayProductInfoRecord(
                name = name,
                manufacturerPnpId = "TST",
                productId = "0001",
                modelYear = null,
                manufactureWeek = null,
                manufactureYear = null,
                connectionToSinkType = 1,
                connectionToSinkLabel = it
            )
        }
    )

    @Test
    fun singleScreen_onlyDefaultDisplay_classifiedAsSinglePhysical() {
        val res = DisplayDualScreenHeuristic.evaluate(
            build = sampleBuild(),
            displays = listOf(display(0, "Built-in Screen", presentation = false, sinkLabel = "BUILT_IN"))
        )
        assertEquals(DualScreenClassification.SINGLE_PHYSICAL, res.classification)
        assertTrue(res.secondaryDisplayIds.isEmpty())
    }

    @Test
    fun singleScreen_withHdmiMonitor_classifiedAsSingleWithExternalDisplay() {
        val res = DisplayDualScreenHeuristic.evaluate(
            build = sampleBuild(),
            displays = listOf(
                display(0, "Built-in Screen", presentation = false, sinkLabel = "BUILT_IN"),
                display(2, "HDMI Screen", flags = listOf("FLAG_PRESENTATION"), presentation = true, sinkLabel = "DIRECT")
            )
        )
        assertEquals(DualScreenClassification.SINGLE_WITH_EXTERNAL_DISPLAY, res.classification)
        assertEquals(listOf(2), res.externalDisplayIds)
        assertTrue(res.secondaryDisplayIds.isEmpty())
    }

    @Test
    fun singleScreen_withMiracastDisplayWithoutProductInfo_classifiedAsExternal() {
        val res = DisplayDualScreenHeuristic.evaluate(
            build = sampleBuild(),
            displays = listOf(
                display(0, "Built-in Screen", presentation = false),
                display(3, "Living Room Miracast", flags = listOf("FLAG_PRESENTATION"), presentation = true, sinkLabel = null)
            )
        )
        assertEquals(DualScreenClassification.SINGLE_WITH_EXTERNAL_DISPLAY, res.classification)
        assertEquals(listOf(3), res.externalDisplayIds)
    }

    @Test
    fun dualScreen_withBuiltInSecondaryPanel_classifiedAsDualLikely() {
        val res = DisplayDualScreenHeuristic.evaluate(
            build = sampleBuild(),
            displays = listOf(
                display(0, "Built-in Screen 0", presentation = false, sinkLabel = "BUILT_IN"),
                display(1, "Built-in Screen 1", flags = listOf("FLAG_PRESENTATION"), presentation = true, sinkLabel = "BUILT_IN")
            )
        )
        assertEquals(DualScreenClassification.DUAL_PHYSICAL_LIKELY, res.classification)
        assertEquals(listOf(1), res.secondaryDisplayIds)
    }

    @Test
    fun privateSecondaryDisplay_ignoredAsNotPhysicalDual() {
        val res = DisplayDualScreenHeuristic.evaluate(
            build = sampleBuild(),
            displays = listOf(
                display(0, "Built-in Screen", presentation = false, sinkLabel = "BUILT_IN"),
                display(4, "App Virtual Surface", flags = listOf("FLAG_PRIVATE"), presentation = false, sinkLabel = null)
            )
        )
        assertEquals(DualScreenClassification.SINGLE_PHYSICAL, res.classification)
    }

    @Test
    fun unknownSecondaryDisplay_withoutProfile_requestsUserConfirmation() {
        val res = DisplayDualScreenHeuristic.evaluate(
            build = sampleBuild(),
            displays = listOf(
                display(0, "Display 0", presentation = false),
                display(1, "AuxDisplay", flags = listOf("FLAG_PRESENTATION"), presentation = true, sinkLabel = "UNKNOWN")
            )
        )
        assertEquals(DualScreenClassification.AMBIGUOUS_NEEDS_CONFIRMATION, res.classification)
    }

    @Test
    fun manifestProfileMatch_elevatesConfidenceGenerically() {
        val matcher = DeviceProfileMatcher(
            profileId = "dual_handheld_ref",
            manufacturerRegex = "^AYN$",
            modelRegex = "Thor"
        )
        val res = DisplayDualScreenHeuristic.evaluate(
            build = sampleBuild(manufacturer = "AYN", model = "Thor"),
            displays = listOf(
                display(0, "Built-in Screen", presentation = false, sinkLabel = "BUILT_IN"),
                display(1, "Secondary Panel", flags = listOf("FLAG_PRESENTATION"), presentation = true, sinkLabel = "BUILT_IN")
            ),
            knownDualProfiles = listOf(matcher)
        )
        assertEquals(DualScreenClassification.DUAL_PHYSICAL_LIKELY, res.classification)
        assertEquals("HIGH", res.confidence)
    }

    @Test
    fun realAynThorCaptureFixture_classifiedAsDualPhysicalLikelyGenerically() {
        val thorBuild = DeviceBuildInfo(
            manufacturer = "AYN",
            brand = "qti",
            model = "AYN Thor",
            device = "kalama",
            product = "kalama",
            hardware = "qcom",
            board = "kalama",
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a", "armeabi"),
            androidRelease = "13",
            sdkInt = 33,
            securityPatch = "2024-01-01"
        )
        val qcmInfo = DisplayProductInfoRecord(
            name = "",
            manufacturerPnpId = "QCM",
            productId = "1",
            modelYear = -1,
            manufactureWeek = 27,
            manufactureYear = 2006,
            connectionToSinkType = 0,
            connectionToSinkLabel = "UNKNOWN"
        )
        val thorDisplays = listOf(
            DisplayRecord(
                displayId = 0,
                name = "Pantalla integrada",
                flags = 131,
                decodedFlags = listOf("FLAG_SUPPORTS_PROTECTED_BUFFERS", "FLAG_SECURE"),
                inPresentationCategory = false,
                state = 2,
                stateLabel = "STATE_ON",
                rotation = 1,
                isValid = true,
                activeMode = DisplayModeRecord(2, 1080, 1920, 120.00001f),
                supportedModesCount = 2,
                densityDpi = 369,
                deviceProductInfo = qcmInfo
            ),
            DisplayRecord(
                displayId = 4,
                name = "Screen-2",
                flags = 139,
                decodedFlags = listOf("FLAG_SUPPORTS_PROTECTED_BUFFERS", "FLAG_SECURE", "FLAG_PRESENTATION"),
                inPresentationCategory = true,
                state = 2,
                stateLabel = "STATE_ON",
                rotation = 1,
                isValid = true,
                activeMode = DisplayModeRecord(3, 1080, 1240, 120.00001f),
                supportedModesCount = 2,
                densityDpi = 369,
                deviceProductInfo = qcmInfo
            )
        )

        val res = DisplayDualScreenHeuristic.evaluate(build = thorBuild, displays = thorDisplays)
        assertEquals(DualScreenClassification.DUAL_PHYSICAL_LIKELY, res.classification)
        assertEquals(listOf(4), res.secondaryDisplayIds)
        assertTrue(res.externalDisplayIds.isEmpty())
    }

    @Test
    fun externalMonitorWithDifferentEdidAndUnknownSink_remainsAmbiguousNotDual() {
        val primary = display(
            id = 0,
            name = "Built-in Screen",
            flags = listOf("FLAG_SUPPORTS_PROTECTED_BUFFERS", "FLAG_SECURE"),
            presentation = false,
            sinkLabel = "UNKNOWN"
        )
        val externalUnknownSink = DisplayRecord(
            displayId = 2,
            name = "DELL U2720Q",
            flags = 139,
            decodedFlags = listOf("FLAG_SUPPORTS_PROTECTED_BUFFERS", "FLAG_SECURE", "FLAG_PRESENTATION"),
            inPresentationCategory = true,
            state = 2,
            stateLabel = "STATE_ON",
            rotation = 0,
            isValid = true,
            activeMode = DisplayModeRecord(1, 3840, 2160, 60f),
            supportedModesCount = 1,
            densityDpi = 160,
            deviceProductInfo = DisplayProductInfoRecord(
                name = "DELL U2720Q",
                manufacturerPnpId = "DEL",
                productId = "4123",
                modelYear = 2020,
                manufactureWeek = 12,
                manufactureYear = 2020,
                connectionToSinkType = 0,
                connectionToSinkLabel = "UNKNOWN"
            )
        )
        val res = DisplayDualScreenHeuristic.evaluate(sampleBuild(), listOf(primary, externalUnknownSink))
        assertEquals(DualScreenClassification.AMBIGUOUS_NEEDS_CONFIRMATION, res.classification)
    }
}
