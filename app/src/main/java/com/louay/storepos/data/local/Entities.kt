package com.louay.storepos.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Units supported by the shop (Arabic display values stored as-is). */
object Units {
    const val BOX = "علبة"
    const val KILO = "كيلو"
    const val PIECE = "قطعة"
    val ALL = listOf(BOX, KILO, PIECE)
}

object PaymentModes {
    const val FULL = "FULL"       // paid in full
    const val PARTIAL = "PARTIAL" // partially paid, remainder is debt
    const val CREDIT = "CREDIT"   // nothing paid, full amount is debt

    /** Arabic display label for a stored mode (sales lists and Excel exports). */
    fun label(mode: String): String = when (mode) {
        FULL -> "مدفوع كاملًا"
        PARTIAL -> "دفع جزئي"
        CREDIT -> "آجل"
        else -> mode
    }
}

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val unit: String,
    val purchasePrice: Double,
    val sellPrice: Double,
    val imagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "inventory",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("productId")]
)
data class InventoryEntity(
    @PrimaryKey val productId: Long,
    val quantity: Double
)

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "invoices")
data class InvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serial: String,
    val customerId: Long? = null,
    val customerName: String,
    val customerPhone: String,
    val total: Double,
    val paid: Double,
    val remaining: Double,
    val paymentMode: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "invoice_items",
    foreignKeys = [
        ForeignKey(
            entity = InvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("invoiceId"), Index("productId")]
)
data class InvoiceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val productId: Long,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitPrice: Double,
    val lineTotal: Double
)

@Entity(tableName = "payments", indices = [Index("customerId")])
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val invoiceId: Long? = null,
    val amount: Double,
    val createdAt: Long = System.currentTimeMillis(),
    val note: String = ""
)

@Entity(tableName = "debts", indices = [Index("customerId")])
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val invoiceId: Long,
    val amount: Double,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "settings")
data class SettingEntity(
    @PrimaryKey val key: String,
    val value: String
)

/** Product joined with its live stock quantity and total sold quantity. */
data class ProductWithStock(
    val id: Long,
    val name: String,
    val unit: String,
    val purchasePrice: Double,
    val sellPrice: Double,
    val imagePath: String?,
    val createdAt: Long,
    val quantity: Double,
    val soldQty: Double
)

/** Ready-made invoice with its items, for detail / PDF / sharing. */
data class InvoiceWithItems(
    val invoice: InvoiceEntity,
    val items: List<InvoiceItemEntity>
)
