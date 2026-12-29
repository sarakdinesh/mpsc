package com.universalremote.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalremote.core.database.user.UserDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), UserDatabase::class.java)

    @Test
    fun `remotes saved by version 1 are kept`() {
        helper.createDatabase("user.db", 1).use {
            it.execSQL(
                "INSERT INTO device (id, name, category, brand, model, room, connection, createdAt) " +
                    "VALUES (7, 'Bedroom TV', 'TV', 'Thomson', '', '', 'BUILT_IN_IR', 1)",
            )
        }
        helper.runMigrationsAndValidate("user.db", 2, true, UserDatabase.ADD_NETWORK_TV).use { db ->
            db.query("SELECT name, tv_host FROM device").use {
                assertTrue(it.moveToFirst())
                assertEquals("Bedroom TV", it.getString(0))
                assertTrue(it.isNull(1))
            }
        }
    }
}
