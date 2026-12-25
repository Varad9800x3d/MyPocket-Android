package com.varad.mypocket.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pocket_entries")
data class PocketEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amountPaise: Long,
    val kind: String, // INCOME, SPEND, ADJUSTMENT, SALE
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "inventory_items")
data class InventoryItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val quantity: Int,
    val estimatedValuePaise: Long,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_snapshots")
data class DailySnapshot(
    @PrimaryKey val date: String,
    val balancePaise: Long,
    val inventoryPaise: Long
)
