package com.miniocean404.sdk.infrastructure.storage

public enum class PartitionTaskResult {
    COMPLETED,
    SKIPPED_BEFORE_EXECUTION,
    SKIPPED_BEFORE_WRITE,
}

/** Supply the immutable process snapshot's partition on each check. Persist the creation key with the work. */
public suspend fun <T> runPartitionTask(
    creationPartition: String,
    currentPartition: suspend () -> String,
    recordSkip: suspend (PartitionTaskResult) -> Unit,
    execute: suspend (partitionKey: String) -> T,
    write: suspend (partitionKey: String, result: T) -> Unit,
): PartitionTaskResult {
    if (currentPartition() != creationPartition) {
        return PartitionTaskResult.SKIPPED_BEFORE_EXECUTION.also { recordSkip(it) }
    }
    val result = execute(creationPartition)
    if (currentPartition() != creationPartition) {
        return PartitionTaskResult.SKIPPED_BEFORE_WRITE.also { recordSkip(it) }
    }
    write(creationPartition, result)
    return PartitionTaskResult.COMPLETED
}
