package com.varad.mypocket.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MyPocketDao {
    @Query("SELECT * FROM pocket_entries ORDER BY createdAt DESC")
    fun observeEntries(): Flow<List<PocketEntry>>

    @Insert
    suspend fun addEntry(entry: PocketEntry)

    @Query("SELECT * FROM inventory_items ORDER BY createdAt DESC")
    fun observeInventory(): Flow<List<InventoryItem>>

    @Insert
    suspend fun addInventoryItem(item: InventoryItem)

    @Query("UPDATE inventory_items SET name=:name, quantity=:quantity, estimatedValuePaise=:price, note=:note WHERE id=:id")
    suspend fun updateInventoryItem(id: Long, name: String, quantity: Int, price: Long, note: String)

    @Query("DELETE FROM inventory_items WHERE id = :itemId")
    suspend fun deleteInventoryItem(itemId: Long)

    @Query("SELECT * FROM daily_snapshots ORDER BY date ASC")
    fun observeSnapshots(): Flow<List<DailySnapshot>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSnapshot(snapshot: DailySnapshot)

    @Query("DELETE FROM pocket_entries") suspend fun clearEntries()
    @Query("DELETE FROM inventory_items") suspend fun clearInventory()
    @Query("DELETE FROM daily_snapshots") suspend fun clearSnapshots()

    @Insert suspend fun insertEntries(items: List<PocketEntry>)
    @Insert suspend fun insertInventory(items: List<InventoryItem>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSnapshots(items: List<DailySnapshot>)

    @Transaction
    suspend fun replaceAll(entries: List<PocketEntry>, inventory: List<InventoryItem>, snapshots: List<DailySnapshot>) {
        clearEntries(); clearInventory(); clearSnapshots()
        if (entries.isNotEmpty()) insertEntries(entries)
        if (inventory.isNotEmpty()) insertInventory(inventory)
        if (snapshots.isNotEmpty()) insertSnapshots(snapshots)
    }
}
