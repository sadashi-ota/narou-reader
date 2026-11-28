package io.github.sadashi.narou.reader.usecase

import io.github.sadashi.narou.reader.core.model.SearchResult
import io.github.sadashi.narou.reader.usecase.repository.NovelRepository
import javax.inject.Inject

class SearchNovelsUseCase @Inject constructor(
    private val novelRepository: NovelRepository,
) {
    suspend operator fun invoke(
        query: String,
        start: Int = 1,
        limit: Int = 20,
    ): SearchResult = novelRepository.searchNovels(query = query, start = start, limit = limit)
}
