import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartUtils;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.data.category.DefaultCategoryDataset;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contains all the operations related to the order.
 * This class follows the Singleton pattern.
 * Orders are stored one per line (Order.toString() format) in Order.DATA_FILE.
 */
public class OrderOperation {

    private static final Path ORDER_FILE = Paths.get(Order.DATA_FILE);
    private static final String FIGURE_DIR = "data/figure";
    private static final int PAGE_SIZE = 10;
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd-MM-yyyy_HH:mm:ss");
    private static final Pattern FIELD_PATTERN =
            Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"");
    private static final String[] MONTHS = {
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};

    private static OrderOperation instance;

    private final Random random = new Random();

    // Order only allows one object per ID, so loaded orders are kept here and reused.
    private final Map<String, Order> cache = new HashMap<>();
    // Every order ID created, loaded or deleted here, so new IDs never reuse them.
    private final Set<String> seenIds = new HashSet<>();

    private OrderOperation() {
        System.setProperty("java.awt.headless", "true");
    }

    /**
     * Returns the single instance of OrderOperation.
     * @return OrderOperation instance
     */
    public static synchronized OrderOperation getInstance() {
        if (instance == null) {
            instance = new OrderOperation();
        }
        return instance;
    }

    /**
     * Generates and returns a 5-digit unique order id starting with "o_".
     * @return A string such as o_12345 (null if every possible id is taken)
     */
    public String generateUniqueOrderId() {
        Set<String> taken = new HashSet<>(seenIds);
        try {
            for (String line : readLines()) {
                Map<String, String> r = parseRecord(line);
                if (r != null) taken.add(r.get("order_id"));
            }
        } catch (IOException e) {
            // an unreadable file is treated as having no orders
        }
        return nextFreeId(taken);
    }

    /**
     * Creates a new order with a unique order id and saves it to the order file.
     * @param customerId The ID of the customer making the order
     * @param productId  The ID of the product being ordered
     * @param createTime The time of order creation, format DD-MM-YYYY_HH:MM:SS
     *                   (null for current time)
     * @return true if successful, false otherwise
     */
    public boolean createAnOrder(String customerId, String productId, String createTime) {
        if (customerId == null || productId == null) return false;
        if (CustomerOperation.getInstance().getCustomerById(customerId) == null) return false;
        if (ProductOperation.getInstance().getProductById(productId) == null) return false;

        String time;
        if (createTime == null || createTime.trim().isEmpty()) {
            time = LocalDateTime.now().format(TIME_FORMAT);
        } else {
            try {
                LocalDateTime.parse(createTime, TIME_FORMAT);
            } catch (DateTimeParseException e) {
                return false; // wrong time format
            }
            time = createTime;
        }

        try {
            List<String> lines = readLines();
            Set<String> taken = new HashSet<>(seenIds);
            for (String line : lines) {
                Map<String, String> r = parseRecord(line);
                if (r != null) taken.add(r.get("order_id"));
            }
            Order order = newOrder(taken, customerId, productId, time);
            if (order == null) return false;

            lines.add(order.toString());
            writeLines(lines);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Deletes the order from the order file based on order_id.
     * @param orderId The ID of the order to delete
     * @return true if successful, false otherwise
     */
    public boolean deleteOrder(String orderId) {
        if (orderId == null) return false;
        try {
            List<String> lines = readLines();
            boolean removed = false;
            Iterator<String> it = lines.iterator();
            while (it.hasNext()) {
                Map<String, String> r = parseRecord(it.next());
                if (r != null && orderId.equals(r.get("order_id"))) {
                    it.remove();
                    removed = true;
                }
            }
            if (!removed) return false;
            writeLines(lines);
            cache.remove(orderId);
            seenIds.add(orderId);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Retrieves one page of orders belonging to the given customer.
     * One page contains a maximum of 10 items.
     * @param customerId The ID of the customer
     * @param pageNumber The page number to retrieve (starting from 1)
     * @return A list of Order objects, current page number, and total pages
     */
    public OrderListResult getOrderList(String customerId, int pageNumber) {
        List<Map<String, String>> records = new ArrayList<>();
        if (customerId != null) {
            try {
                for (String line : readLines()) {
                    Map<String, String> r = parseRecord(line);
                    if (r != null && customerId.equals(r.get("user_id"))) {
                        records.add(r);
                    }
                }
            } catch (IOException e) {
                // treat an unreadable file as having no orders
            }
        }

        int totalPages = (int) Math.ceil(records.size() / (double) PAGE_SIZE);
        List<Order> page = new ArrayList<>();
        if (pageNumber >= 1 && pageNumber <= totalPages) {
            int from = (pageNumber - 1) * PAGE_SIZE;
            int to = Math.min(from + PAGE_SIZE, records.size());
            for (int i = from; i < to; i++) {
                Order o = toOrder(records.get(i));
                if (o != null) page.add(o);
            }
        }
        return new OrderListResult(page, pageNumber, totalPages);
    }

    /**
     * Automatically generates test data including customers and orders.
     * Creates 10 customers and randomly generates 50-200 orders for each.
     * Order times are scattered across the 12 months of the current year.
     * Products must already be loaded (orders pick random existing products).
     */
    public void generateTestOrderData() {
        IOInterface io = IOInterface.getInstance();
        String source = "OrderOperation.generateTestOrderData";

        List<Product> products = ProductOperation.getInstance().getProductListByKeyword("");
        if (products.isEmpty()) {
            io.printErrorMessage(source, "No products found. Load the product data first.");
            return;
        }

        List<String> customerIds = createTestCustomers(10);
        if (customerIds.isEmpty()) {
            io.printErrorMessage(source, "Could not create test customers.");
            return;
        }

        try {
            List<String> lines = readLines();
            Set<String> taken = new HashSet<>(seenIds);
            for (String line : lines) {
                Map<String, String> r = parseRecord(line);
                if (r != null) taken.add(r.get("order_id"));
            }

            for (String customerId : customerIds) {
                int count = 50 + random.nextInt(151); // 50 to 200 orders
                for (int i = 0; i < count; i++) {
                    Product p = products.get(random.nextInt(products.size()));
                    Order order = newOrder(taken, customerId, p.getProductID(), randomOrderTime());
                    if (order == null) {
                        io.printErrorMessage(source, "No free order ids left.");
                        writeLines(lines);
                        return;
                    }
                    lines.add(order.toString());
                }
            }
            writeLines(lines); // one write for all the new orders
        } catch (IOException e) {
            io.printErrorMessage(source, "Could not write " + ORDER_FILE + ": " + e.getMessage());
        }
    }

    /**
     * Generates a chart showing the consumption (sum of order prices)
     * across 12 different months for the given customer.
     * Saves the figure into the data/figure folder.
     * @param customerId The ID of the customer
     */
    public void generateSingleCustomerConsumptionFigure(String customerId) {
        if (customerId == null || customerId.isEmpty()) {
            IOInterface.getInstance().printErrorMessage(
                    "OrderOperation.generateSingleCustomerConsumptionFigure", "Customer id is missing.");
            return;
        }
        drawConsumptionChart("Monthly Consumption of Customer " + customerId,
                monthlyTotals(customerId), "generateSingleCustomerConsumptionFigure.png");
    }

    /**
     * Generates a chart showing the consumption (sum of order prices)
     * across 12 different months for all customers.
     * Saves the figure into the data/figure folder.
     */
    public void generateAllCustomersConsumptionFigure() {
        drawConsumptionChart("Monthly Consumption of All Customers",
                monthlyTotals(null), "generateAllCustomersConsumptionFigure.png");
    }

    /**
     * Generates a graph showing the top 10 best-selling products
     * sorted in descending order.
     * Saves the figure into the data/figure folder.
     */
    public void generateAllTop10BestSellersFigure() {
        Map<String, Integer> counts = new HashMap<>();
        try {
            for (String line : readLines()) {
                Map<String, String> r = parseRecord(line);
                if (r != null && r.get("pro_id") != null) {
                    counts.merge(r.get("pro_id"), 1, Integer::sum);
                }
            }
        } catch (IOException e) {
            IOInterface.getInstance().printErrorMessage(
                    "OrderOperation.generateAllTop10BestSellersFigure",
                    "Could not read " + ORDER_FILE + ": " + e.getMessage());
            return;
        }

        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> {
            int c = b.getValue().compareTo(a.getValue()); // descending
            return c != 0 ? c : a.getKey().compareTo(b.getKey());
        });

        DefaultCategoryDataset dataset = new DefaultCategoryDataset();
        for (int i = 0; i < Math.min(10, sorted.size()); i++) {
            dataset.addValue(sorted.get(i).getValue(), "Orders", sorted.get(i).getKey());
        }

        JFreeChart chart = ChartFactory.createBarChart(
                "Top 10 Best-Selling Products", "Product ID", "Number of Orders",
                dataset, PlotOrientation.VERTICAL, false, true, false);
        saveChart(chart, "generateAllTop10BestSellersFigure.png", 900, 600);
    }

    /**
     * Removes all data in the order file.
     */
    public void deleteAllOrders() {
        try {
            for (String line : readLines()) {
                Map<String, String> r = parseRecord(line);
                if (r != null) seenIds.add(r.get("order_id"));
            }
            writeLines(new ArrayList<>());
            cache.clear();
        } catch (IOException e) {
            IOInterface.getInstance().printErrorMessage(
                    "OrderOperation.deleteAllOrders", "Could not clear " + ORDER_FILE + ": " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- helpers

    /** Picks a random o_ + 5 digit id that is not in the given set; null if none is left. */
    private String nextFreeId(Set<String> taken) {
        if (taken.size() >= 100000) return null;
        String id;
        do {
            id = String.format("o_%05d", random.nextInt(100000));
        } while (taken.contains(id));
        return id;
    }

    /**
     * Creates an Order object with a fresh unique id (added to 'taken') and caches it.
     * Returns null if no id is left.
     */
    private Order newOrder(Set<String> taken, String customerId, String productId, String time) {
        while (true) {
            String id = nextFreeId(taken);
            if (id == null) return null;
            taken.add(id);
            seenIds.add(id);
            try {
                Order order = new Order(id, customerId, productId, time);
                cache.put(id, order);
                return order;
            } catch (IllegalArgumentException e) {
                // id already used by another Order object: try a different one
            }
        }
    }

    /** Registers n random test customers and returns their user ids. */
    private List<String> createTestCustomers(int n) {
        CustomerOperation customerOp = CustomerOperation.getInstance();
        UserOperation userOp = UserOperation.getInstance();
        List<String> ids = new ArrayList<>();

        int attempts = 0;
        while (ids.size() < n && attempts++ < n * 10) {
            StringBuilder letters = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                letters.append((char) ('a' + random.nextInt(26)));
            }
            String name = "test_" + letters;                         // letters/underscore, 5+
            String password = "pass" + (1000 + random.nextInt(9000)); // letters + digits
            String email = letters + "@example.com";
            String mobile = (random.nextBoolean() ? "04" : "03")
                    + String.format("%08d", random.nextInt(100_000_000));

            if (customerOp.registerCustomer(name, password, email, mobile)) {
                User user = userOp.login(name, password);
                if (user != null) ids.add(user.getUserId());
            }
        }
        return ids;
    }

    /** Random time in the current year, spread over all 12 months. */
    private String randomOrderTime() {
        LocalDateTime t = LocalDateTime.of(LocalDate.now().getYear(),
                1 + random.nextInt(12), 1 + random.nextInt(28),
                random.nextInt(24), random.nextInt(60), random.nextInt(60));
        return t.format(TIME_FORMAT);
    }

    /**
     * Sum of order prices (the product's current price) for each month.
     * @param customerId customer to count, or null for all customers
     */
    private double[] monthlyTotals(String customerId) {
        double[] totals = new double[12];

        Map<String, Product> products = new HashMap<>();
        for (Product p : ProductOperation.getInstance().getProductListByKeyword("")) {
            products.put(p.getProductID(), p);
        }

        try {
            for (String line : readLines()) {
                Map<String, String> r = parseRecord(line);
                if (r == null) continue;
                if (customerId != null && !customerId.equals(r.get("user_id"))) continue;

                Product p = products.get(r.get("pro_id"));
                String time = r.get("order_time");
                if (p == null || time == null) continue;
                try {
                    int month = LocalDateTime.parse(time, TIME_FORMAT).getMonthValue();
                    totals[month - 1] += p.getProductCurrentPrice();
                } catch (DateTimeParseException e) {
                    // skip orders with a bad time
                }
            }
        } catch (IOException e) {
            IOInterface.getInstance().printErrorMessage(
                    "OrderOperation.monthlyTotals", "Could not read " + ORDER_FILE + ": " + e.getMessage());
        }
        return totals;
    }

    private void drawConsumptionChart(String title, double[] totals, String fileName) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();
        for (int i = 0; i < 12; i++) {
            dataset.addValue(totals[i], "Consumption", MONTHS[i]);
        }
        JFreeChart chart = ChartFactory.createLineChart(
                title, "Month", "Total Consumption",
                dataset, PlotOrientation.VERTICAL, false, true, false);
        saveChart(chart, fileName, 900, 600);
    }

    private void saveChart(JFreeChart chart, String fileName, int width, int height) {
        try {
            Files.createDirectories(Paths.get(FIGURE_DIR));
            ChartUtils.saveChartAsPNG(new File(FIGURE_DIR, fileName), chart, width, height);
        } catch (IOException e) {
            IOInterface.getInstance().printErrorMessage(
                    "OrderOperation.saveChart", "Failed to save " + fileName + ": " + e.getMessage());
        }
    }

    private List<String> readLines() throws IOException {
        if (!Files.exists(ORDER_FILE)) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Files.readAllLines(ORDER_FILE, StandardCharsets.UTF_8));
    }

    private void writeLines(List<String> lines) throws IOException {
        Path parent = ORDER_FILE.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.write(ORDER_FILE, lines, StandardCharsets.UTF_8);
    }

    /** Turns one line of the order file into a key/value map, or null if it is not an order. */
    private Map<String, String> parseRecord(String line) {
        Matcher m = FIELD_PATTERN.matcher(line);
        Map<String, String> record = new HashMap<>();
        while (m.find()) {
            record.put(m.group(1), m.group(2));
        }
        return record.containsKey("order_id") ? record : null;
    }

    /** Returns the Order object for a file record, reusing the cached one if it exists. */
    private Order toOrder(Map<String, String> r) {
        String id = r.get("order_id");
        Order order = cache.get(id);
        if (order == null) {
            try {
                order = new Order(id, r.getOrDefault("user_id", ""),
                        r.getOrDefault("pro_id", ""), r.getOrDefault("order_time", ""));
            } catch (IllegalArgumentException e) {
                return null; // malformed ID, or ID already used by an object we don't hold
            }
            cache.put(id, order);
            seenIds.add(id);
        }
        return order;
    }
}