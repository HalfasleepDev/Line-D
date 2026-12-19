// XmlIO.java (Writes the mapping as XML and reads the test cases' expected.xml files)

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

// Static helpers only
public final class XmlIO {
    // No instances
    private XmlIO() {}

    // mapping -> XML
    public static void write(LineMapper.Result r, OutputStream out) throws Exception {
        XMLStreamWriter w = XMLOutputFactory.newInstance()   // Streaming keeps attribute order
                .createXMLStreamWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        w.writeStartDocument("UTF-8", "1.0");
        w.writeCharacters("\n");
        w.writeStartElement("lineMapping");
        w.writeAttribute("oldFile", r.oldFile.name);
        w.writeAttribute("newFile", r.newFile.name);
        w.writeAttribute("oldLines", String.valueOf(r.oldFile.size()));
        w.writeAttribute("newLines", String.valueOf(r.newFile.size()));
        w.writeAttribute("language", r.newFile.language.language.id());          // Detected language (new version)
        w.writeAttribute("languageSource", r.newFile.language.method);           // How it was detected
        if (r.oldFile.language.language != r.newFile.language.language) {        // The two versions disagree
            w.writeAttribute("oldLanguage", r.oldFile.language.language.id());   // Record the old one too
        }
        w.writeCharacters("\n  ");
        w.writeEmptyElement("summary");
        for (Map.Entry<ChangeType, Integer> e : r.counts().entrySet()) {
            w.writeAttribute(e.getKey().xmlName(), String.valueOf(e.getValue()));   // type="count"
        }
        for (Mapping mp : r.oldMappings) {   // One element per old line
            w.writeCharacters("\n  ");
            w.writeEmptyElement("line");
            w.writeAttribute("old", String.valueOf(mp.oldLine));
            w.writeAttribute("new", String.valueOf(mp.newLine));   // New line number or -1
            w.writeAttribute("type", mp.type.xmlName());
            if (mp.score < 1 && mp.type != ChangeType.DELETED) {   // Only matches that were scored
                w.writeAttribute("score", String.format(Locale.ROOT, "%.3f", mp.score));
            }
            if (!mp.alsoNew.isEmpty()) {   // The line was split
                StringJoiner sj = new StringJoiner(",");
                for (int j : mp.alsoNew) sj.add(String.valueOf(j));   // Each extra new line
                w.writeAttribute("splitInto", sj.toString());         // e.g. splitInto="4"
            }
            if (mp.cosmetic) w.writeAttribute("cosmetic", "true");   // Only comments changed (ignore for bug analysis)
        }
        for (Mapping mp : r.added) {   // New lines nothing maps to
            w.writeCharacters("\n  ");
            w.writeEmptyElement("added");
            w.writeAttribute("new", String.valueOf(mp.newLine));
            if (mp.cosmetic) w.writeAttribute("cosmetic", "true");   // Added comment or blank line
        }
        w.writeCharacters("\n");
        w.writeEndElement();
        w.writeCharacters("\n");
        w.writeEndDocument();
        w.flush();
    }

    // The expected mapping of a test case. new="10|14" lists several correct answers.
    // Parsed expected.xml
    public static final class Expected {
        public final Map<Integer, Set<Integer>> newLine = new LinkedHashMap<>();   // old -> accepted new lines
        public final Map<Integer, ChangeType> type = new LinkedHashMap<>();        // old -> expected type
        public boolean heldOut;                                                    // Written before Prototype 2 existed
    }

    // expected.xml -> Expected
    public static Expected readExpected(File f) throws Exception {
        Document doc = newBuilder().parse(f);
        Expected e = new Expected();
        e.heldOut = "true".equals(doc.getDocumentElement().getAttribute("heldOut"));
        NodeList lines = doc.getElementsByTagName("line");
        for (int k = 0; k < lines.getLength(); k++) {
            Element el = (Element) lines.item(k);
            int o = Integer.parseInt(el.getAttribute("old"));
            Set<Integer> ok = new LinkedHashSet<>();
            for (String part : el.getAttribute("new").split("\\|")) ok.add(Integer.parseInt(part.trim()));
            e.newLine.put(o, ok);
            if (el.hasAttribute("type")) e.type.put(o, ChangeType.fromXml(el.getAttribute("type")));
        }
        return e;
    }

    // Safe XML parser
    private static DocumentBuilder newBuilder() throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);   // No DTDs (XXE safe)
        return f.newDocumentBuilder();
    }
}
