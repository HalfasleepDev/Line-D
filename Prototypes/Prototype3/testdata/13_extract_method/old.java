public class OrderService {
    public double checkout(Order order) {
        double subtotal = 0;
        for (Item item : order.items()) {
            subtotal += item.price() * item.quantity();
        }
        double tax = subtotal * 0.13;
        double total = subtotal + tax;
        System.out.println("Total: " + total);
        return total;
    }
}
