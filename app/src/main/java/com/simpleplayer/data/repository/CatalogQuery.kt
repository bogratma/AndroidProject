package com.simpleplayer.data.repository

import java.util.Locale

internal data class CatalogQuery(val text: String, val ascending: Boolean) {
    val key: String get() = "$ascending:${text.lowercase(Locale.ROOT)}"
}
