import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

/**
 * Handles all the I/O operations. All System.out.println() and Scanner
 * operations are defined in this class. Follows the Singleton pattern.
 */
public class IOInterface {

    private static final int PAGE_SIZE = 10;
    private static final String MENU_LINE = "==============================";
    private static final String TABLE_LINE = "-".repeat(87);

    private static IOInterface instance;

    private final Scanner scanner = new Scanner(System.in);
    private boolean inputClosed = false; // true once System.in has no more input
    private User currentUser = null;     // the logged-in user while a menu is open

    private IOInterface() { }

    /**
     * Returns the single instance of IOInterface.
     * @return IOInterface instance
     */
    public static synchronized IOInterface getInstance() {
        if (instance == null) {
            instance = new IOInterface();
        }
        return instance;
    }

    /**
     * Accept user input.
     * Arguments are separated by whitespace. Extra arguments are ignored and
     * missing arguments are filled with empty strings.
     * @param message   The message to display for input prompt
     * @param numOfArgs The number of arguments expected
     * @return An array of strings containing the arguments
     */
    public String[] getUserInput(String message, int numOfArgs) {
        String[] result = new String[Math.max(numOfArgs, 0)];
        Arrays.fill(result, "");

        System.out.print(message);
        if (!scanner.hasNextLine()) {
            inputClosed = true;
            System.out.println();
            return result;
        }

        String line = scanner.nextLine().trim();
        if (line.isEmpty()) {
            return result;
        }
        String[] parts = line.split("\\s+");
        for (int i = 0; i < result.length && i < parts.length; i++) {
            result[i] = parts[i];
        }
        return result;
    }

    /**
     * Display the login menu with options: (1) Login, (2) Register, (3) Quit.
     * The admin account cannot be registered (Register only creates customers).
     */
    public void mainMenu() {
        while (!inputClosed) {
            printMenu("E-Commerce System",
                    "1. Login",
                    "2. Register",
                    "3. Quit");
            String[] in = getUserInput("Enter your choice: ", 1);

            switch (in[0]) {
                case "1":
                    loginFlow();
                    break;
                case "2":
                    registerFlow();
                    break;
                case "3":
                    printMessage("Goodbye!");
                    return;
                default:
                    if (!inputClosed) {
                        printErrorMessage("IOInterface.mainMenu", "Invalid choice. Please enter 1, 2 or 3.");
                    }
            }
        }
    }

