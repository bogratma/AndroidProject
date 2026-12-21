package com.simpleplayer.data.settings

import android.content.Context
import com.simpleplayer.search.domain.SearchSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.simpleplayer.search.domain.CatalogQuery
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.catalogSettings by preferencesDataStore(name = "catalog_settings")

internal class CatalogSettings @Inject constructor(@ApplicationContext context: Context) : SearchSettings {
    private val store = context.applicationContext.catalogSettings
    private val ascendingKey = booleanPreferencesKey("sort_ascending")

    private val lastSearchKey = stringPreferencesKey("last_search")
    private val preferences = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override val ascending = preferences.map { it[ascendingKey] ?: true }
    override val syncQuery = preferences.map { CatalogQuery(it[lastSearchKey].orEmpty(), it[ascendingKey] ?: true) }

    override suspend fun rememberSearch(text: String) {
        store.edit { it[lastSearchKey] = text }
    }

    override suspend fun toggleSort() {
        store.edit { it[ascendingKey] = !(it[ascendingKey] ?: true) }
    }
}
