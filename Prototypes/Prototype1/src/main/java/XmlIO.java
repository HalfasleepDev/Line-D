import java.io.File;                               // expected.xml file
import java.io.OutputStream;                       // output stream type
import java.io.OutputStreamWriter;                 // UTF-8 writer
import java.nio.charset.StandardCharsets;          // file encoding
import java.util.LinkedHashMap;                    // ordered maps
import java.util.Map;                              // map type
import javax.xml.parsers.DocumentBuilder;          // DOM parser
import javax.xml.parsers.DocumentBuilderFactory;   // DOM parser factory
import javax.xml.stream.XMLOutputFactory;          // StAX writer factory
import javax.xml.stream.XMLStreamWriter;           // StAX writer
import org.w3c.dom.Document;                       // parsed XML
import org.w3c.dom.Element;                        // one XML element
import org.w3c.dom.NodeList;                       // list of elements

/**
 * Writes a mapping as XML, and reads the "expected" XML files used by the evaluator.
 *
 * <lineMapping oldFile=".." newFile=".." oldLines="N" newLines="M">
 *   <summary unchanged=".." modified=".." moved=".." moved-modified=".." deleted=".." added=".."/>
 *   <line old="1" new="1" type="unchanged"/>
 *   <line old="4" new="-1" type="deleted"/>
 *   <added new="7"/>
 * </lineMapping>
 */
public final class XmlIO {
    // No instances
    private XmlIO() {}

    // Writes the mapping as XML
    public static void write(LineMapper.Result r, OutputStream out) throws Exception {
        // A streaming writer keeps attributes in the order written (old, new, type),
        // Which is easier to read than the alphabetical order a DOM serializer uses.
        XMLStreamWriter w = XMLOutputFactory.newInstance()
                .createXMLStreamWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        w.writeStartDocument("UTF-8", "1.0");
        w.writeCharacters("\n");
        w.writeStartElement("lineMapping");
        w.writeAttribute("oldFile", r.oldFile.name);
        w.writeAttribute("newFile", r.newFile.name);
        w.writeAttribute("oldLines", String.valueOf(r.oldFile.size()));
        w.writeAttribute("newLines", String.valueOf(r.newFile.size()));

        w.writeCharacters("\n  ");
        w.writeEmptyElement("summary");
        for (Map.Entry<ChangeType, Integer> e : r.counts().entrySet()) {
            w.writeAttribute(e.getKey().xmlName(), String.valueOf(e.getValue()));
        }
        for (Mapping mp : r.oldMappings) {
            w.writeCharacters("\n  ");
            w.writeEmptyElement("line");
            w.writeAttribute("old", String.valueOf(mp.oldLine));
            w.writeAttribute("new", String.valueOf(mp.newLine));
            w.writeAttribute("type", mp.type.xmlName());
            if (mp.type != ChangeType.UNCHANGED && mp.type != ChangeType.DELETED) {
                w.writeAttribute("score", String.format(java.util.Locale.ROOT, "%.3f", mp.score));
            }
        }
        for (Mapping mp : r.added) {
            w.writeCharacters("\n  ");
            w.writeEmptyElement("added");
            w.writeAttribute("new", String.valueOf(mp.newLine));
        }
        w.writeCharacters("\n");
        w.writeEndElement();
        w.writeCharacters("\n");
        w.writeEndDocument();
        w.flush();
    }

    // An expected mapping: old line -> accepted new lines, and old line -> expected type (if given).
    // new="10|14" means either line is correct (used for ambiguous blank lines).
    public static final class Expected {
        public final Map<Integer, java.util.Set<Integer>> newLine = new LinkedHashMap<>();   // Old line -> accepted new lines
        public final Map<Integer, ChangeType> type = new LinkedHashMap<>();                  // Old line -> expected type
    }

    // Reads an expected.xml file
    public static Expected readExpected(File f) throws Exception {
        Document doc = newBuilder().parse(f);
        Expected e = new Expected();
        NodeList lines = doc.getElementsByTagName("line");
        for (int k = 0; k < lines.getLength(); k++) {
            Element el = (Element) lines.item(k);
            int o = Integer.parseInt(el.getAttribute("old"));
            java.util.Set<Integer> ok = new java.util.LinkedHashSet<>();
            for (String part : el.getAttribute("new").split("\\|")) ok.add(Integer.parseInt(part.trim()));
            e.newLine.put(o, ok);
            if (el.hasAttribute("type")) e.type.put(o, ChangeType.fromXml(el.getAttribute("type")));
        }
        return e;
    }

    // XML parser with DOCTYPE disabled
    private static DocumentBuilder newBuilder() throws Exception {
        DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return f.newDocumentBuilder();
    }
}