    /**
     * Display the admin menu with options:
     * (1) Show products
     * (2) Add customers
     * (3) Show customers
     * (4) Show orders
     * (5) Generate test data
     * (6) Generate all statistical figures
     * (7) Delete all data
     * (8) Logout
     */
    public void adminMenu() {
        while (!inputClosed) {
            printMenu("Admin Menu",
                    "1. Show products",
                    "2. Add customers",
                    "3. Show customers",
                    "4. Show orders",
                    "5. Generate test data",
                    "6. Generate all statistical figures",
                    "7. Delete all data",
                    "8. Logout");
            String[] in = getUserInput("Enter your choice: ", 2);

            switch (in[0]) {
                case "1":
                    browse("Product", page -> {
                        ProductListResult r = ProductOperation.getInstance().getProductList(page);
                        return new PageData(r.getProducts(), r.getCurrentPage(), r.getTotalPages());
                    });
                    break;
                case "2":
                    registerFlow();
                    break;
                case "3":
                    browse("Customer", page -> {
                        CustomerListResult r = CustomerOperation.getInstance().getCustomerList(page);
                        return new PageData(r.getCustomers(), r.getCurrentPage(), r.getTotalPages());
                    });
                    break;
                case "4": {
                    String customerId = in[1].isEmpty() ? getUserInput("Enter customer id: ", 1)[0] : in[1];
                    if (customerId.isEmpty()) {
                        if (!inputClosed) {
                            printErrorMessage("IOInterface.adminMenu", "Customer id is required.");
                        }
                        break;
                    }
                    browse("Order", page -> {
                        OrderListResult r = OrderOperation.getInstance().getOrderList(customerId, page);
                        return new PageData(r.getOrders(), r.getCurrentPage(), r.getTotalPages());
                    });
                    break;
                }
                case "5":
                    printMessage("Generating test data, please wait...");
                    OrderOperation.getInstance().generateTestOrderData();
                    printMessage("Test data generation finished.");
                    break;
                case "6": {
                    printMessage("Generating figures, please wait...");
                    ProductOperation productOp = ProductOperation.getInstance();
                    productOp.generateCategoryFigure();
                    productOp.generateDiscountFigure();
                    productOp.generateLikesCountFigure();
                    productOp.generateDiscountLikesCountFigure();
                    OrderOperation orderOp = OrderOperation.getInstance();
                    orderOp.generateAllCustomersConsumptionFigure();
                    orderOp.generateAllTop10BestSellersFigure();
                    printMessage("Figures were saved in the data/figure folder.");
                    break;
                }
                case "7": {
                    String[] confirm = getUserInput(
                            "This deletes ALL customers, products and orders. Type 'yes' to confirm: ", 1);
                    if ("yes".equalsIgnoreCase(confirm[0])) {
                        CustomerOperation.getInstance().deleteAllCustomers();
                        ProductOperation.getInstance().deleteAllProducts();
                        OrderOperation.getInstance().deleteAllOrders();
                        printMessage("All data has been deleted.");
                    } else {
                        printMessage("Cancelled. Nothing was deleted.");
                    }
                    break;
                }
                case "8":
                    printMessage("Logged out.");
                    currentUser = null;
                    return;
                default:
                    if (!inputClosed) {
                        printErrorMessage("IOInterface.adminMenu", "Invalid choice. Please enter 1 to 8.");
                    }
            }
        }
    }

    /**
     * Display the customer menu with options:
     * (1) Show profile
     * (2) Update profile
     * (3) Show products (user input could be "3 keyword" or "3")
     * (4) Show history orders
     * (5) Generate all consumption figures
     * (6) Logout
     */
    public void customerMenu() {
        if (!(currentUser instanceof Customer)) {
            printErrorMessage("IOInterface.customerMenu", "No customer is logged in.");
            return;
        }
        Customer customer = (Customer) currentUser;

        while (!inputClosed) {
            printMenu("Customer Menu",
                    "1. Show profile",
                    "2. Update profile",
                    "3. Show products",
                    "4. Show history orders",
                    "5. Generate all consumption figures",
                    "6. Logout");
            String[] in = getUserInput("Enter your choice: ", 2);

            switch (in[0]) {
                case "1":
                    printProfile(customer);
                    break;
                case "2":
                    updateProfileFlow(customer);
                    break;
                case "3": {
                    String keyword = in[1];
                    if (keyword.isEmpty()) {
                        browseProducts(page -> {
                            ProductListResult r = ProductOperation.getInstance().getProductList(page);
                            return new PageData(r.getProducts(), r.getCurrentPage(), r.getTotalPages());
                        }, customer);
                    } else {
                        List<Product> matches = ProductOperation.getInstance().getProductListByKeyword(keyword);
                        browseProducts(page -> slice(matches, page), customer);
                    }
                    break;
                }
                case "4":
                    browse("Order", page -> {
                        OrderListResult r = OrderOperation.getInstance().getOrderList(customer.getUserId(), page);
                        return new PageData(r.getOrders(), r.getCurrentPage(), r.getTotalPages());
                    });
                    break;
                case "5":
                    OrderOperation.getInstance().generateSingleCustomerConsumptionFigure(customer.getUserId());
                    printMessage("Your consumption figure was saved in the data/figure folder.");
                    break;
                case "6":
                    printMessage("Logged out.");
                    currentUser = null;
                    return;
                default:
                    if (!inputClosed) {
                        printErrorMessage("IOInterface.customerMenu", "Invalid choice. Please enter 1 to 6.");
                    }
            }
        }
    }

