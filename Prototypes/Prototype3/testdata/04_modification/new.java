public class Account {
    private double currentBalance = 0.0;
    private static final double FEE = 2.0;

    public void deposit(double amount) {
        currentBalance += amount;
    }

    public boolean withdraw(double amount) {
        if (amount + FEE > currentBalance) {
            System.out.println("Insufficient funds: " + currentBalance);
            return false;
        }
        currentBalance = currentBalance - amount - FEE;
        return true;
    }
}
