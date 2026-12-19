package com.simpleplayer.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.simpleplayer.data.repository.CatalogQuery
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.catalogSettings by preferencesDataStore(name = "catalog_settings")

internal class CatalogSettings(context: Context) {
    private val store = context.applicationContext.catalogSettings
    private val ascendingKey = booleanPreferencesKey("sort_ascending")

    private val lastSearchKey = stringPreferencesKey("last_search")
    private val preferences = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val ascending = preferences.map { it[ascendingKey] ?: true }
    val syncQuery = preferences.map { CatalogQuery(it[lastSearchKey].orEmpty(), it[ascendingKey] ?: true) }

    suspend fun rememberSearch(text: String) {
        store.edit { it[lastSearchKey] = text }
    }

    suspend fun toggleSort() {
        store.edit { it[ascendingKey] = !(it[ascendingKey] ?: true) }
    }
}
