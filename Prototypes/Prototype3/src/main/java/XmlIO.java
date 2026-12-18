import java.io.File;                               // expected.xml location
import java.io.OutputStream;                       // where the XML goes
import java.io.OutputStreamWriter;                 // bytes -> characters
import java.nio.charset.StandardCharsets;          // UTF-8
import java.util.LinkedHashMap;                    // ordered maps
import java.util.LinkedHashSet;                    // ordered sets
import java.util.Locale;                           // "0.950", never "0,950"
import java.util.Map;                              // map interface
import java.util.Set;                              // set interface
import java.util.StringJoiner;                     // "4,5" lists
import javax.xml.parsers.DocumentBuilder;          // XML reader
import javax.xml.parsers.DocumentBuilderFactory;   // XML reader factory
import javax.xml.stream.XMLOutputFactory;          // XML writer factory
import javax.xml.stream.XMLStreamWriter;           // streaming XML writer
import org.w3c.dom.Document;                       // parsed XML document
import org.w3c.dom.Element;                        // one XML element
import org.w3c.dom.NodeList;                       // list of elements

/**
 * Writes the mapping as XML and reads the expected.xml files of the test cases.
 *
 * <lineMapping oldFile=".." newFile=".." oldLines="N" newLines="M" language="java" languageSource="extension">
 *   <summary unchanged=".." modified=".." moved=".." moved-modified=".." deleted=".." added=".."/>
 *   <line old="1" new="1" type="unchanged"/>
 *   <line old="3" new="3" type="modified" score="0.950" splitInto="4"/>
 *   <line old="5" new="5" type="modified" score="0.910" cosmetic="true"/>   (only a comment changed)
 *   <line old="7" new="-1" type="deleted"/>
 *   <added new="8"/>
 * </lineMapping>
 */
public final class XmlIO {
    // No instances
    private XmlIO() {}

    // Mapping -> XML
    public static void write(LineMapper.Result r, OutputStream out) throws Exception {
        XMLStreamWriter w = XMLOutputFactory.newInstance()   // Streaming keeps attribute order
                .createXMLStreamWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));   // UTF-8 output
        w.writeStartDocument("UTF-8", "1.0");                             // <?xml ...?>
        w.writeCharacters("\n");                                          // Newline
        w.writeStartElement("lineMapping");                               // Root element
        w.writeAttribute("oldFile", r.oldFile.name);                      // Old file name
        w.writeAttribute("newFile", r.newFile.name);                      // New file name
        w.writeAttribute("oldLines", String.valueOf(r.oldFile.size()));   // Old line count
        w.writeAttribute("newLines", String.valueOf(r.newFile.size()));   // New line count
        w.writeAttribute("language", r.newFile.language.language.id());   // Detected language (new version)
        w.writeAttribute("languageSource", r.newFile.language.method);    // How it was detected

        // The two versions disagree
        if (r.oldFile.language.language != r.newFile.language.language) {
            w.writeAttribute("oldLanguage", r.oldFile.language.language.id());   // Record the old one too
        }
        w.writeCharacters("\n  ");        // Indent
        w.writeEmptyElement("summary");   // Counts per type

        // Each type
        for (Map.Entry<ChangeType, Integer> e : r.counts().entrySet()) {
            w.writeAttribute(e.getKey().xmlName(), String.valueOf(e.getValue()));   // type="count"
        }

        // One element per old line
        for (Mapping mp : r.oldMappings) {
            w.writeCharacters("\n  ");                             // Indent
            w.writeEmptyElement("line");                           // <line .../>
            w.writeAttribute("old", String.valueOf(mp.oldLine));   // Old line number
            w.writeAttribute("new", String.valueOf(mp.newLine));   // New line number or -1
            w.writeAttribute("type", mp.type.xmlName());           // Change type

            // Only matches that were scored
            if (mp.score < 1 && mp.type != ChangeType.DELETED) {
                w.writeAttribute("score", String.format(Locale.ROOT, "%.3f", mp.score));   // Combined score
            }

            // The line was split
            if (!mp.alsoNew.isEmpty()) {
                StringJoiner sj = new StringJoiner(",");              // Comma-separated list
                for (int j : mp.alsoNew) sj.add(String.valueOf(j));   // Each extra new line
                w.writeAttribute("splitInto", sj.toString());         // e.g. splitInto="4"
            }
            if (mp.cosmetic) w.writeAttribute("cosmetic", "true");   // Only comments changed (ignore for bug analysis)
        }

        // New lines nothing maps to
        for (Mapping mp : r.added) {
            w.writeCharacters("\n  ");                               // Indent
            w.writeEmptyElement("added");                            // <added .../>
            w.writeAttribute("new", String.valueOf(mp.newLine));     // Its line number
            if (mp.cosmetic) w.writeAttribute("cosmetic", "true");   // Added comment or blank line
        }
        w.writeCharacters("\n");   // Newline
        w.writeEndElement();       // </lineMapping>
        w.writeCharacters("\n");   // Final newline
        w.writeEndDocument();      // Close the document
        w.flush();                 // Push everything out
    }

    // The expected mapping of a test case. new="10|14" lists several correct answers.
    // Parsed expected.xml
    public static final class Expected {
        public final Map<Integer, Set<Integer>> newLine = new LinkedHashMap<>();   // Old -> accepted new lines
        public final Map<Integer, ChangeType> type = new LinkedHashMap<>();        // Old -> expected type
        public boolean heldOut;                                                    // Written before Prototype 2 existed
    }

    // expected.xml -> Expected
    public static Expected readExpected(File f) throws Exception {
        Document doc = newBuilder().parse(f);                                          // Parse the file
        Expected e = new Expected();                                                   // Result
        e.heldOut = "true".equals(doc.getDocumentElement().getAttribute("heldOut"));   // Root attribute
        NodeList lines = doc.getElementsByTagName("line");                             // All <line> elements

        // Each one
        for (int k = 0; k < lines.getLength(); k++) {
            Element el = (Element) lines.item(k);                                                            // The element
            int o = Integer.parseInt(el.getAttribute("old"));                                                // Old line number
            Set<Integer> ok = new LinkedHashSet<>();                                                         // Accepted answers
            for (String part : el.getAttribute("new").split("\\|")) ok.add(Integer.parseInt(part.trim()));   // Split on |
            e.newLine.put(o, ok);                                                                            // Store them
            if (el.hasAttribute("type")) e.type.put(o, ChangeType.fromXml(el.getAttribute("type")));         // Optional type
        }
        return e;   // Parsed expectation
    }

    // Safe XML parser
    private static DocumentBuilder newBuilder() throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();              // Factory
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);   // No DTDs (XXE safe)
        return f.newDocumentBuilder();                                                // The parser
    }
}
