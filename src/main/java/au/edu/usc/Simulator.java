package au.edu.usc;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Simulator for the Grocery Stock Management System.
 * Core idea: maintain three ledgers that match the spec’s access patterns:
 *  1) inventory:  Map<String, Deque<Batch>>
 *     - FIFO by batch for STOCK/ORDER/EXPIRE.
 *  2) sales: Map<String, Map<String, Deque<SaleRecord>>>
 *     - For RETURNS: LIFO by sale *at the exact sell price* (deque tail),
 *       and FIFO within each sale’s portions (the order in which batches were consumed).
 *  3) discounts:  Map<String, Deque<Integer>>
 *     - Per-item stack; only the last applied (top of stack) is active; DISCOUNT_END pops.
 * Key rules implemented:
 *  - STOCK adds FIFO batches (no expense yet; value held at cost).
 *  - ORDER removes FIFO from inventory, gains profit: sum(qty * (effectiveSell - cost)).
 *    * effectiveSell = sellPrice * (1 - topDiscount%/100) if a discount is active for the item.
 *  - EXPIRE removes FIFO from inventory and counts a LOSS: sum(qty * cost).
 *  - RETURN with a sell_price:
 *    * Match ONLY sales of the same item made at that sell_price.
 *    * Among those sales, reverse the most recent sale first (LIFO by sale).
 *    * Within that sale, reverse FIFO by its recorded portions (which mirror original FIFO stock).
 *    * Returned items are NOT added back to inventory. Only profit is "cancelled".
 *  - DISCOUNT pushes a % onto the per-item stack; only the last (top) is active.
 *  - DISCOUNT_END pops the most recent discount for the item.
 *  - CHECK prints current quantities per item (positive quantities only).
 *  - PROFIT prints total profit or loss so far.
 * Error conditions → immediately print "Profit/Loss: NA":
 *  - STOCK cost <= 0
 *  - ORDER sell price < 0
 *  - ORDER/EXPIRE quantity exceeds available inventory
 *  - RETURN quantity exceeds total quantity ordered for that item at that sell price
 */
public class Simulator {

    // FIFO inventory by item. Each Batch groups a quantity at a cost price.
    // Complexity: O(1) to add a batch; ORDER/EXPIRE touch only as many head batches as needed.
    private final Map<String, Deque<Batch>> inventory = new HashMap<>();

    // For RETURNS: sales are indexed by (item -> sellPriceToken -> deque of sale records).
    // LIFO: I pop from the tail of the deque at the given price.
    // Within each sale, I stored FIFO portions corresponding to the original FIFO stock consumption.
    // Sales history for RETURNS: item -> (sellPriceKey -> LIFO stack of sales)
    private final Map<String, Map<String, Deque<SaleRecord>>> sales = new HashMap<>();

    // Per-item discount stack. Only the last (top) applies. DISCOUNT_END pops once.
    private final Map<String, Deque<Integer>> discounts = new HashMap<>();

    // Running profit; updated incrementally on ORDER (+), EXPIRE (-), RETURN (-).
    private double profit = 0.0;

    // Track which items we've seen (so CHECK can print known items even if 0 later)
    private final Set<String> seenItems = new HashSet<>();

