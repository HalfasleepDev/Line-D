import java.io.FileOutputStream;   // XML output file
import java.io.OutputStream;       // output stream type
import java.nio.file.Paths;        // command-line paths

/**
 * Entry point.
 *
 *   java ... -cp out Main                          runs the test suite in testdata/
 *   java ... -cp out Main old.java new.java        prints the mapping table, then the XML
 *   java ... -cp out Main old.java new.java m.xml  prints the table, writes the XML to m.xml
 *
 * "mvn javafx:run" starts Main with no arguments, so it runs the test suite.
 */
public final class Main {
    // Entry point: no arguments = test cases, two files = map them
    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println("Line-d prototype 1: no files given, running the test cases in testdata/");
            System.out.println();
            Evaluate.main(new String[]{"testdata"});
            System.out.println();
            System.out.println("To map two files:  java -cp out Main <oldFile> <newFile> [output.xml]");
            return;
        }
        if (args.length == 1 || args.length > 3) {
            System.err.println("Usage: Main [<oldFile> <newFile> [output.xml]]");
            System.exit(1);
        }

        SourceFile oldF = SourceFile.load(Paths.get(args[0]));
        SourceFile newF = SourceFile.load(Paths.get(args[1]));

        long start = System.nanoTime();
        LineMapper.Result r = new LineMapper().map(oldF, newF);
        double ms = (System.nanoTime() - start) / 1e6;

        printTable(r);
        System.out.printf("%nSummary: %s  (%.1f ms)%n%n", r.counts(), ms);

        if (args.length == 3) {
            try (OutputStream out = new FileOutputStream(args[2])) {
                XmlIO.write(r, out);
            }
            System.out.println("XML written to " + args[2]);
        } else {
            XmlIO.write(r, System.out);
        }
    }

    // Prints one row per old line, then the added lines
    static void printTable(LineMapper.Result r) {
        System.out.printf("%5s %5s  %-15s %s%n", "old", "new", "type", "old text  =>  new text");
        for (Mapping mp : r.oldMappings) {
            String oldText = r.oldFile.raw.get(mp.oldLine - 1).strip();
            String newText = mp.newLine > 0 ? r.newFile.raw.get(mp.newLine - 1).strip() : "";
            String shown = mp.type == ChangeType.UNCHANGED || mp.type == ChangeType.DELETED
                    ? oldText : oldText + "  =>  " + newText;
            System.out.printf("%5d %5d  %-15s %s%n", mp.oldLine, mp.newLine, mp.type.xmlName(), clip(shown));
        }
        for (Mapping mp : r.added) {
            System.out.printf("%5s %5d  %-15s %s%n", "-", mp.newLine, "added",
                    clip(r.newFile.raw.get(mp.newLine - 1).strip()));
        }
    }

    // Shortens long lines to 90 characters
    private static String clip(String s) {
        return s.length() > 90 ? s.substring(0, 87) + "..." : s;
    }
}
