package dev.anxkhn.localscale.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import dev.anxkhn.localscale.data.model.MeasurementEntity
import dev.anxkhn.localscale.data.model.ProfileEntity
import dev.anxkhn.localscale.domain.Sex
import dev.anxkhn.localscale.domain.UserMode

class Converters {
    @TypeConverter fun sexToInt(value: Sex) = value.protocol
    @TypeConverter fun intToSex(value: Int) = Sex.fromProtocol(value)
    @TypeConverter fun modeToInt(value: UserMode) = value.protocol
    @TypeConverter fun intToMode(value: Int) = UserMode.fromProtocol(value)
}

@Database(
    entities = [ProfileEntity::class, MeasurementEntity::class],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileDao
    abstract fun measurements(): MeasurementDao

    companion object {
        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(context, AppDatabase::class.java, "localscale.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