    /**
     * Prints out different types of lists (Customer, Product, Order).
     * Shows row number, page number, and total page number.
     * @param userRole    The role of the current user
     * @param listType    The type of list to display
     * @param objectList  The list of objects to display
     * @param pageNumber  The current page number
     * @param totalPages  The total number of pages
     */
    public void showList(String userRole, String listType, List<?> objectList,
                         int pageNumber, int totalPages) {
        printMessage("");
        printMessage("----- " + listType + " list -----");
        printMessage("Page " + pageNumber + " of " + Math.max(totalPages, 1));

        if (objectList == null || objectList.isEmpty()) {
            printMessage("(no records)");
            return;
        }
        int start = Math.max(pageNumber - 1, 0) * PAGE_SIZE;
        switch (listType) {
            case "Product":
                printProductTable(objectList, start);
                return;
            case "Customer":
                printCustomerTable(objectList, start);
                return;
            case "Order":
                printOrderTable(objectList, start);
                return;
            default:
                break;
        }
        for (int i = 0; i < objectList.size(); i++) {
            printMessage(String.format("%d. %s", start + i + 1, objectList.get(i)));
        }
    }

    /**
     * Prints out an error message and shows where the error occurred.
     * @param errorSource  The source of the error
     * @param errorMessage The error message
     */
    public void printErrorMessage(String errorSource, String errorMessage) {
        System.out.println("Error (" + errorSource + "): " + errorMessage);
    }

    /**
     * Print out the given message.
     * @param message The message to print
     */
    public void printMessage(String message) {
        System.out.println(message);
    }

    /**
     * Print out the object using the toString() method.
     * @param targetObject The object to print
     */
    public void printObject(Object targetObject) {
        System.out.println(targetObject == null ? "null" : targetObject.toString());
    }

    // ---------------------------------------------------------------- helpers

    /** Prints a menu box in the style of the E-Commerce System screen. */
    private void printMenu(String title, String... options) {
        printMessage("");
        printMessage("====== " + title + " ======");
        for (String option : options) {
            printMessage(option);
        }
        printMessage(MENU_LINE);
    }

    private void loginFlow() {
        String[] in = getUserInput("Enter username and password: ", 2);
        if (in[0].isEmpty() || in[1].isEmpty()) {
            if (!inputClosed) {
                printErrorMessage("IOInterface.login", "Username and password are both required.");
            }
            return;
        }

        User user = UserOperation.getInstance().login(in[0], in[1]);
        if (user == null) {
            printErrorMessage("IOInterface.login", "Wrong username or password.");
            return;
        }

        currentUser = user;
        printMessage("");
        printMessage("Login successful. Welcome, " + user.getUserName() + "!");
        if (user instanceof Admin) {
            adminMenu();
        } else if (user instanceof Customer) {
            customerMenu();
        }
        currentUser = null;
    }

    /** Registers a new customer (used by Register in the main menu and Add customers in the admin menu). */
    private void registerFlow() {
        String[] in = getUserInput(
                "Enter username, password, email and mobile: ", 4);
        String name = in[0], password = in[1], email = in[2], mobile = in[3];
        String source = "IOInterface.register";

        if (inputClosed) {
            return;
        }

        UserOperation userOp = UserOperation.getInstance();
        CustomerOperation customerOp = CustomerOperation.getInstance();

        if (!userOp.validateUsername(name)) {
            printErrorMessage(source, "Username must be at least 5 characters, letters or underscores only.");
        } else if (userOp.checkUsernameExist(name)) {
            printErrorMessage(source, "This username already exists.");
        } else if (!userOp.validatePassword(password)) {
            printErrorMessage(source, "Password must be at least 5 characters with at least one letter and one number.");
        } else if (!customerOp.validateEmail(email)) {
            printErrorMessage(source, "Email must be in the format username@domain.extension.");
        } else if (!customerOp.validateMobile(mobile)) {
            printErrorMessage(source, "Mobile must be exactly 10 digits and start with 04 or 03.");
        } else if (customerOp.registerCustomer(name, password, email, mobile)) {
            printMessage("Registration successful.");
        } else {
            printErrorMessage(source, "Registration failed.");
        }
    }

