public class Account {
    private double balance = 0.0;
    private static final double FEE = 1.5;

    public void deposit(double amount) {
        balance = balance + amount;
    }

    public boolean withdraw(double amount) {
        if (amount + FEE > balance) {
            System.out.println("Insufficient funds");
            return false;
        }
        balance = balance - amount - FEE;
        return true;
    }
}
