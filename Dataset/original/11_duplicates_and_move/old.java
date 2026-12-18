public class Stats {
    private int count = 0;
    private int total = 0;

    public void add(int x) {
        count++;
        total += x;
    }

    public void addTwice(int x) {
        count++;
        count++;
        total += 2 * x;
    }

    public double average() {
        if (count == 0) return 0;
        return (double) total / count;
    }
}
