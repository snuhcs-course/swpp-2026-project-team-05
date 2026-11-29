package com.swpp.team5.frameless.data.local;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.annotation.NonNull;

@Database(
        entities = {
                CachedArticleEntity.class,
                CachedAnalysisEntity.class,
                CachedSavedArticleEntity.class
        },
        version = 3,
        exportSchema = true
)
public abstract class FrameLESSDatabase extends RoomDatabase {
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE cached_article ADD COLUMN images_json TEXT");
        }
    };
    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE cached_article ADD COLUMN body_formatting_json TEXT");
        }
    };
    public abstract NewsCacheDao newsCacheDao();

    private static volatile FrameLESSDatabase instance;

    public static FrameLESSDatabase get(Context context) {
        FrameLESSDatabase current = instance;
        if (current != null) return current;
        synchronized (FrameLESSDatabase.class) {
            current = instance;
            if (current == null) {
                current = Room.databaseBuilder(
                        context.getApplicationContext(),
                        FrameLESSDatabase.class,
                        "frameless_news_cache.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build();
                instance = current;
            }
            return current;
        }
    }
}