    private void updateProfileFlow(Customer customer) {
        printMessage("Attributes you can update: user_name, user_password, user_email, user_mobile");
        String[] in = getUserInput("Enter attribute name and new value: ", 2);
        if (in[0].isEmpty() || in[1].isEmpty()) {
            if (!inputClosed) {
                printErrorMessage("IOInterface.updateProfile", "Attribute name and new value are both required.");
            }
            return;
        }
        if (CustomerOperation.getInstance().updateProfile(in[0], in[1], customer)) {
            printMessage("Profile updated successfully.");
        } else {
            printErrorMessage("IOInterface.updateProfile",
                    "Update failed. Check the attribute name and the value "
                            + "(username: 5+ letters/underscores and not taken; password: 5+ characters with a letter and a number; "
                            + "email: username@domain.extension; mobile: 10 digits starting with 04 or 03).");
        }
    }

    /** One page of a list, as returned by a fetcher. */
    private static class PageData {
        final List<?> items;
        final int page;
        final int total;

        PageData(List<?> items, int page, int total) {
            this.items = items;
            this.page = page;
            this.total = total;
        }
    }

    private interface PageFetcher {
        PageData fetch(int page);
    }

    /** Shows a list page by page until the user presses Enter. */
    private void browse(String listType, PageFetcher fetcher) {
        String role = currentUser == null ? "" : currentUser.getUserRole();
        int page = 1;
        while (true) {
            PageData data = fetcher.fetch(page);
            showList(role, listType, data.items, data.page, data.total);
            if (data.total <= 1 || inputClosed) {
                return;
            }

            String[] in = getUserInput(
                    "Enter page number (1-" + data.total + "), or press Enter to go back: ", 1);
            if (in[0].isEmpty()) {
                return;
            }
            try {
                int wanted = Integer.parseInt(in[0]);
                if (wanted < 1 || wanted > data.total) {
                    printErrorMessage("IOInterface.browse", "Page number must be between 1 and " + data.total + ".");
                } else {
                    page = wanted;
                }
            } catch (NumberFormatException e) {
                printErrorMessage("IOInterface.browse", "Please enter a valid page number.");
            }
        }
    }

    /** Prints products as a table: No., ID, model, category, name and price. */
    private void printProductTable(List<?> objectList, int start) {
        printMessage(String.format("%-4s %-6s %-14s %-12s %-36s %10s",
                "No.", "ID", "Model", "Category", "Name", "Price"));
        printMessage(TABLE_LINE);
        for (int i = 0; i < objectList.size(); i++) {
            if (!(objectList.get(i) instanceof Product)) {
                continue;
            }
            Product p = (Product) objectList.get(i);
            printMessage(String.format(Locale.US, "%-4d %-6s %-14s %-12s %-36.36s %10.2f",
                    start + i + 1, p.getProductID(), p.getProductModel(),
                    p.getProductCategory(), p.getProductName(), p.getProductCurrentPrice()));
        }
        printMessage(TABLE_LINE);
    }

    /** Prints the customer's own profile as labeled lines (no JSON quotes). */
    private void printProfile(Customer c) {
        printMessage("");
        printMessage("----- My profile -----");
        printMessage("ID           : " + c.getUserId());
        printMessage("Username     : " + c.getUserName());
        printMessage("Email        : " + c.getUserEmail());
        printMessage("Mobile       : " + c.getUserMobile());
        printMessage("Registered   : " + c.getUserRegisterTime());
        printMessage("Password     : ********");
        printMessage("-----------------------");
    }