    /**
     * Run the simulation on a list of command lines and return the full output text.
     */
    public String run(List<String> lines) {
        StringBuilder out = new StringBuilder(); // we build final output here
        boolean invalid = false;                 // flip to true on any invalid condition
        boolean checkPrinted = false;            // to avoid missing inventory before PROFIT if needed

        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;        // ignore blank lines

            String[] parts = line.split("\\s+"); // command tokens split by spaces
            String cmd = parts[0];               // first token is the command

            try {
                switch (cmd) {
                    case "STOCK":
                        ensureArgCount(parts, 4);                         // STOCK <item> <qty> <cost>
                        doStock(parts[1], parseInt(parts[2]), parseDouble(parts[3]));
                        break;

                    case "ORDER":
                        ensureArgCount(parts, 4);                         // ORDER <item> <qty> <sell_price>
                        doOrder(parts[1], parseInt(parts[2]), parts[3], parseDouble(parts[3]));
                        break;

                    case "EXPIRE":
                        ensureArgCount(parts, 3);                         // EXPIRE <item> <qty>
                        doExpire(parts[1], parseInt(parts[2]));
                        break;

                    case "RETURN":
                        ensureArgCount(parts, 4);                         // RETURN <item> <qty> <sell_price>
                        doReturn(parts[1], parseInt(parts[2]), parts[3]);
                        break;

                    case "DISCOUNT":
                        ensureArgCount(parts, 3);                         // DISCOUNT <item> <percent>
                        doDiscount(parts[1], parseInt(parts[2]));
                        break;

                    case "DISCOUNT_END":
                        ensureArgCount(parts, 2);                         // DISCOUNT_END <item>
                        doDiscountEnd(parts[1]);
                        break;

                    case "CHECK":
                        // Print current inventory snapshot now
                        out.append(renderInventory());
                        checkPrinted = true;
                        break;

                    case "PROFIT":
                        // The spec says CHECK is second last, but be defensive:
                        if (!checkPrinted) out.append(renderInventory());
                        out.append(String.format("Profit/Loss: $%.2f\n", profit));
                        break;

                    default:
                        // Unknown command → treat as invalid input
                        return "Profit/Loss: NA\n";
                }
            } catch (IllegalStateException ex) {
                // Our own validation failures land here
                invalid = true;
                break;
            } catch (Exception ex) {
                // Any parse/number/other error → invalid
                invalid = true;
                break;
            }
        }

        // If we saw any invalid condition at any point, return NA
        if (invalid) return "Profit/Loss: NA\n";

