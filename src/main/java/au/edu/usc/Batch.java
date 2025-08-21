package au.edu.usc;

/**
 * Represents one FIFO stock batch for an item:
 * - A certain quantity acquired
 * - All units in this batch share the same cost price
 */
public class Batch {
    int quantity;      // remaining units in this batch
    double costPrice;  // cost per unit for this batch

    public Batch(int quantity, double costPrice) {
        this.quantity = quantity;
        this.costPrice = costPrice;
    }
}