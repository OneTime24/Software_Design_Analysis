// Design Pattern: Adapter (Structural)
// Slide Reference: Lecture 13-14 (XML-to-JSON Stock Analytics)
class XmlStockData {
    public String getXmlData() {
        return "<stock><symbol>AAPL</symbol><price>180</price></stock>";
    }
}

interface JsonAnalytics {
    void analyzeJson(String json);
}

class XmlToJsonAdapter implements JsonAnalytics {
    private XmlStockData xmlStockData;

    public XmlToJsonAdapter(XmlStockData xmlStockData) {
        this.xmlStockData = xmlStockData;
    }

    @Override
    public void analyzeJson(String ignored) {
        String xml = xmlStockData.getXmlData();
        String json = "{ \"convertedFromXml\": \"" + xml + "\" }";
        System.out.println("Analyzing JSON: " + json);
    }
}

public class AdapterXmlToJson {
    public static void main(String[] args) {
        XmlStockData legacyXml = new XmlStockData();
        JsonAnalytics analytics = new XmlToJsonAdapter(legacyXml);
        analytics.analyzeJson("");
    }
}
