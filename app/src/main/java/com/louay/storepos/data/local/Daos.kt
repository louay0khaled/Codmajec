package com.louay.storepos.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Insert
    suspend fun insert(product: ProductEntity): Long

    @Insert
    suspend fun insertAll(products: List<ProductEntity>): List<Long>

    @Update
    suspend fun update(product: ProductEntity)

    @Delete
    suspend fun delete(product: ProductEntity)

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun getById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun getByBarcode(barcode: String): ProductEntity?

    /** Detaches every product from a category (category delete semantics, v1.6). */
    @Query("UPDATE products SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun detachCategory(categoryId: Long)

    @Query("SELECT * FROM products ORDER BY id DESC")
    fun observeAll(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY id DESC")
    suspend fun getAllOnce(): List<ProductEntity>

    @Query("SELECT COUNT(*) FROM products")
    fun observeCount(): Flow<Int>

    @Query(
        "SELECT p.id AS id, p.name AS name, p.unit AS unit, p.purchasePrice AS purchasePrice, " +
            "p.sellPrice AS sellPrice, p.imagePath AS imagePath, p.createdAt AS createdAt, " +
            "p.barcode AS barcode, p.categoryId AS categoryId, " +
            "(SELECT COUNT(*) FROM product_variants v WHERE v.productId = p.id) AS variantCount, " +
            // Effective sellable stock: variants' sum when the product has variants.
            "CASE WHEN EXISTS (SELECT 1 FROM product_variants v WHERE v.productId = p.id) " +
            "THEN (SELECT COALESCE(SUM(v.quantity), 0) FROM product_variants v WHERE v.productId = p.id) " +
            "ELSE COALESCE(i.quantity, 0) END AS quantity, " +
            "(SELECT COALESCE(SUM(ii.quantity), 0) FROM invoice_items ii WHERE ii.productId = p.id) AS soldQty " +
            "FROM products p LEFT JOIN inventory i ON i.productId = p.id ORDER BY p.id DESC"
    )
    fun observeWithStock(): Flow<List<ProductWithStock>>
}

@Dao
interface CategoryDao {
    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Insert
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>

    @Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories ORDER BY name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getAllOnce(): List<CategoryEntity>
}

@Dao
interface VariantDao {
    @Insert
    suspend fun insert(variant: ProductVariantEntity): Long

    @Insert
    suspend fun insertAll(variants: List<ProductVariantEntity>): List<Long>

    @Update
    suspend fun update(variant: ProductVariantEntity)

    @Delete
    suspend fun delete(variant: ProductVariantEntity)

    @Query("DELETE FROM product_variants WHERE productId = :productId")
    suspend fun deleteByProduct(productId: Long)

    @Query("SELECT * FROM product_variants WHERE id = :id")
    suspend fun getById(id: Long): ProductVariantEntity?

    /** Exact variant barcode lookup — resolved BEFORE product barcodes at the till. */
    @Query("SELECT * FROM product_variants WHERE barcode = :barcode LIMIT 1")
    suspend fun getByBarcode(barcode: String): ProductVariantEntity?

    @Query("SELECT * FROM product_variants WHERE productId = :productId ORDER BY id ASC")
    suspend fun getByProduct(productId: Long): List<ProductVariantEntity>

    @Query("SELECT * FROM product_variants WHERE productId = :productId ORDER BY id ASC")
    fun observeByProduct(productId: Long): Flow<List<ProductVariantEntity>>

    @Query("SELECT * FROM product_variants ORDER BY productId ASC, id ASC")
    fun observeAll(): Flow<List<ProductVariantEntity>>

    @Query("SELECT * FROM product_variants ORDER BY id ASC")
    suspend fun getAllOnce(): List<ProductVariantEntity>

    @Query("UPDATE product_variants SET quantity = :quantity WHERE id = :variantId")
    suspend fun setQuantity(variantId: Long, quantity: Double)
}

@Dao
interface InventoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: InventoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<InventoryEntity>)

    @Query("SELECT quantity FROM inventory WHERE productId = :productId")
    suspend fun getQuantity(productId: Long): Double?

    @Query("UPDATE inventory SET quantity = :quantity WHERE productId = :productId")
    suspend fun setQuantity(productId: Long, quantity: Double)

    @Query("SELECT * FROM inventory")
    fun observeAll(): Flow<List<InventoryEntity>>

    @Query("SELECT * FROM inventory")
    suspend fun getAllOnce(): List<InventoryEntity>

    /**
     * Stock value at purchase prices. Variant-less products value their inventory
     * row; variant-managed products value Σ variant stock at each variant's own
     * purchase price, falling back to the product's (v1.6 stock semantics).
     */
    @Query(
        "SELECT " +
            "COALESCE((SELECT SUM(i.quantity * p.purchasePrice) FROM inventory i " +
            "JOIN products p ON p.id = i.productId " +
            "WHERE NOT EXISTS (SELECT 1 FROM product_variants v WHERE v.productId = p.id)), 0) + " +
            "COALESCE((SELECT SUM(v.quantity * COALESCE(v.purchasePrice, p.purchasePrice)) " +
            "FROM product_variants v JOIN products p ON p.id = v.productId), 0)"
    )
    fun observeInventoryValue(): Flow<Double>
}

