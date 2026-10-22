package com.louay.storepos.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ProductEntity::class,
        InventoryEntity::class,
        CustomerEntity::class,
        InvoiceEntity::class,
        InvoiceItemEntity::class,
        PaymentEntity::class,
        DebtEntity::class,
        SettingEntity::class,
        ReturnEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun customerDao(): CustomerDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun invoiceItemDao(): InvoiceItemDao
    abstract fun paymentDao(): PaymentDao
    abstract fun debtDao(): DebtDao
    abstract fun settingDao(): SettingDao
    abstract fun returnDao(): ReturnDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /**
         * v1 → v2 (app v1.5): products gain a nullable barcode column and the new
         * `returns` table (table #9) appears. The CREATE TABLE below mirrors exactly
         * what Room generates for [ReturnEntity] on a fresh v2 install (same column
         * order, types and nullability), so migrated and fresh schemas are identical.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN barcode TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `returns` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`invoiceId` INTEGER NOT NULL, " +
                        "`customerId` INTEGER, " +
                        "`total` INTEGER NOT NULL, " +
                        "`itemsJson` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "storepos.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
