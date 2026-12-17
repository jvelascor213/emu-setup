package com.emusetup.app.core.installer

/**
 * Coordinador puro (testeable en JVM) para cola secuencial de instalación (RF-05):
 * si el usuario cancela o falla una app, registra su resultado y continúa con la siguiente sin abortar la cola.
 */
enum class QueueItemOutcome {
    PENDING,
    IN_PROGRESS,
    INSTALLED,
    USER_CANCELLED,
    CONFLICT_NEEDS_UNINSTALL,
    FAILED_CONTINUED
}

data class InstallQueueItem(
    val emulatorId: String,
    val packageId: String,
    val outcome: QueueItemOutcome = QueueItemOutcome.PENDING,
    val detail: String? = null
)

class BatchInstallQueueState(items: List<InstallQueueItem>) {
    private val mutableItems = items.toMutableList()
    val items: List<InstallQueueItem> get() = mutableItems.toList()

    fun nextPending(): InstallQueueItem? =
        mutableItems.firstOrNull { it.outcome == QueueItemOutcome.PENDING }

    fun markInProgress(emulatorId: String) {
        update(emulatorId, QueueItemOutcome.IN_PROGRESS, null)
    }

    fun recordResult(emulatorId: String, status: AppInstallStatus, detail: String?) {
        val mapped = when (status) {
            AppInstallStatus.SUCCESS -> QueueItemOutcome.INSTALLED
            AppInstallStatus.USER_ABORTED -> QueueItemOutcome.USER_CANCELLED
            AppInstallStatus.CONFLICT -> QueueItemOutcome.CONFLICT_NEEDS_UNINSTALL
            AppInstallStatus.STORAGE_FULL, AppInstallStatus.FAILED -> QueueItemOutcome.FAILED_CONTINUED
            AppInstallStatus.PENDING_USER_ACTION -> QueueItemOutcome.IN_PROGRESS
        }
        update(emulatorId, mapped, detail)
    }

    fun isFinished(): Boolean =
        mutableItems.none { it.outcome == QueueItemOutcome.PENDING || it.outcome == QueueItemOutcome.IN_PROGRESS }

    private fun update(emulatorId: String, outcome: QueueItemOutcome, detail: String?) {
        val idx = mutableItems.indexOfFirst { it.emulatorId == emulatorId }
        if (idx >= 0) {
            mutableItems[idx] = mutableItems[idx].copy(outcome = outcome, detail = detail)
        }
    }
}