@Dao
interface CustomerDao {
    @Insert
    suspend fun insert(customer: CustomerEntity): Long

    @Insert
    suspend fun insertAll(customers: List<CustomerEntity>): List<Long>

    @Update
    suspend fun update(customer: CustomerEntity)

    @Delete
    suspend fun delete(customer: CustomerEntity)

    @Query("SELECT * FROM customers WHERE id = :id")
    suspend fun getById(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE id = :id")
    fun observeById(id: Long): Flow<CustomerEntity?>

    @Query("SELECT * FROM customers ORDER BY name ASC")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers ORDER BY id ASC")
    suspend fun getAllOnce(): List<CustomerEntity>

    @Query("SELECT COUNT(*) FROM customers")
    fun observeCount(): Flow<Int>
}

@Dao
interface InvoiceDao {
    @Insert
    suspend fun insert(invoice: InvoiceEntity): Long

    @Insert
    suspend fun insertAll(invoices: List<InvoiceEntity>): List<Long>

    @Query("SELECT * FROM invoices WHERE id = :id")
    suspend fun getById(id: Long): InvoiceEntity?

    @Query("SELECT * FROM invoices ORDER BY id DESC")
    fun observeAll(): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices WHERE customerId = :customerId ORDER BY id DESC")
    fun observeByCustomer(customerId: Long): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices ORDER BY id ASC")
    suspend fun getAllOnce(): List<InvoiceEntity>

    @Query("SELECT COALESCE(SUM(total), 0) FROM invoices WHERE customerId = :customerId")
    fun observeTotalByCustomer(customerId: Long): Flow<Double>

    @Query("SELECT COUNT(*) FROM invoices WHERE customerId = :customerId")
    fun observeCountByCustomer(customerId: Long): Flow<Int>
}

@Dao
interface InvoiceItemDao {
    @Insert
    suspend fun insertAll(items: List<InvoiceItemEntity>)

    @Query("SELECT * FROM invoice_items WHERE invoiceId = :invoiceId ORDER BY id ASC")
    suspend fun getByInvoice(invoiceId: Long): List<InvoiceItemEntity>

    @Query("SELECT * FROM invoice_items ORDER BY id ASC")
    suspend fun getAllOnce(): List<InvoiceItemEntity>
}

@Dao
interface PaymentDao {
    @Insert
    suspend fun insert(payment: PaymentEntity): Long

    @Insert
    suspend fun insertAll(payments: List<PaymentEntity>): List<Long>

    @Query("SELECT * FROM payments WHERE customerId = :customerId ORDER BY id DESC")
    fun observeByCustomer(customerId: Long): Flow<List<PaymentEntity>>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM payments WHERE customerId = :customerId")
    fun observeTotalByCustomer(customerId: Long): Flow<Double>

    /** Σ payments linked to one invoice (sale payments + prior return credits). */
    @Query("SELECT COALESCE(SUM(amount), 0) FROM payments WHERE invoiceId = :invoiceId")
    suspend fun totalByInvoice(invoiceId: Long): Double

    @Query("SELECT * FROM payments ORDER BY id ASC")
    suspend fun getAllOnce(): List<PaymentEntity>

    /** Total outstanding debt across all customers: their invoice totals minus all their payments. */
    @Query(
        "SELECT (SELECT COALESCE(SUM(total), 0) FROM invoices WHERE customerId IS NOT NULL) - " +
            "(SELECT COALESCE(SUM(amount), 0) FROM payments)"
    )
    fun observeOutstandingTotal(): Flow<Double>
}

@Dao
interface DebtDao {
    @Insert
    suspend fun insert(debt: DebtEntity): Long

    @Insert
    suspend fun insertAll(debts: List<DebtEntity>): List<Long>

    @Query("SELECT * FROM debts WHERE customerId = :customerId ORDER BY id DESC")
    fun observeByCustomer(customerId: Long): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts ORDER BY id ASC")
    suspend fun getAllOnce(): List<DebtEntity>
}

@Dao
interface ReturnDao {
    @Insert
    suspend fun insert(ret: ReturnEntity): Long

    @Insert
    suspend fun insertAll(returns: List<ReturnEntity>): List<Long>

    @Query("SELECT * FROM returns WHERE invoiceId = :invoiceId ORDER BY id ASC")
    suspend fun getByInvoice(invoiceId: Long): List<ReturnEntity>

    @Query("SELECT * FROM returns WHERE invoiceId = :invoiceId ORDER BY id DESC")
    fun observeByInvoice(invoiceId: Long): Flow<List<ReturnEntity>>

    @Query("SELECT * FROM returns ORDER BY id ASC")
    suspend fun getAllOnce(): List<ReturnEntity>

    @Query("SELECT COALESCE(SUM(total), 0) FROM returns")
    suspend fun sumAllOnce(): Long
}

@Dao
interface SettingDao {
    @Query("SELECT value FROM settings WHERE key = :key")
    suspend fun getValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(setting: SettingEntity)

    @Query("SELECT * FROM settings ORDER BY key ASC")
    suspend fun getAllOnce(): List<SettingEntity>
}
