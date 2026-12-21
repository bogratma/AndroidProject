package com.simpleplayer.search.domain

import java.util.Locale

data class CatalogQuery(val text: String, val ascending: Boolean) {
    val key: String get() = "$ascending:${text.lowercase(Locale.ROOT)}"
}
