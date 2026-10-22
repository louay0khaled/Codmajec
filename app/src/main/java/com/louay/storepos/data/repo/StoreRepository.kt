package com.louay.storepos.data.repo

import androidx.room.withTransaction
import com.louay.storepos.data.local.AppDatabase
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.data.local.InventoryEntity
import com.louay.storepos.data.local.ProductEntity
import com.louay.storepos.data.local.ProductWithStock
import kotlinx.coroutines.flow.Flow

/** Products, stock and customers — the catalog side of the store. */
class StoreRepository(private val db: AppDatabase) {

    private val productDao = db.productDao()
    private val inventoryDao = db.inventoryDao()
    private val customerDao = db.customerDao()

    // ---- Products + inventory ----

    fun observeProductsWithStock(): Flow<List<ProductWithStock>> = productDao.observeWithStock()

    fun observeProductCount(): Flow<Int> = productDao.observeCount()

    fun observeInventoryValue(): Flow<Double> = inventoryDao.observeInventoryValue()

    suspend fun getProduct(id: Long): ProductEntity? = productDao.getById(id)

    /** Exact barcode lookup (POS scan, inventory scan, duplicate-code warning). */
    suspend fun getByBarcode(barcode: String): ProductEntity? =
        productDao.getByBarcode(barcode.trim())

    /** Creates the product and its linked inventory row atomically. Returns the new product id. */
    suspend fun addProduct(product: ProductEntity, initialQuantity: Double): Long {
        return db.withTransaction {
            val id = productDao.insert(product)
            inventoryDao.upsert(InventoryEntity(productId = id, quantity = initialQuantity))
            id
        }
    }

    /** Updates product fields; when [newQuantity] is given the stock row is overwritten too. */
    suspend fun updateProduct(product: ProductEntity, newQuantity: Double?) {
        db.withTransaction {
            productDao.update(product)
            if (newQuantity != null) {
                inventoryDao.upsert(InventoryEntity(productId = product.id, quantity = newQuantity))
            }
        }
    }

    /** Deletes the product; its inventory row goes away via the FK cascade. */
    suspend fun deleteProduct(product: ProductEntity) = productDao.delete(product)

    suspend fun stockOf(productId: Long): Double = inventoryDao.getQuantity(productId) ?: 0.0

    // ---- Customers ----

    fun observeCustomers(): Flow<List<CustomerEntity>> = customerDao.observeAll()

    fun observeCustomerCount(): Flow<Int> = customerDao.observeCount()

    fun observeCustomer(id: Long): Flow<CustomerEntity?> = customerDao.observeById(id)

    suspend fun getCustomer(id: Long): CustomerEntity? = customerDao.getById(id)

    suspend fun addCustomer(customer: CustomerEntity): Long = customerDao.insert(customer)

    suspend fun updateCustomer(customer: CustomerEntity) = customerDao.update(customer)

    suspend fun deleteCustomer(customer: CustomerEntity) = customerDao.delete(customer)
}