        // Otherwise, return the string we built (CHECK + PROFIT lines)
        return out.toString();
    }

    // ---------------- command handlers ----------------

    private void doStock(String item, int quantity, double costPrice) {
        // Validate: cost must be strictly > 0; quantity cannot be negative
        if (costPrice <= 0.0 || quantity < 0) throw new IllegalStateException("Invalid STOCK");
        seenItems.add(item); // remember that we've seen this item

        // Get or create the FIFO queue for this item
        Deque<Batch> q = inventory.computeIfAbsent(item, k -> new ArrayDeque<>());
        // Append a new batch at the tail (FIFO)
        q.addLast(new Batch(quantity, costPrice));
    }

    private void doOrder(String item, int quantity, String sellPriceKey, double sellPrice) {
        // Validate: price cannot be negative; quantity cannot be negative
        if (sellPrice < 0.0 || quantity < 0) throw new IllegalStateException("Invalid ORDER");
        seenItems.add(item);

        // Ensure enough stock is available across all batches
        int available = totalInventory(item);
        if (quantity > available) throw new IllegalStateException("Over-order");

        // Compute effective sell price after applying ONLY the top-most discount (if any)
        int discount = currentDiscount(item); // e.g., 10 means 10%
        double effectiveSell = sellPrice * (1.0 - discount / 100.0);

        // Build a sale record split by FIFO stock batches
        SaleRecord sale = new SaleRecord(item, sellPriceKey);
        Deque<Batch> fifo = inventory.getOrDefault(item, new ArrayDeque<>());
        int need = quantity;

        // Take from earliest batches first
        while (need > 0) {
            Batch b = fifo.peekFirst();                         // oldest available batch
            int take = Math.min(need, b.quantity);              // take as much as we can from it

            // Gain profit for these 'take' units: (sell - cost) * qty
            profit += take * (effectiveSell - b.costPrice);

            // Record the portion so RETURNs can reverse profit correctly
            sale.addPortion(take, b.costPrice, effectiveSell);

            // Decrease that batch’s remaining quantity
            b.quantity -= take;
            if (b.quantity == 0) fifo.removeFirst();            // batch fully consumed → pop it

            need -= take;                                       // still need more?
        }

        // Push this sale onto the LIFO stack for this item at this sell price
        Map<String, Deque<SaleRecord>> byPrice =
                sales.computeIfAbsent(item, k -> new HashMap<>());
        Deque<SaleRecord> stack =
                byPrice.computeIfAbsent(sellPriceKey, k -> new ArrayDeque<>());
        stack.addLast(sale); // addLast so we can pop from the "top" via removeLast()
    }

    private void doExpire(String item, int quantity) {
        // Validate: quantity cannot be negative
        if (quantity < 0) throw new IllegalStateException("Invalid EXPIRE");
        seenItems.add(item);

        // Ensure enough stock exists to expire
        int available = totalInventory(item);
        if (quantity > available) throw new IllegalStateException("Over-expire");

        Deque<Batch> fifo = inventory.getOrDefault(item, new ArrayDeque<>());
        int need = quantity;

        // Remove from earliest batches first; expiration causes a LOSS
        while (need > 0) {
            Batch b = fifo.peekFirst();
            int take = Math.min(need, b.quantity);

            // Loss equals cost value of the expired items
            profit -= take * b.costPrice;

            b.quantity -= take;
            if (b.quantity == 0) fifo.removeFirst();

            need -= take;
        }
    }

    private void doReturn(String item, int quantity, String sellPriceKey) {
        // Validate: quantity cannot be negative
        if (quantity < 0) throw new IllegalStateException("Invalid RETURN");
        seenItems.add(item);

        // Find the stack of sales for this item at the exact sell price
        Map<String, Deque<SaleRecord>> byPrice = sales.get(item);
        if (byPrice == null) throw new IllegalStateException("No sales for item");
        Deque<SaleRecord> stack = byPrice.get(sellPriceKey);
        if (stack == null || stack.isEmpty()) throw new IllegalStateException("No sales at price");

        // Total quantity available across all sales at this sell price
        int totalAtPrice = stack.stream().mapToInt(sr -> sr.totalQuantity).sum();
        if (quantity > totalAtPrice) throw new IllegalStateException("Over-return");

        int need = quantity;

        // LIFO by sale record (most recent ORDER undone first)
        while (need > 0) {
            SaleRecord top = stack.peekLast();

            // Within that sale, reverse FIFO portions (mirror original FIFO stock usage)
            while (need > 0 && !top.portions.isEmpty()) {
                SalePortion p = top.portions.peekFirst();
                int take = Math.min(need, p.quantity);

                // Cancels previously gained profit: subtract (sell - cost) * qty
                profit -= take * (p.effectiveSellPrice - p.costPrice);

                // Reduce portion and sale counters
                p.quantity -= take;
                top.totalQuantity -= take;
                need -= take;

                // Portion fully reversed → pop it
                if (p.quantity == 0) top.portions.removeFirst();
            }

            // Entire sale fully reversed → remove from stack
            if (top.isEmpty()) stack.removeLast();
        }
    }

    private void doDiscount(String item, int percent) {
        // Negative percent? Clamp to zero (safe default)
        if (percent < 0) percent = 0;
        seenItems.add(item);

        // Push onto item’s discount stack (top applies)
        discounts.computeIfAbsent(item, k -> new ArrayDeque<>()).addLast(percent);
    }

    private void doDiscountEnd(String item) {
        // Pop the most recent discount if any
        Deque<Integer> st = discounts.get(item);
        if (st != null && !st.isEmpty()) st.removeLast();
    }

    // ---------------- helpers ----------------

    private static void ensureArgCount(String[] parts, int n) {
        if (parts.length != n) throw new IllegalArgumentException("Bad arg count");
    }

    private static int parseInt(String s) { return Integer.parseInt(s); }

    private static double parseDouble(String s) { return Double.parseDouble(s); }

    private int currentDiscount(String item) {
        Deque<Integer> st = discounts.get(item);
        return (st == null || st.isEmpty()) ? 0 : st.peekLast();
    }

    private int totalInventory(String item) {
        Deque<Batch> q = inventory.get(item);
        if (q == null || q.isEmpty()) return 0;
        int sum = 0;
        for (Batch b : q) sum += b.quantity;
        return sum;
    }

    private String renderInventory() {
        // Build a name→qty map for items that currently have >0 quantity
        Map<String, Integer> qtyByItem = new HashMap<>();
        for (String item : seenItems) {
            int qty = totalInventory(item);
            if (qty > 0) qtyByItem.put(item, qty);
        }

        // Print in alphabetical order (your expected file says order can differ)
        StringBuilder sb = new StringBuilder();
        for (String item : qtyByItem.keySet().stream().sorted().collect(Collectors.toList())) {
            sb.append(item).append(": ").append(qtyByItem.get(item)).append('\n');
        }
        return sb.toString();
    }
}