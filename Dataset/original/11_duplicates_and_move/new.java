public class Stats {
    private int count = 0;
    private int total = 0;

    public double average() {
        if (count == 0) return 0.0;
        return (double) total / count;
    }

    public void add(int x) {
        count += 1;
        total += x;
    }

    public void addTwice(int x) {
        add(x);
        add(x);
    }
}
