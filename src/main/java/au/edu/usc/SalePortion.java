package au.edu.usc;

/**
 * For a single ORDER, we fulfill from multiple stock batches (FIFO).
 * Each slice of the ORDER matched to one stock batch is a "portion".
 * We keep:
 * - quantity taken from that batch
 * - the batch's cost price (for profit math)
 * - the effective sell price AFTER discount (for profit and RETURN reversal)
 */
public class SalePortion {
    int quantity;                 // how many units in this portion (remaining for RETURNS)
    double costPrice;             // corresponding cost per unit
    double effectiveSellPrice;    // sell price after active discount

    public SalePortion(int quantity, double costPrice, double effectiveSellPrice) {
        this.quantity = quantity;
        this.costPrice = costPrice;
        this.effectiveSellPrice = effectiveSellPrice;
    }
}