package com.wa.beastclient.core.service

import androidx.annotation.StringRes
import com.wa.beastclient.R

/**
 * Why a linking code could not be made, with the text shown for it. The bridge reports it as
 * `pair_error/<kind>: <detail>`; the detail is English and technical, so it only goes to the log.
 */
internal enum class PairCodeFailure(private val kind: String, @StringRes val message: Int) {
    NO_CONNECTION("no_connection", R.string.pair_code_no_connection),
    REFUSED("refused", R.string.pair_code_refused),
    NOT_AVAILABLE("not_available", R.string.pair_code_not_available),
    BAD_NUMBER("bad_number", R.string.pair_code_bad_number),
    VIEW_ONCE_MODE("view_once_mode", R.string.pair_code_view_once_mode),
    RESTART_NEEDED("restart_needed", R.string.pair_code_failed),
    OTHER("failed", R.string.pair_code_failed);

    companion object {
        private const val PREFIX = "pair_error/"

        fun of(message: String?): PairCodeFailure {
            val kind = message.orEmpty().substringAfter(PREFIX, "").substringBefore(':')
            return entries.firstOrNull { it.kind == kind } ?: OTHER
        }
    }
}
