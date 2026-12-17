package com.emusetup.app.core.manifest

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DetachedManifestSignature(
    val algorithm: String,
    @SerialName("key_id") val keyId: String,
    @SerialName("signature_base64") val signatureBase64: String
)

@Serializable
data class EmuManifest(
    @SerialName("schema_version") val schemaVersion: String,
    @SerialName("manifest_version") val manifestVersion: String,
    @SerialName("published_at") val publishedAt: String,
    @SerialName("min_app_version_code") val minAppVersionCode: Int,
    @SerialName("device_profiles") val deviceProfiles: List<DeviceProfileEntry>,
    val emulators: List<EmulatorManifestEntry>,
    val drivers: List<DriverManifestEntry> = emptyList(),
    val addons: List<AddonManifestEntry> = emptyList(),
    @SerialName("retroarch_cores") val retroarchCores: List<String> = emptyList()
)

@Serializable
data class DeviceProfileEntry(
    val id: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("screen_mode") val screenMode: String, // "single" | "dual"
    @SerialName("is_fallback_generic") val isFallbackGeneric: Boolean = false,
    val matchers: DeviceProfileMatchers,
    @SerialName("variant_preference") val variantPreference: String, // "dual" | "single"
    @SerialName("default_controller_profile_id") val defaultControllerProfileId: String? = null,
    val notes: String = ""
)

@Serializable
data class DeviceProfileMatchers(
    @SerialName("manufacturer_regex") val manufacturerRegex: String? = null,
    @SerialName("model_regex") val modelRegex: String? = null,
    @SerialName("device_regex") val deviceRegex: String? = null,
    @SerialName("requires_built_in_secondary_display") val requiresBuiltInSecondaryDisplay: Boolean = false
)

@Serializable
data class EmulatorManifestEntry(
    val id: String,
    val name: String,
    @SerialName("system_ids") val systemIds: List<String>,
    val optional: Boolean = false,
    @SerialName("shared_package_conflicts") val sharedPackageConflicts: List<String> = emptyList(),
    @SerialName("config_tier") val configTier: String,
    @SerialName("config_tier_evidence") val configTierEvidence: TierEvidenceEntry,
    @SerialName("config_format") val configFormat: String? = null,
    @SerialName("shared_config_target_paths") val sharedConfigTargetPaths: List<String> = emptyList(),
    @SerialName("assisted_import_steps") val assistedImportSteps: List<String> = emptyList(),
    @SerialName("manual_instructions") val manualInstructions: List<ManualInstructionEntry> = emptyList(),
    val variants: EmulatorVariantsBlock
)

@Serializable
data class TierEvidenceEntry(
    val status: String,
    @SerialName("tested_device") val testedDevice: String? = null,
    @SerialName("android_sdk") val androidSdk: Int? = null,
    @SerialName("emulator_version") val emulatorVersion: String? = null,
    @SerialName("tested_at") val testedAt: String? = null,
    val summary: String
)

@Serializable
data class ManualInstructionEntry(
    val label: String,
    val value: String
)

@Serializable
data class EmulatorVariantsBlock(
    val dual: EmulatorVariantEntry? = null,
    @SerialName("alt_dual") val altDual: EmulatorVariantEntry? = null,
    @SerialName("single_variant") val singleVariant: EmulatorVariantEntry? = null,
    @SerialName("single_fallback") val singleFallback: SingleVariantFallback? = null
)

@Serializable
data class SingleVariantFallback(
    val status: String, // "NO_SEPARATE_VARIANT"
    @SerialName("use_variant") val useVariant: String? = null, // "dual" | null
    val reason: String
)

@Serializable
data class EmulatorVariantEntry(
    @SerialName("variant_id") val variantId: String,
    @SerialName("package_id") val packageId: String,
    val source: ReleaseSourceSpec,
    @SerialName("config_schema_version") val configSchemaVersion: String,
    @SerialName("min_compatible_version") val minCompatibleVersion: String? = null,
    @SerialName("max_compatible_version") val maxCompatibleVersion: String? = null,
    val notes: String = ""
)

@Serializable
data class ReleaseSourceSpec(
    val provider: String, // "github_release" | "github_tag" | "forgejo_release" | "retroarch_buildbot" | "direct_https"
    val host: String? = null,
    val repo: String? = null,
    @SerialName("api_url") val apiUrl: String? = null,
    val tag: String? = null,
    @SerialName("pinned_version") val pinnedVersion: String,
    @SerialName("allow_prerelease") val allowPrerelease: Boolean = false,
    @SerialName("asset_regex") val assetRegex: String,
    @SerialName("pinned_download_url") val pinnedDownloadUrl: String? = null,
    @SerialName("expected_sha256") val expectedSha256: String? = null,
    @SerialName("signing_cert_sha256") val signingCertSha256: String? = null,
    @SerialName("known_apk_version_name") val knownApkVersionName: String? = null
)

@Serializable
data class DriverManifestEntry(
    val id: String,
    val name: String,
    val filename: String,
    val provider: String,
    @SerialName("pinned_download_url") val pinnedDownloadUrl: String,
    @SerialName("expected_sha256") val expectedSha256: String? = null,
    @SerialName("dest_relative_to_root") val destRelativeToRoot: String,
    @SerialName("compatible_emulators") val compatibleEmulators: List<String>,
    @SerialName("apply_mode") val applyMode: String
)

@Serializable
data class AddonManifestEntry(
    val id: String,
    val name: String,
    @SerialName("emulator_id") val emulatorId: String,
    val provider: String,
    val repo: String? = null,
    val tag: String? = null,
    @SerialName("asset_regex") val assetRegex: String? = null,
    @SerialName("pinned_version") val pinnedVersion: String,
    @SerialName("pinned_download_url") val pinnedDownloadUrl: String,
    @SerialName("expected_sha256") val expectedSha256: String? = null,
    @SerialName("dest_relative_to_root") val destRelativeToRoot: String,
    val notes: String = ""
)
