package com.wa.beastclient.core.flow

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.transform

/**
 * Passes the first value straight through, then at most one value per [periodMillis], always
 * the newest. The last value is never dropped.
 *
 * Room re-runs a query on every write to its table. During history sync that is hundreds of
 * writes a second, and each one rebuilt the whole chat list on screen. With this the list still
 * updates right away for a single new message, but a burst lands as a few updates instead of
 * hundreds.
 */
fun <T> Flow<T>.throttleLatest(periodMillis: Long): Flow<T> {
    require(periodMillis > 0) { "periodMillis must be positive" }
    return conflate().transform { value ->
        emit(value)
        delay(periodMillis)
    }
}
