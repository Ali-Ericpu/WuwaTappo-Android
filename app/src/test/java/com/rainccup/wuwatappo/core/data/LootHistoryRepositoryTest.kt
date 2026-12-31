package com.rainccup.wuwatappo.core.data

import com.rainccup.wuwatappo.core.model.LootRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LootHistoryRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private fun record(index: Long) = LootRecord(
        assetId = index,
        assetName = "role_$index.png",
        assetType = "character_skin",
        rarity = "rare",
        createdAt = index,
    )

    private fun repository(
        file: File = File(tempFolder.root, "loot_history.json"),
        legacy: LootHistoryRepository.LegacySource? = null,
    ) = LootHistoryRepository(file, json, legacy)

    @Test
    fun keepsAllRecordsWithoutLimit() = runBlocking {
        val file = File(tempFolder.root, "loot_history.json")
        val repo = repository(file)
        repeat(150) { index -> repo.add(record(index.toLong())) }

        val records = repo.records.first()
        assertEquals(150, records.size)
        assertEquals(149L, records.first().assetId)
        assertEquals(0L, records.last().assetId)
        assertTrue(file.exists())

        val restored = repository(file).records.first()
        assertEquals(records, restored)
    }

    @Test
    fun migratesLegacyRecordsAndClearsLegacySource() = runBlocking {
        val legacyRaw = json.encodeToString(listOf(record(1L), record(2L)))
        var cleared = false
        val file = File(tempFolder.root, "loot_history.json")
        val repo = repository(
            file = file,
            legacy = LootHistoryRepository.LegacySource(
                read = { legacyRaw },
                clear = { cleared = true },
            ),
        )

        val records = repo.records.first()
        assertEquals(listOf(record(1L), record(2L)), records)
        assertTrue(cleared)
        assertTrue(file.exists())
        assertEquals(records, repository(file).records.first())
    }

    @Test
    fun clearEmptiesRecordsAndFile() = runBlocking {
        val file = File(tempFolder.root, "loot_history.json")
        val repo = repository(
            file = file,
            legacy = LootHistoryRepository.LegacySource(
                read = { json.encodeToString(listOf(record(1L))) },
                clear = {},
            ),
        )

        assertEquals(1, repo.records.first().size)
        repo.clear()
        assertTrue(repo.records.first().isEmpty())
        assertTrue(repository(file).records.first().isEmpty())
    }
}
