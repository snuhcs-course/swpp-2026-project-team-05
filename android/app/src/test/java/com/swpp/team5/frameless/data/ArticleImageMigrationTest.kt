package com.swpp.team5.frameless.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.swpp.team5.frameless.data.local.FrameLESSDatabase
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArticleImageMigrationTest {
    @Test
    fun versionOneMigratesWithoutChangingAnyExistingColumnOrRelationship() = verifyUpgrade(1)

    @Test fun formattingUpgradePreservesExistingDetailAndSavedRelations() = verifyUpgrade(2)

    private fun verifyUpgrade(fromVersion: Int) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "article-formatting-migration-$fromVersion.db"
        context.deleteDatabase(name)
        val schema = javaClass.classLoader!!.getResourceAsStream(
            "com.swpp.team5.frameless.data.local.FrameLESSDatabase/$fromVersion.json"
        )!!.bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(fromVersion) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        val entities = schema.getJSONArray("entities")
                        for (index in 0 until entities.length()) {
                            val entity = entities.getJSONObject(index)
                            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
                            val indices = entity.optJSONArray("indices")
                            for (i in 0 until (indices?.length() ?: 0)) db.execSQL(indices!!.getJSONObject(i).getString("createSql")
                                .replace("\${TABLE_NAME}", entity.getString("tableName")))
                        }
                        val setup = schema.getJSONArray("setupQueries")
                        for (index in 0 until setup.length()) db.execSQL(setup.getString(index))
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = error("v1 fixture only")
                }).build()
        )
        val db = helper.writableDatabase
        db.execSQL("INSERT INTO cached_article (article_id,publisher_code,publisher_name,publisher_logo_url,category,title,published_at,analysis_state,body_text,original_url,content_hash,summary_cached_at,detail_cached_at,last_opened_at) VALUES ('a1','yna','연합뉴스',NULL,'POLITICS','원문 제목','2026-11-29','READY','원문 그대로','https://example.com/a','hash',11,22,33)")
        db.execSQL("INSERT INTO cached_analysis VALUES ('a1','{\"preserved\":true}','reviewed','hash',44)")
        db.execSQL("INSERT INTO cached_saved_article VALUES ('user-a','a1','2026-11-29',55)")
        db.execSQL("INSERT INTO cached_saved_article VALUES ('user-b','a1','2026-11-28',66)")
        if (fromVersion == 2) db.execSQL("UPDATE cached_article SET images_json = '[]'")
        val before = schema.getJSONArray("entities").let { entities ->
            (0 until entities.length()).associate { index ->
                val table = entities.getJSONObject(index).getString("tableName")
                table to snapshot(db, table)
            }
        }
        helper.close()
        val room = Room.databaseBuilder(context, FrameLESSDatabase::class.java, name)
            .addMigrations(FrameLESSDatabase.MIGRATION_1_2, FrameLESSDatabase.MIGRATION_2_3).allowMainThreadQueries().build()
        try {
            val migrated = room.openHelper.writableDatabase // Room validates the complete current schema here.
            for ((table, oldRows) in before) {
                val newRows = snapshot(migrated, table)
                assertEquals(oldRows, newRows.map { row -> row.filterKeys { it != "body_formatting_json" && !(fromVersion == 1 && it == "images_json") } })
            }
            assertNull(room.newsCacheDao().article("a1").bodyFormattingJson)
            if (fromVersion == 1) assertNull(room.newsCacheDao().article("a1").imagesJson)
            else assertEquals("[]", room.newsCacheDao().article("a1").imagesJson)
            assertTrue(room.newsCacheDao().isSaved("user-a", "a1"))
            assertTrue(room.newsCacheDao().isSaved("user-b", "a1"))
        } finally {
            room.close()
            context.deleteDatabase(name)
        }
    }

    private fun snapshot(db: SupportSQLiteDatabase, table: String): List<Map<String, String?>> =
        db.query("SELECT * FROM `$table`").use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.columnNames.associateWith { column ->
                    cursor.getColumnIndexOrThrow(column).let { if (cursor.isNull(it)) null else cursor.getString(it) }
                })
            }
        }
}
