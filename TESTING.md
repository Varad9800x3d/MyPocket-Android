# Device test checklist

Before relying on this app for real records, test these flows on an emulator or spare device:

1. Add income, restart the app, and confirm the balance remains.
2. Spend part of the balance; verify spending more than the available balance is rejected.
3. Set the balance to a known amount and verify the adjustment.
4. Add an inventory item with quantity greater than one; verify total inventory value.
5. Edit the item, search for it, and remove it.
6. Sell part of an item's quantity and verify the remaining quantity and balance increase.
7. Sell the remaining quantity and verify the item disappears.
8. Use Undo immediately after an action; verify the previous records return.
9. Export a JSON backup, clear app data on a test installation, and restore the backup.
10. Restore a backup made by the original Windows MyPocket app and compare the balance and inventory.
11. Use each price-research condition and verify the browser opens.
12. Make changes on two different calendar days to check that the history chart displays multiple points.

The app has not yet passed this on-device checklist. In particular, test database migration from the starter build before using any existing starter database you need to preserve. The migration adds the inventory quantity column and the daily snapshots table.
