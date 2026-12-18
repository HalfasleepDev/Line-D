public class OrderService {
    public double checkout(Order order) {
        double subtotal = subtotal(order);
        double tax = subtotal * TAX_RATE;
        double total = subtotal + tax;
        System.out.println("Total: " + total);
        return total;
    }

    private double subtotal(Order order) {
        double sum = 0;
        for (Item item : order.items()) {
            sum += item.price() * item.quantity();
        }
        return sum;
    }

    private static final double TAX_RATE = 0.13;
}
