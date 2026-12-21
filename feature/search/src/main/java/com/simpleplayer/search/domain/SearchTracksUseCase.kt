package com.simpleplayer.search.domain

import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

class SearchTracksUseCase @Inject constructor(
    private val repository: TrackRepository,
    private val settings: SearchSettings,
    private val network: Flow<Boolean>
) {
    operator fun invoke(query: CatalogQuery, online: Boolean): Flow<CachedCatalog> =
        repository.observe(query).map { cache ->
            if (online) cache else cache.copy(tracks = cache.localMatches, nextOffset = null)
        }

    // Пустой запрос открывает каталог, но не стирает последний поиск для синхронизации.
    fun queries(input: Flow<String>): Flow<Pair<CatalogQuery, Boolean>> {
        val searches = input.map(String::trim).distinctUntilChanged().onEach { text ->
            if (text.length >= 2) {
                try {
                    settings.rememberSearch(text)
                } catch (_: IOException) {
                    // Поиск доступен и при ошибке записи настроек.
                }
            }
        }
        return combine(searches, settings.ascending, network) { text, ascending, online ->
            CatalogQuery(text, ascending) to online
        }.distinctUntilChanged()
    }
}
