package com.varad.mypocket

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.varad.mypocket.data.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = MyPocketDatabase.get(this).dao()
        setContent {
            val vm: PocketViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(c: Class<T>): T = PocketViewModel(dao) as T
            })
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF315C9B), secondary = Color(0xFF557B69))) {
                PocketApp(vm)
            }
        }
    }
}

private data class PocketBackup(val entries: List<PocketEntry>, val items: List<InventoryItem>, val snapshots: List<DailySnapshot>)

class PocketViewModel(private val dao: MyPocketDao) : ViewModel() {
    val entries = dao.observeEntries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val inventory = dao.observeInventory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val snapshots = dao.observeSnapshots().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    var message by mutableStateOf<String?>(null); private set
    private var undoState: PocketBackup? = null
    var canUndo by mutableStateOf(false); private set
    fun clearMessage() { message = null }
    private fun rememberUndo(e: List<PocketEntry>, i: List<InventoryItem>, s: List<DailySnapshot>) { undoState = PocketBackup(e, i, s); canUndo = true }
    private suspend fun snapshot(balance: Long, inv: Long) {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        dao.putSnapshot(DailySnapshot(date, balance, inv))
    }
    private suspend fun record(e: List<PocketEntry>, i: List<InventoryItem>, s: List<DailySnapshot>, title: String, amount: Long, balance: Long) {
        rememberUndo(e, i, s)
        dao.addEntry(PocketEntry(title = title, amountPaise = amount, kind = if (amount >= 0) "INCOME" else "SPEND"))
        snapshot(balance, i.sumOf { it.quantity.toLong() * it.estimatedValuePaise })
    }
    fun addMoney(title: String, amount: Long, current: List<PocketEntry>, items: List<InventoryItem>, history: List<DailySnapshot>, spend: Boolean = false) = viewModelScope.launch {
        if (amount <= 0L) { message = "Enter an amount greater than zero."; return@launch }
        val balance = current.sumOf { it.amountPaise } + if (spend) -amount else amount
        if (spend && amount > current.sumOf { it.amountPaise }) { message = "You do not have enough balance. Use Set balance if your current amount is different."; return@launch }
        rememberUndo(current, items, history)
        dao.addEntry(PocketEntry(title = title.ifBlank { if (spend) "Spent" else "Money in" }, amountPaise = if (spend) -amount else amount, kind = if (spend) "SPEND" else "INCOME"))
        snapshot(balance, items.sumOf { it.quantity.toLong() * it.estimatedValuePaise }); message = "Saved"
    }
    fun setBalance(target: Long, current: List<PocketEntry>, items: List<InventoryItem>, history: List<DailySnapshot>) = viewModelScope.launch {
        if (target < 0) { message = "Balance cannot be negative."; return@launch }
        val old = current.sumOf { it.amountPaise }; if (old == target) return@launch
        rememberUndo(current, items, history)
        dao.addEntry(PocketEntry(title = "Balance adjusted", amountPaise = target - old, kind = "ADJUSTMENT"))
        snapshot(target, items.sumOf { it.quantity.toLong() * it.estimatedValuePaise }); message = "Balance updated"
    }
    fun saveItem(id: Long?, name: String, qty: Int, price: Long, note: String, e: List<PocketEntry>, items: List<InventoryItem>, h: List<DailySnapshot>) = viewModelScope.launch {
        if (name.isBlank() || qty < 1 || price < 0) { message = "Enter a name, quantity and non-negative value."; return@launch }
        rememberUndo(e, items, h)
        if (id == null) dao.addInventoryItem(InventoryItem(name = name.trim(), quantity = qty, estimatedValuePaise = price, note = note.trim()))
        else dao.updateInventoryItem(id, name.trim(), qty, price, note.trim())
        snapshot(e.sumOf { it.amountPaise }, items.filterNot { it.id == id }.sumOf { it.quantity.toLong() * it.estimatedValuePaise } + qty.toLong() * price)
        message = "Item saved"
    }
    fun sell(item: InventoryItem, qty: Int, actualPrice: Long, e: List<PocketEntry>, items: List<InventoryItem>, h: List<DailySnapshot>) = viewModelScope.launch {
        if (qty !in 1..item.quantity || actualPrice < 0) { message = "Check the quantity and sale price."; return@launch }
        rememberUndo(e, items, h)
        val total = qty.toLong() * actualPrice
        if (qty == item.quantity) dao.deleteInventoryItem(item.id)
        else dao.updateInventoryItem(item.id, item.name, item.quantity - qty, item.estimatedValuePaise, item.note)
        dao.addEntry(PocketEntry(title = "Sold $qty × ${item.name}", amountPaise = total, kind = "SALE"))
        snapshot(e.sumOf { it.amountPaise } + total, items.sumOf { it.quantity.toLong() * it.estimatedValuePaise } - qty.toLong() * item.estimatedValuePaise)
        message = "Sale recorded"
    }
    fun remove(item: InventoryItem, e: List<PocketEntry>, items: List<InventoryItem>, h: List<DailySnapshot>) = viewModelScope.launch {
        rememberUndo(e, items, h); dao.deleteInventoryItem(item.id)
        snapshot(e.sumOf { it.amountPaise }, items.filterNot { it.id == item.id }.sumOf { it.quantity.toLong() * it.estimatedValuePaise }); message = "Item removed"
    }
    fun undo() = viewModelScope.launch {
        val old = undoState ?: return@launch
        dao.replaceAll(old.entries, old.items, old.snapshots); undoState = null; canUndo = false; message = "Last change undone"
    }
    fun exportJson(e: List<PocketEntry>, i: List<InventoryItem>, s: List<DailySnapshot>): String {
        val root = JSONObject().put("format", "mypocket-android-v1")
        val balance = e.sumOf { it.amountPaise }
        root.put("rev", 0).put("currency", "₹").put("balance", balance / 100.0)
        root.put("entries", JSONArray().apply { e.forEach { put(JSONObject().put("title", it.title).put("amountPaise", it.amountPaise).put("kind", it.kind).put("note", it.note).put("createdAt", it.createdAt)) } })
        root.put("items", JSONArray().apply { i.forEach { put(JSONObject().put("id", it.id.toString(36)).put("name", it.name).put("qty", it.quantity).put("quantity", it.quantity).put("price", it.estimatedValuePaise / 100.0).put("estimatedValuePaise", it.estimatedValuePaise).put("note", it.note).put("createdAt", it.createdAt)) } })
        root.put("log", JSONArray().apply { e.take(500).forEach { put(JSONObject().put("date", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(it.createdAt))).put("text", it.title).put("amount", it.amountPaise / 100.0)) } })
        root.put("snapshots", JSONArray().apply { s.forEach { put(JSONObject().put("date", it.date).put("balancePaise", it.balancePaise).put("inventoryPaise", it.inventoryPaise)) } })
        root.put("history", JSONArray().apply { s.forEach { put(JSONObject().put("d", it.date).put("bal", it.balancePaise / 100.0).put("inv", it.inventoryPaise / 100.0)) } })
        return root.toString(2)
    }
    fun importJson(raw: String) = viewModelScope.launch {
        try {
            val root = JSONObject(raw)
            val es = mutableListOf<PocketEntry>(); val iset = mutableListOf<InventoryItem>(); val hs = mutableListOf<DailySnapshot>()
            if (root.optString("format") == "mypocket-android-v1") {
                val ea = root.getJSONArray("entries")
                for (n in 0 until ea.length()) { val x = ea.getJSONObject(n); es += PocketEntry(title=x.getString("title"), amountPaise=x.getLong("amountPaise"), kind=x.getString("kind"), note=x.optString("note"), createdAt=x.optLong("createdAt", System.currentTimeMillis())) }
                val ia = root.getJSONArray("items")
                for (n in 0 until ia.length()) { val x = ia.getJSONObject(n); iset += InventoryItem(name=x.getString("name"), quantity=x.getInt("quantity"), estimatedValuePaise=x.getLong("estimatedValuePaise"), note=x.optString("note"), createdAt=x.optLong("createdAt", System.currentTimeMillis())) }
                val ha = root.getJSONArray("snapshots")
                for (n in 0 until ha.length()) { val x = ha.getJSONObject(n); hs += DailySnapshot(x.getString("date"), x.getLong("balancePaise"), x.getLong("inventoryPaise")) }
            } else if (root.has("balance") && root.has("items")) {
                // Import the JSON backup format created by the original Go desktop app.
                val ia = root.getJSONArray("items")
                for (n in 0 until ia.length()) { val x = ia.getJSONObject(n); val q=x.optInt("qty", 1); val p=(x.optDouble("price", 0.0)*100).toLong(); iset += InventoryItem(name=x.getString("name"), quantity=q, estimatedValuePaise=p, note=x.optString("note")) }
                val la = root.optJSONArray("log") ?: JSONArray(); var logged = 0L
                for (n in 0 until la.length()) { val x=la.getJSONObject(n); val a=(x.optDouble("amount",0.0)*100).toLong(); logged += a; val date=x.optString("date"); val parsed=runCatching { SimpleDateFormat("yyyy-MM-dd",Locale.US).parse(date)?.time }.getOrNull() ?: System.currentTimeMillis(); es += PocketEntry(title=x.optString("text","Imported activity"), amountPaise=a, kind=if(a<0) "SPEND" else "INCOME", createdAt=parsed) }
                val target=(root.getDouble("balance")*100).toLong(); val difference=target-logged
                if (difference != 0L) es += PocketEntry(title="Imported opening balance adjustment", amountPaise=difference, kind="ADJUSTMENT")
                val ha=root.optJSONArray("history") ?: JSONArray()
                for(n in 0 until ha.length()) { val x=ha.getJSONObject(n); hs += DailySnapshot(x.getString("d"),(x.getDouble("bal")*100).toLong(),(x.getDouble("inv")*100).toLong()) }
            } else error("Unsupported backup")
            require(es.size < 100_000 && iset.size < 100_000 && hs.size < 100_000 && iset.all { it.name.isNotBlank() && it.quantity > 0 && it.estimatedValuePaise >= 0 })
            dao.replaceAll(es, iset, hs); undoState = null; canUndo = false; message = "Backup restored"
        } catch (_: Exception) { message = "Could not restore: invalid or unsupported MyPocket backup." }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PocketApp(vm: PocketViewModel) {
    val context = LocalContext.current
    val entries by vm.entries.collectAsStateWithLifecycle(); val inventory by vm.inventory.collectAsStateWithLifecycle(); val history by vm.snapshots.collectAsStateWithLifecycle()
    val balance = entries.sumOf { it.amountPaise }; val invValue = inventory.sumOf { it.quantity.toLong() * it.estimatedValuePaise }; val netWorth = balance + invValue
    var tab by remember { mutableStateOf(0) }; var dialog by remember { mutableStateOf<String?>(null) }; var selected by remember { mutableStateOf<InventoryItem?>(null) }
    var name by remember { mutableStateOf("") }; var qty by remember { mutableStateOf("1") }; var price by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var title by remember { mutableStateOf("") }; var amount by remember { mutableStateOf("") }; var search by remember { mutableStateOf("") }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? -> if (uri != null) context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(vm.exportJson(entries, inventory, history)) } }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? -> if (uri != null) context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { vm.importJson(it.readText()) } }
    fun clearFields() { name=""; qty="1"; price=""; note=""; title=""; amount="" }
    Scaffold(topBar = { TopAppBar(title = { Text("MyPocket", fontWeight = FontWeight.Bold) }, actions = {
        TextButton(onClick = { vm.undo() }, enabled = vm.canUndo) { Text("Undo") }
        TextButton(onClick = { exportLauncher.launch("mypocket-backup.json") }) { Text("Backup") }
        TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }) { Text("Restore") }
    }) }, bottomBar = { NavigationBar { listOf("Overview", "Inventory", "History").forEachIndexed { index, label -> NavigationBarItem(selected = tab == index, onClick = { tab = index }, icon = { Text(listOf("₹", "▦", "⌁")[index]) }, label = { Text(label) }) } } }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
            if (vm.message != null) { Text(vm.message!!, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().clickable { vm.clearMessage() }.padding(vertical = 6.dp)) }
            when (tab) {
                0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                    item { Text("Your money and things", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    item { SummaryCard("Pocket balance", balance) }
                    item { SummaryCard("Inventory value", invValue) }
                    item { SummaryCard("Net worth", netWorth, true) }
                    item { Text("Money", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Button(onClick = { dialog="income" }) { Text("Money in") }; OutlinedButton(onClick = { dialog="spend" }) { Text("Spend") }; OutlinedButton(onClick = { amount=(balance/100.0).toString(); dialog="set" }) { Text("Set balance") } } }
                    item { Text("Recent activity", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                    if (entries.isEmpty()) item { EmptyText("No activity yet. Add money or set your current balance.") }
                    items(entries.take(12), key = { it.id }) { e -> ListItem(headlineContent = { Text(e.title) }, supportingContent = { Text(e.kind.lowercase().replaceFirstChar { it.uppercase() }) }, trailingContent = { Text(money(e.amountPaise), color = if (e.amountPaise < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }) }
                }
                1 -> Column(Modifier.fillMaxSize()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) { Text("Inventory", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Button(onClick = { selected=null; clearFields(); dialog="item" }) { Text("+ Add item") } }
                    OutlinedTextField(search, { search=it }, modifier=Modifier.fillMaxWidth(), label={ Text("Search inventory") }, singleLine=true)
                    Text("${inventory.size} items · ${money(invValue)}", modifier=Modifier.padding(vertical=8.dp), color=MaterialTheme.colorScheme.onSurfaceVariant)
                    val filtered = inventory.filter { (it.name+" "+it.note).contains(search, true) }
                    if (filtered.isEmpty()) EmptyText(if (search.isBlank()) "Your inventory is empty. Add something you own and might sell." else "No matching items.")
                    else LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) { items(filtered, key={it.id}) { item -> InventoryCard(item, onEdit={ selected=item; name=item.name; qty=item.quantity.toString(); price=(item.estimatedValuePaise/100.0).toString(); note=item.note; dialog="item" }, onSell={ selected=item; qty="1"; price=(item.estimatedValuePaise/100.0).toString(); dialog="sell" }, onRemove={ selected=item; dialog="remove" }, onPrice={ selected=item; dialog="price" }) } }
                }
                else -> LazyColumn(verticalArrangement=Arrangement.spacedBy(12.dp), contentPadding=PaddingValues(vertical=12.dp)) {
                    item { Text("Net worth history", style=MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold) }
                    item { if (history.size >= 2) HistoryChart(history) else EmptyText("Your chart will appear after snapshots are recorded on at least two different days.") }
                    items(history.reversed()) { s -> ListItem(headlineContent={Text(s.date)}, supportingContent={Text("Pocket ${money(s.balancePaise)} · Inventory ${money(s.inventoryPaise)}")}, trailingContent={Text(money(s.balancePaise+s.inventoryPaise), fontWeight=FontWeight.Bold)}) }
                }
            }
        }
    }
    if (dialog != null) {
        val d = dialog!!
        AlertDialog(onDismissRequest={dialog=null}, title={ Text(when(d){"income"->"Money in";"spend"->"Spend money";"set"->"Set pocket balance";"item"->if(selected==null) "Add inventory item" else "Edit inventory item";"sell"->"Sell ${selected?.name}";"price"->"Research ${selected?.name}";else->"Remove item?"}) },
            text={ Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                when(d) {
                    "income", "spend", "set" -> { if(d!="set") OutlinedTextField(title,{title=it},label={Text("Description (optional)")},singleLine=true); OutlinedTextField(amount,{amount=it},label={Text("Amount (₹)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true) }
                    "item" -> { OutlinedTextField(name,{name=it},label={Text("Item name")},singleLine=true); OutlinedTextField(qty,{qty=it},label={Text("Quantity")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true); OutlinedTextField(price,{price=it},label={Text("Estimated price per item (₹)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true); OutlinedTextField(note,{note=it},label={Text("Note (optional)")}) }
                    "sell" -> { OutlinedTextField(qty,{qty=it},label={Text("Quantity to sell (max ${selected?.quantity})")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true); OutlinedTextField(price,{price=it},label={Text("Actual sale price per item (₹)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true); Text("Sale proceeds will be added to your pocket balance.") }
                    "price" -> { Text("Choose which market you want to research. This opens a web search; results are estimates, not verified offers."); listOf("New", "Second hand", "Refurbished").forEach { condition -> OutlinedButton(onClick={ val query = "${selected?.name.orEmpty()} $condition price India"; context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))) }) { Text("Search $condition prices") } } }
                    "remove" -> Text("This removes the item from inventory without adding money to your balance.")
                }
            } }, confirmButton={ TextButton(onClick={
                val cents = ((priceOrAmount(d, amount, price)) * 100.0).toLongOrNullSafe()
                when(d) {
                    "income" -> vm.addMoney(title,cents,entries,inventory,history)
                    "spend" -> vm.addMoney(title,cents,entries,inventory,history,true)
                    "set" -> vm.setBalance(cents,entries,inventory,history)
                    "item" -> vm.saveItem(selected?.id,name,qty.toIntOrNull()?:0,((price.toDoubleOrNull()?:-1.0)*100).toLong(),note,entries,inventory,history)
                    "sell" -> selected?.let { vm.sell(it,qty.toIntOrNull()?:0,((price.toDoubleOrNull()?:-1.0)*100).toLong(),entries,inventory,history) }
                    "remove" -> selected?.let { vm.remove(it,entries,inventory,history) }
                    "price" -> Unit
                }; dialog=null
            }) { Text(if(d=="remove") "Remove" else if(d=="sell") "Sell" else if(d=="price") "Close" else "Save") } }, dismissButton={ TextButton(onClick={dialog=null}) { Text("Cancel") } })
    }
}

private fun priceOrAmount(dialog: String, amount: String, price: String) = if (dialog == "item" || dialog == "sell") price.toDoubleOrNull() ?: -1.0 else amount.toDoubleOrNull() ?: -1.0
private fun Double.toLongOrNullSafe(): Long = if (isFinite() && this >= 0 && this <= 1.0e12) this.toLong() else -1L
private fun money(paise: Long): String = "₹" + String.format(Locale("en", "IN"), "%,.2f", paise / 100.0)

@Composable private fun SummaryCard(label: String, value: Long, prominent: Boolean = false) {
    ElevatedCard(Modifier.fillMaxWidth(), shape=RoundedCornerShape(18.dp)) { Column(Modifier.padding(18.dp)) { Text(label, color=MaterialTheme.colorScheme.onSurfaceVariant); Text(money(value), style=if(prominent) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold) } }
}
@Composable private fun EmptyText(text: String) { Text(text, color=MaterialTheme.colorScheme.onSurfaceVariant, modifier=Modifier.fillMaxWidth().padding(18.dp)) }
@Composable private fun InventoryCard(item: InventoryItem, onEdit:()->Unit, onSell:()->Unit, onRemove:()->Unit, onPrice:()->Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) { Column(Modifier.weight(1f)) { Text(item.name, fontWeight=FontWeight.Bold, style=MaterialTheme.typography.titleMedium); Text("${item.quantity} × ${money(item.estimatedValuePaise)} = ${money(item.quantity*item.estimatedValuePaise)}", color=MaterialTheme.colorScheme.onSurfaceVariant) }; Text(money(item.quantity*item.estimatedValuePaise), fontWeight=FontWeight.Bold) }
        if(item.note.isNotBlank()) Text(item.note, style=MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { TextButton(onClick=onSell) { Text("Sell") }; TextButton(onClick=onEdit) { Text("Edit") }; TextButton(onClick=onRemove) { Text("Remove", color=MaterialTheme.colorScheme.error) }; TextButton(onClick=onPrice) { Text("Price research") } }
    } }
}
@Composable private fun HistoryChart(points: List<DailySnapshot>) {
    val max = (points.maxOfOrNull { it.balancePaise + it.inventoryPaise } ?: 1L).coerceAtLeast(1L).toFloat()
    Canvas(Modifier.fillMaxWidth().height(190.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(12.dp)) {
        val pts = points.takeLast(30); if(pts.isEmpty()) return@Canvas
        fun y(v: Long) = size.height - (v.toFloat()/max)*size.height
        val step = if(pts.size==1) 0f else size.width/(pts.size-1)
        for(i in 0 until pts.size-1) {
            val a=pts[i]; val b=pts[i+1]; val x1=i*step; val x2=(i+1)*step
            drawLine(Color(0xFF315C9B), Offset(x1,y(a.balancePaise+a.inventoryPaise)), Offset(x2,y(b.balancePaise+b.inventoryPaise)), 4.dp.toPx(), cap=StrokeCap.Round)
            drawLine(Color(0xFF55836C), Offset(x1,y(a.balancePaise)), Offset(x2,y(b.balancePaise)), 3.dp.toPx(), cap=StrokeCap.Round)
        }
    }
}
