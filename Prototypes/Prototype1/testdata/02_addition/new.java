package shapes;

import java.util.List;

public class Calculator {

    public int add(int a, int b) {
        return a + b;
    }

    public int multiply(int a, int b) {
        return a * b;
    }

    public int subtract(int a, int b) {
        return a - b;
    }

    public int sum(List<Integer> xs) {
        int total = 0;
        for (int x : xs) total += x;
        return total;
    }
}
