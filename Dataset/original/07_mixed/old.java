import java.util.List;

public class ReportPrinter {

    public void printHeader(String title) {
        System.out.println("==== " + title + " ====");
    }

    public void printRows(List<String> rows) {
        for (String row : rows) {
            System.out.println(row);
        }
    }

    public void printFooter(int count) {
        System.out.println("Total rows: " + count);
        System.out.println("End of report");
    }

    private String pad(String s, int width) {
        return String.format("%-" + width + "s", s);
    }
}