    /** Prints customers as a table: No., ID, username, email, mobile and register time. */
    private void printCustomerTable(List<?> objectList, int start) {
        printMessage(String.format("%-4s %-13s %-18s %-30s %-12s %-19s",
                "No.", "ID", "Username", "Email", "Mobile", "Registered"));
        printMessage(TABLE_LINE);
        for (int i = 0; i < objectList.size(); i++) {
            if (!(objectList.get(i) instanceof Customer)) {
                continue;
            }
            Customer c = (Customer) objectList.get(i);
            printMessage(String.format("%-4d %-13s %-18.18s %-30.30s %-12s %-19s",
                    start + i + 1, c.getUserId(), c.getUserName(), c.getUserEmail(),
                    c.getUserMobile(), c.getUserRegisterTime()));
        }
        printMessage(TABLE_LINE);
    }

    /** Prints orders as a table: No., order ID, customer ID, product ID and order time. */
    private void printOrderTable(List<?> objectList, int start) {
        printMessage(String.format("%-4s %-9s %-13s %-9s %-19s",
                "No.", "Order ID", "Customer ID", "Product", "Order time"));
        printMessage(TABLE_LINE);
        for (int i = 0; i < objectList.size(); i++) {
            if (!(objectList.get(i) instanceof Order)) {
                continue;
            }
            Order o = (Order) objectList.get(i);
            printMessage(String.format("%-4d %-9s %-13s %-9s %-19s",
                    start + i + 1, o.getOrderID(), o.getUserID(), o.getProductID(), o.getOrderTime()));
        }
        printMessage(TABLE_LINE);
    }

    /**
     * Shows products page by page for a customer. The customer can type a page
     * number, a product ID (for example p001) to buy it, or press Enter to go back.
     */
    private void browseProducts(PageFetcher fetcher, Customer customer) {
        int page = 1;
        while (true) {
            PageData data = fetcher.fetch(page);
            showList(customer.getUserRole(), "Product", data.items, data.page, data.total);
            String[] in = getUserInput("Enter page number (1-" + Math.max(data.total, 1)
                    + "), product ID to buy (e.g. p001), or press Enter to go back: ", 1);
            if (in[0].isEmpty()) {
                return;
            }
            if (in[0].matches("(?i)p\\d+")) {
                buyProduct(customer, in[0].toLowerCase());
                continue;
            }
            try {
                int wanted = Integer.parseInt(in[0]);
                if (wanted < 1 || wanted > data.total) {
                    printErrorMessage("IOInterface.browseProducts",
                            "Page number must be between 1 and " + data.total + ".");
                } else {
                    page = wanted;
                }
            } catch (NumberFormatException e) {
                printErrorMessage("IOInterface.browseProducts",
                        "Enter a page number, a product ID such as p001, or press Enter.");
            }
        }
    }

    /** Asks for confirmation, then places an order for the customer. */
    private void buyProduct(Customer customer, String productId) {
        String source = "IOInterface.buyProduct";
        Product product = ProductOperation.getInstance().getProductById(productId);
        if (product == null) {
            printErrorMessage(source, "No product has the ID " + productId + ".");
            return;
        }

        String[] confirm = getUserInput(String.format(Locale.US,
                "Buy %s for $%.2f? Type 'yes' to confirm: ",
                product.getProductName(), product.getProductCurrentPrice()), 1);
        if (inputClosed) {
            return;
        }
        if (!"yes".equalsIgnoreCase(confirm[0])) {
            printMessage("Purchase cancelled.");
            return;
        }

        if (OrderOperation.getInstance().createAnOrder(customer.getUserId(), productId, null)) {
            printMessage("Order placed successfully: " + product.getProductName() + ".");
            printMessage("Use \"Show history orders\" to see your orders.");
        } else {
            printErrorMessage(source, "The order could not be saved. Please try again.");
        }
    }

    /** Cuts one page out of a full list. */
    private PageData slice(List<?> all, int page) {
        int total = (int) Math.ceil(all.size() / (double) PAGE_SIZE);
        if (page < 1 || page > total) {
            return new PageData(new ArrayList<Object>(), page, total);
        }
        int from = (page - 1) * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, all.size());
        return new PageData(new ArrayList<Object>(all.subList(from, to)), page, total);
    }
}