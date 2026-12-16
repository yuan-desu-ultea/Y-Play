package com.yplay.player.update

enum class UpdatePackageChoice(val prefValue: String, val displayLabel: String) {
    ASK("ask", "Ask"),
    SMALL("small", "Small"),
    UNIVERSAL("universal", "Universal");

    companion object {
        fun fromPref(raw: String?): UpdatePackageChoice =
            entries.firstOrNull { it.prefValue.equals(raw, ignoreCase = true) } ?: ASK
    }
}

data class UpdateApkVariant(
    val isUniversal: Boolean,
    val label: String,
    val abiTag: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val recommended: Boolean = false
)

data class UpdateManifest(
    val channel: String,
    val versionName: String,
    val versionCode: Long,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val minSdk: Int,
    val mandatory: Boolean,
    val notes: List<String>,
    val releasePageUrl: String = DEFAULT_RELEASES_PAGE,
    val packageVariants: List<UpdateApkVariant> = emptyList(),
    val selectedVariantAbi: String = ""
) {
    fun resolvedVariants(): List<UpdateApkVariant> {
        if (packageVariants.isNotEmpty()) return packageVariants
        if (apkUrl.isBlank()) return emptyList()
        val inferUniversal = selectedVariantAbi.equals("universal", ignoreCase = true) ||
            apkUrl.contains("universal", ignoreCase = true)
        val tag = selectedVariantAbi.ifBlank { if (inferUniversal) "universal" else "small" }
        return listOf(
            UpdateApkVariant(
                isUniversal = inferUniversal,
                label = if (inferUniversal) "Universal" else "Small ($tag)",
                abiTag = tag,
                apkUrl = apkUrl,
                sha256 = sha256,
                sizeBytes = sizeBytes,
                recommended = !inferUniversal
            )
        )
    }

    fun preferredVariant(choice: UpdatePackageChoice): UpdateApkVariant {
        val list = resolvedVariants()
        return when (choice) {
            UpdatePackageChoice.UNIVERSAL ->
                list.firstOrNull { it.isUniversal } ?: list.first()
            UpdatePackageChoice.SMALL, UpdatePackageChoice.ASK ->
                list.firstOrNull { !it.isUniversal } ?: list.first()
        }
    }

    fun selectedOrPreferredVariant(choice: UpdatePackageChoice): UpdateApkVariant {
        val list = resolvedVariants()
        if (selectedVariantAbi.isNotBlank()) {
            list.firstOrNull { it.abiTag.equals(selectedVariantAbi, ignoreCase = true) }?.let { return it }
        }
        return preferredVariant(choice)
    }

    fun withSelectedVariant(variant: UpdateApkVariant): UpdateManifest = copy(
        apkUrl = variant.apkUrl,
        sha256 = variant.sha256,
        sizeBytes = variant.sizeBytes,
        selectedVariantAbi = variant.abiTag
    )

    companion object {
        const val DEFAULT_RELEASES_PAGE = "https://github.com/yuan-desu-ultea/Y-Play/releases"
    }
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersionName: String, val channel: String) : UpdateState
    data class Available(
        val manifest: UpdateManifest,
        val selectedVariant: UpdateApkVariant = manifest.selectedOrPreferredVariant(UpdatePackageChoice.ASK),
        val requiresMeteredConfirm: Boolean = false,
        val isPackageSwitch: Boolean = false
    ) : UpdateState

    data class Downloading(
        val manifest: UpdateManifest,
        val bytesRead: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : UpdateState {
        val progressFraction: Float
            get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
    }

    data class Verifying(val manifest: UpdateManifest) : UpdateState
    data class Installing(val manifest: UpdateManifest, val pendingUserAction: Boolean = false) : UpdateState
    data class NeedsUnknownAppsPermission(val manifest: UpdateManifest) : UpdateState
    data class Failed(
        val manifest: UpdateManifest?,
        val reason: String,
        val canRetry: Boolean = true,
        val releasePageUrl: String = UpdateManifest.DEFAULT_RELEASES_PAGE
    ) : UpdateState
}
