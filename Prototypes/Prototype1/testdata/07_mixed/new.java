import java.util.List;
import java.time.LocalDate;

public class ReportPrinter {

    private String pad(String s, int width) {
        return String.format("%-" + width + "s", s);
    }

    public void printHeader(String title) {
        System.out.println("==== " + title.toUpperCase() + " ====");
        System.out.println("Date: " + LocalDate.now());
    }

    public void printRows(List<String> rows) {
        for (int i = 0; i < rows.size(); i++) {
            System.out.println((i + 1) + ". " + rows.get(i));
        }
    }

    public void printFooter(int count) {
        System.out.println("Total rows: " + count);
    }
}
