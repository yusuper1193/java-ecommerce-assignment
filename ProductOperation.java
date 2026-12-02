import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartUtils;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.data.category.DefaultCategoryDataset;
import org.jfree.data.general.DefaultPieDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ProductOperation {

    // ---------- Singleton ----------
    private static volatile ProductOperation instance;

    private static final String DATA_DIR = "data-sample";
    private static final String PRODUCT_INPUT_DIR = "data-sample/product"; // raw CSV files
    private static final String PRODUCT_FILE = "data-sample/product.csv";
    private static final String FIGURE_DIR = "data/figure";
    private static final int PAGE_SIZE = 10;

    private static final Pattern JSON_FIELD =
            Pattern.compile("\"(\\w+)\"\\s*:\\s*(?:\"((?:[^\"\\\\]|\\\\.)*)\"|(-?[\\d.]+))");

    // private constructor: nobody else can create instances
    private ProductOperation() {
        System.setProperty("java.awt.headless", "true");
    }

    /**
     * Returns the single instance of ProductOperation.
     * @return ProductOperation instance
     */
    public static ProductOperation getInstance() {
        if (instance == null) {
            synchronized (ProductOperation.class) {
                if (instance == null) {
                    instance = new ProductOperation();
                }
            }
        }
        return instance;
    }

    // ---------- Public API ----------

    /**
     * Extracts product information from the given product data files.
     * The data is saved into the data/products.txt file.
     */
    public void extractProductsFromFiles() {
        Path inputDir = Paths.get(PRODUCT_INPUT_DIR);
        if (!Files.isDirectory(inputDir)) {
            System.err.println("Input folder not found: " + PRODUCT_INPUT_DIR);
            return;
        }

        List<Product> products = new ArrayList<>();
        Product.clearRegisteredIds(); // file is the source of truth; avoid "ID already exists"
        try (Stream<Path> files = Files.list(inputDir)) {
            List<Path> csvFiles = files
                    .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".csv"))
                    .sorted()
                    .collect(Collectors.toList());

            for (Path file : csvFiles) {
                products.addAll(readCsv(file));
            }
        } catch (IOException e) {
            System.err.println("Failed to read product files: " + e.getMessage());
            return;
        }

        writeAllProducts(products);
    }

    /**
     * Retrieves one page of products from the database.
     * One page contains a maximum of 10 items.
     * @param pageNumber The page number to retrieve
     * @return A list of Product objects, current page number, and total pages
     */
    public ProductListResult getProductList(int pageNumber) {
        List<Product> all = readAllProducts();
        int totalPages = (int) Math.ceil(all.size() / (double) PAGE_SIZE);

        if (pageNumber < 1 || pageNumber > totalPages) {
            return new ProductListResult(new ArrayList<>(), pageNumber, totalPages);
        }

        int from = (pageNumber - 1) * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, all.size());
        return new ProductListResult(new ArrayList<>(all.subList(from, to)), pageNumber, totalPages);
    }

    /**
     * Deletes the product from the system based on the provided product_id.
     * @param productId The ID of the product to delete
     * @return true if successful, false otherwise
     */
    public boolean deleteProduct(String productId) {
        if (productId == null) return false;

        List<Product> all = readAllProducts();
        boolean removed = all.removeIf(p -> productId.equals(p.getProductID()));
        if (removed) {
            writeAllProducts(all);
        }
        return removed;
    }

    /**
     * Retrieves all products whose name contains the keyword (case insensitive).
     * @param keyword The search keyword
     * @return A list of Product objects matching the keyword
     */
    public List<Product> getProductListByKeyword(String keyword) {
        if (keyword == null) return new ArrayList<>();
        String key = keyword.toLowerCase();
        return readAllProducts().stream()
                .filter(p -> p.getProductName() != null && p.getProductName().toLowerCase().contains(key))
                .collect(Collectors.toList());
    }

    /**
     * Returns one product object based on the given product_id.
     * @param productId The ID of the product to retrieve
     * @return A Product object or null if not found
     */
    public Product getProductById(String productId) {
        if (productId == null) return null;
        for (Product p : readAllProducts()) {
            if (productId.equals(p.getProductID())) return p;
        }
        return null;
    }

    /**
     * Generates a bar chart showing the total number of products
     * for each category in descending order.
     * Saves the figure into the data/figure folder.
     */
    public void generateCategoryFigure() {
        Map<String, Integer> counts = new HashMap<>();
        for (Product p : readAllProducts()) {
            counts.merge(p.getProductCategory(), 1, Integer::sum);
        }

        drawBarChart("Number of Products per Category", "Category", "Number of Products",
            counts, true, "generateCategoryFigure.png", 900, 600);
    }

    /**
     * Generates a pie chart showing the proportion of products that have
     * a discount value less than 30, between 30 and 60 inclusive,
     * and greater than 60.
     * Saves the figure into the data/figure folder.
     */
    public void generateDiscountFigure() {
        int low = 0, mid = 0, high = 0;
        for (Product p : readAllProducts()) {
            double d = p.getProductDiscount();
            if (d < 30) low++;
            else if (d <= 60) mid++;
            else high++;
        }

        Map<String, Number> values = new LinkedHashMap<>();
        values.put("Discount < 30", low);
        values.put("30 <= Discount <= 60", mid);
        values.put("Discount > 60", high);
        drawPieChart("Proportion of Products by Discount", values,
            "generateDiscountFigure.png", 800, 600);
    }

    /**
     * Generates a chart displaying the sum of products' likes_count
     * for each category in ascending order.
     * Saves the figure into the data/figure folder.
     */
    public void generateLikesCountFigure() {
        Map<String, Long> sums = new HashMap<>();
        for (Product p : readAllProducts()) {
            sums.merge(p.getProductCategory(), (long) p.getProductLikesCount(), Long::sum);
        }

        drawBarChart("Total Likes Count per Category", "Category", "Likes Count",
            sums, false, "generateLikesCountFigure.png", 900, 600);
    }

    /**
     * Generates a scatter chart showing the relationship between
     * likes_count and discount for all products.
     * Saves the figure into the data/figure folder.
     */
    public void generateDiscountLikesCountFigure() {
        XYSeries series = new XYSeries("Products");
        for (Product p : readAllProducts()) {
            series.add(p.getProductLikesCount(), p.getProductDiscount());
        }
        XYSeriesCollection dataset = new XYSeriesCollection(series);

        JFreeChart chart = ChartFactory.createScatterPlot(
                "Likes Count vs Discount", "Likes Count", "Discount",
                dataset, PlotOrientation.VERTICAL, false, true, false);
        saveChart(chart, "generateDiscountLikesCountFigure.png", 900, 600);
    }

    /**
     * Removes all product data in the data/products.txt file.
     */
    public void deleteAllProducts() {
        writeAllProducts(new ArrayList<>());
    }

    // ---------- Helpers ----------

    private void saveChart(JFreeChart chart, String fileName, int width, int height) {
        try {
            Files.createDirectories(Paths.get(FIGURE_DIR));
            ChartUtils.saveChartAsPNG(new File(FIGURE_DIR, fileName), chart, width, height);
        } catch (IOException e) {
            System.err.println("Failed to save chart " + fileName + ": " + e.getMessage());
        }
    }

    private void drawBarChart(String title, String categoryAxisLabel, String valueAxisLabel,
                              Map<String, ? extends Number> values, boolean descending,
                              String fileName, int width, int height) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();
        values.entrySet().stream()
                .sorted((a, b) -> descending
                        ? Double.compare(b.getValue().doubleValue(), a.getValue().doubleValue())
                        : Double.compare(a.getValue().doubleValue(), b.getValue().doubleValue()))
                .forEach(entry -> dataset.addValue(entry.getValue(), "Products", entry.getKey()));

        JFreeChart chart = ChartFactory.createBarChart(
                title, categoryAxisLabel, valueAxisLabel, dataset,
                PlotOrientation.VERTICAL, false, true, false);
        saveChart(chart, fileName, width, height);
    }

    private void drawPieChart(String title, Map<String, ? extends Number> values,
                              String fileName, int width, int height) {
        DefaultPieDataset<String> dataset = new DefaultPieDataset<>();
        for (Map.Entry<String, ? extends Number> entry : values.entrySet()) {
            dataset.setValue(entry.getKey(), entry.getValue());
        }

        JFreeChart chart = ChartFactory.createPieChart(title, dataset, true, true, false);
        saveChart(chart, fileName, width, height);
    }

    /** Reads every product line from data/products.txt. */
    private List<Product> readAllProducts() {
        List<Product> products = new ArrayList<>();
        Product.clearRegisteredIds(); // file is the source of truth; avoid "ID already exists"
        Path file = Paths.get(PRODUCT_FILE);
        if (!Files.exists(file)) return products;

        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                Product p = parseProduct(line);
                if (p != null) products.add(p);
            }
        } catch (IOException e) {
            System.err.println("Failed to read " + PRODUCT_FILE + ": " + e.getMessage());
        }
        return products;
    }

    /** Overwrites data/products.txt with the given products (one JSON object per line). */
    private void writeAllProducts(List<Product> products) {
        try {
            Files.createDirectories(Paths.get(DATA_DIR));
            try (BufferedWriter bw = Files.newBufferedWriter(Paths.get(PRODUCT_FILE), StandardCharsets.UTF_8)) {
                for (Product p : products) {
                    bw.write(p.toString());
                    bw.newLine();
                }
            }
        } catch (IOException e) {
            System.err.println("Failed to write " + PRODUCT_FILE + ": " + e.getMessage());
        }
    }

    private Product parseProduct(String line) {
        Map<String, String> map = new HashMap<>();
        Matcher m = JSON_FIELD.matcher(line);
        while (m.find()) {
            String value = m.group(2) != null
                    ? m.group(2).replace("\\\"", "\"").replace("\\\\", "\\")
                    : m.group(3);
            map.put(m.group(1), value);
        }
        if (!map.containsKey("pro_id")) return null;

        try {
            return new Product(
                    map.get("pro_id"),
                    map.getOrDefault("pro_model", ""),
                    map.getOrDefault("pro_category", ""),
                    map.getOrDefault("pro_name", ""),
                    toDouble(map.get("pro_current_price")),
                    toDouble(map.get("pro_raw_price")),
                    toDouble(map.get("pro_discount")),
                    (int) toDouble(map.get("pro_likes_count")));
        } catch (IllegalArgumentException e) {
            return null; // duplicate ID in file
        }
    }

    /** Reads one CSV file (header row required) into products. */
    private List<Product> readCsv(Path file) throws IOException {
        List<Product> result = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String headerLine = br.readLine();
            if (headerLine == null) return result;

            List<String> headers = splitCsvLine(stripBom(headerLine));
            Map<String, Integer> idx = new HashMap<>();
            for (int i = 0; i < headers.size(); i++) {
                idx.put(headers.get(i).trim().toLowerCase(), i);
            }

            String line;
            while ((line = br.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                List<String> cols = splitCsvLine(line);

                String id = get(cols, idx, "pro_id");
                if (id.isEmpty()) continue;

                try {
                    result.add(new Product(
                        id,
                        get(cols, idx, "pro_model"),
                        get(cols, idx, "pro_category"),
                        get(cols, idx, "pro_name"),
                        toDouble(get(cols, idx, "pro_current_price")),
                        toDouble(get(cols, idx, "pro_raw_price")),
                        toDouble(get(cols, idx, "pro_discount")),
                        (int) toDouble(get(cols, idx, "pro_likes_count"))));
                } catch (IllegalArgumentException e) {
                    System.err.println("Skipping duplicate product ID: " + id);
                }
            }
        }
        return result;
    }

    private String get(List<String> cols, Map<String, Integer> idx, String name) {
        Integer i = idx.get(name);
        return (i == null || i >= cols.size()) ? "" : cols.get(i).trim();
    }

    private String stripBom(String s) {
        return s.startsWith("\uFEFF") ? s.substring(1) : s;
    }

    /** Minimal CSV splitter that handles quoted fields and escaped quotes (""). */
    private List<String> splitCsvLine(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        sb.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    sb.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                out.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        out.add(sb.toString());
        return out;
    }

    private double toDouble(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}