package io.github.sadashi.narou.reader.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.sadashi.narou.reader.core.model.ReadingMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DataStoreUserPreferencesDataSourceTest {
    @get:Rule
    val tmpFolder = TemporaryFolder()

    @Test
    fun `default reading mode is horizontal and persists vertical change`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { tmpFolder.newFile("test_prefs.preferences_pb") },
        )
        val dataSource = DataStoreUserPreferencesDataSource(dataStore)

        assertEquals(ReadingMode.HORIZONTAL, dataSource.readingMode.first())

        dataSource.setReadingMode(ReadingMode.VERTICAL)
        assertEquals(ReadingMode.VERTICAL, dataSource.readingMode.first())
    }
}
