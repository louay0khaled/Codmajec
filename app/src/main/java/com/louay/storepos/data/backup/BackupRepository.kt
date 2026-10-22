package com.louay.storepos.data.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.louay.storepos.data.local.AppDatabase
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.data.local.DebtEntity
import com.louay.storepos.data.local.InventoryEntity
import com.louay.storepos.data.local.InvoiceEntity
import com.louay.storepos.data.local.InvoiceItemEntity
import com.louay.storepos.data.local.PaymentEntity
import com.louay.storepos.data.local.ProductEntity
import com.louay.storepos.data.local.ReturnEntity
import com.louay.storepos.data.local.SettingEntity
import com.louay.storepos.util.Numbers
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Full JSON backup of every Room table plus product images (Base64),
 * exported to Downloads/StorePOS/backup_YYYYMMDD.json and importable back
 * (import wipes the database first — the UI asks for confirmation).
 * Uses org.json only; no serialization library.
 */
class BackupRepository(
    private val context: Context,
    private val db: AppDatabase
) {

    suspend fun buildBackupJson(): String {
        val root = JSONObject()
        root.put("app", "StorePOS")
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())

        root.put("products", JSONArray().apply {
            db.productDao().getAllOnce().forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id); put("name", p.name); put("unit", p.unit)
                    put("purchasePrice", p.purchasePrice); put("sellPrice", p.sellPrice)
                    put("imageFile", p.imagePath?.let { File(it).name } ?: JSONObject.NULL)
                    put("createdAt", p.createdAt)
                    put("barcode", p.barcode ?: JSONObject.NULL)
                })
            }
        })
        root.put("inventory", JSONArray().apply {
            db.inventoryDao().getAllOnce().forEach { row ->
                put(JSONObject().apply {
                    put("productId", row.productId); put("quantity", row.quantity)
                })
            }
        })
        root.put("customers", JSONArray().apply {
            db.customerDao().getAllOnce().forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("name", c.name); put("phone", c.phone)
                    put("createdAt", c.createdAt)
                })
            }
        })
        root.put("invoices", JSONArray().apply {
            db.invoiceDao().getAllOnce().forEach { inv ->
                put(JSONObject().apply {
                    put("id", inv.id); put("serial", inv.serial)
                    put("customerId", inv.customerId ?: JSONObject.NULL)
                    put("customerName", inv.customerName); put("customerPhone", inv.customerPhone)
                    put("total", inv.total); put("paid", inv.paid); put("remaining", inv.remaining)
                    put("paymentMode", inv.paymentMode); put("createdAt", inv.createdAt)
                })
            }
        })
        root.put("invoice_items", JSONArray().apply {
            db.invoiceItemDao().getAllOnce().forEach { item ->
                put(JSONObject().apply {
                    put("id", item.id); put("invoiceId", item.invoiceId); put("productId", item.productId)
                    put("productName", item.productName); put("unit", item.unit)
                    put("quantity", item.quantity); put("unitPrice", item.unitPrice)
                    put("lineTotal", item.lineTotal)
                })
            }
        })
        root.put("payments", JSONArray().apply {
            db.paymentDao().getAllOnce().forEach { pay ->
                put(JSONObject().apply {
                    put("id", pay.id); put("customerId", pay.customerId)
                    put("invoiceId", pay.invoiceId ?: JSONObject.NULL)
                    put("amount", pay.amount); put("createdAt", pay.createdAt); put("note", pay.note)
                })
            }
        })
        root.put("debts", JSONArray().apply {
            db.debtDao().getAllOnce().forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id); put("customerId", d.customerId); put("invoiceId", d.invoiceId)
                    put("amount", d.amount); put("createdAt", d.createdAt)
                })
            }
        })
        root.put("returns", JSONArray().apply {
            db.returnDao().getAllOnce().forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id); put("invoiceId", r.invoiceId)
                    put("customerId", r.customerId ?: JSONObject.NULL)
                    put("total", r.total); put("itemsJson", r.itemsJson)
                    put("createdAt", r.createdAt)
                })
            }
        })
        root.put("settings", JSONArray().apply {
            db.settingDao().getAllOnce().forEach { s ->
                put(JSONObject().apply { put("key", s.key); put("value", s.value) })
            }
        })

        // Images keyed by plain file name so they can be re-homed on any device.
        val images = JSONObject()
        db.productDao().getAllOnce().mapNotNull { it.imagePath }.distinct().forEach { path ->
            val file = File(path)
            if (file.exists()) {
                images.put(file.name, Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
            }
        }
        root.put("images", images)
        return root.toString(2)
    }

    /**
     * Writes the standard backup JSON into cacheDir/shared/ so it can be sent through
     * the system share sheet (Telegram «الرسائل المحفوظة», Google Drive…) — the app
     * itself still holds no INTERNET permission; the user's chosen app does the sending.
     */
    suspend fun createShareBackupFile(): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "backup_${Numbers.todayFileStamp()}.json")
        file.writeText(buildBackupJson(), Charsets.UTF_8)
        file
    }

    /** ACTION_SEND intent for a backup file (FileProvider URI, JSON MIME type). */
    fun shareIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** Writes the backup JSON into Downloads/StorePOS and returns a user-facing location label. */
    suspend fun exportToDownloads(): String = withContext(Dispatchers.IO) {
        val json = buildBackupJson()
        val fileName = "backup_${Numbers.todayFileStamp()}.json"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/StorePOS")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("تعذر إنشاء ملف النسخة الاحتياطية")
            resolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                ?: error("تعذر كتابة ملف النسخة الاحتياطية")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "StorePOS"
            ).apply { mkdirs() }
            File(dir, fileName).writeText(json, Charsets.UTF_8)
        }
        "Downloads/StorePOS/$fileName"
    }

    /** Reads a backup JSON from [uri] and rebuilds the whole database from it. */
    suspend fun importFrom(uri: Uri) = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.readText()
            ?: error("تعذر قراءة ملف النسخة الاحتياطية")
        val root = JSONObject(text)
        require(root.optString("app") == "StorePOS") { "هذا الملف ليس نسخة احتياطية من متجري POS" }

        // Restore images first so product rows can point at real local paths.
        val productsDir = File(context.filesDir, "products").apply { mkdirs() }
        val restoredPaths = HashMap<String, String>()
        val images = root.optJSONObject("images") ?: JSONObject()
        val imageNames = images.keys()
        while (imageNames.hasNext()) {
            val name = imageNames.next()
            val bytes = Base64.decode(images.getString(name), Base64.NO_WRAP)
            val file = File(productsDir, name)
            file.writeBytes(bytes)
            restoredPaths[name] = file.absolutePath
        }

        db.clearAllTables()
        db.withTransaction {
            root.optJSONArray("settings")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    db.settingDao().put(SettingEntity(o.getString("key"), o.getString("value")))
                }
            }
            root.optJSONArray("products")?.let { arr ->
                val products = ArrayList<ProductEntity>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val imageFile = if (o.isNull("imageFile")) null else o.getString("imageFile")
                    products += ProductEntity(
                        id = o.getLong("id"),
                        name = o.getString("name"),
                        unit = o.getString("unit"),
                        purchasePrice = o.getDouble("purchasePrice"),
                        sellPrice = o.getDouble("sellPrice"),
                        imagePath = imageFile?.let { restoredPaths[it] },
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        // Backups from app ≤1.4 have no barcode key — restore as none.
                        barcode = if (o.has("barcode") && !o.isNull("barcode")) {
                            o.getString("barcode").ifBlank { null }
                        } else null
                    )
                }
                if (products.isNotEmpty()) db.productDao().insertAll(products)
            }
            root.optJSONArray("inventory")?.let { arr ->
                val rows = ArrayList<InventoryEntity>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    rows += InventoryEntity(o.getLong("productId"), o.getDouble("quantity"))
                }
                if (rows.isNotEmpty()) db.inventoryDao().upsertAll(rows)
            }
            root.optJSONArray("customers")?.let { arr ->
                val customers = ArrayList<CustomerEntity>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    customers += CustomerEntity(
                        id = o.getLong("id"),
                        name = o.getString("name"),
                        phone = o.getString("phone"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
                if (customers.isNotEmpty()) db.customerDao().insertAll(customers)
            }
            root.optJSONArray("invoices")?.let { arr ->
                val invoices = ArrayList<InvoiceEntity>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    invoices += InvoiceEntity(
                        id = o.getLong("id"),
                        serial = o.getString("serial"),
                        customerId = if (o.isNull("customerId")) null else o.getLong("customerId"),
                        customerName = o.getString("customerName"),
                        customerPhone = o.optString("customerPhone", ""),
                        total = o.getDouble("total"),
                        paid = o.getDouble("paid"),
                        remaining = o.getDouble("remaining"),
                        paymentMode = o.getString("paymentMode"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
                if (invoices.isNotEmpty()) db.invoiceDao().insertAll(invoices)
            }
            root.optJSONArray("invoice_items")?.let { arr ->
                val items = ArrayList<InvoiceItemEntity>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    items += InvoiceItemEntity(
                        id = o.getLong("id"),
                        invoiceId = o.getLong("invoiceId"),
                        productId = o.getLong("productId"),
                        productName = o.getString("productName"),
                        unit = o.getString("unit"),
                        quantity = o.getDouble("quantity"),
                        unitPrice = o.getDouble("unitPrice"),
                        lineTotal = o.getDouble("lineTotal")
                    )
                }
                if (items.isNotEmpty()) db.invoiceItemDao().insertAll(items)
            }
            root.optJSONArray("payments")?.let { arr ->
                val payments = ArrayList<PaymentEntity>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    payments += PaymentEntity(
                        id = o.getLong("id"),
                        customerId = o.getLong("customerId"),
                        invoiceId = if (o.isNull("invoiceId")) null else o.getLong("invoiceId"),
                        amount = o.getDouble("amount"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        note = o.optString("note", "")
                    )
                }
                if (payments.isNotEmpty()) db.paymentDao().insertAll(payments)
            }
            root.optJSONArray("debts")?.let { arr ->
                val debts = ArrayList<DebtEntity>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    debts += DebtEntity(
                        id = o.getLong("id"),
                        customerId = o.getLong("customerId"),
                        invoiceId = o.getLong("invoiceId"),
                        amount = o.getDouble("amount"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
                if (debts.isNotEmpty()) db.debtDao().insertAll(debts)
            }
            root.optJSONArray("returns")?.let { arr ->
                val returns = ArrayList<ReturnEntity>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    returns += ReturnEntity(
                        id = o.getLong("id"),
                        invoiceId = o.getLong("invoiceId"),
                        customerId = if (o.isNull("customerId")) null else o.getLong("customerId"),
                        total = o.getLong("total"),
                        itemsJson = o.getString("itemsJson"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                }
                if (returns.isNotEmpty()) db.returnDao().insertAll(returns)
            }
        }
    }
}
