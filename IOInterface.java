import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

/**
 * Handles all the I/O operations. All System.out.println() and Scanner
 * operations are defined in this class. Follows the Singleton pattern.
 */
public class IOInterface {

    private static final int PAGE_SIZE = 10;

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
            printMessage("");
            printMessage("===== Main Menu =====");
            printMessage("(1) Login");
            printMessage("(2) Register");
            printMessage("(3) Quit");
            String[] in = getUserInput("Please choose an option: ", 1);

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
                        printErrorMessage("IOInterface.mainMenu", "Invalid option. Please enter 1, 2 or 3.");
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
            printMessage("");
            printMessage("===== Admin Menu =====");
            printMessage("(1) Show products");
            printMessage("(2) Add customers");
            printMessage("(3) Show customers");
            printMessage("(4) Show orders (\"4\" or \"4 customer_id\")");
            printMessage("(5) Generate test data");
            printMessage("(6) Generate all statistical figures");
            printMessage("(7) Delete all data");
            printMessage("(8) Logout");
            String[] in = getUserInput("Please choose an option: ", 2);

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
                    String customerId = in[1].isEmpty() ? getUserInput("Enter the customer id: ", 1)[0] : in[1];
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
                        printErrorMessage("IOInterface.adminMenu", "Invalid option. Please enter 1 to 8.");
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
            printMessage("");
            printMessage("===== Customer Menu =====");
            printMessage("(1) Show profile");
            printMessage("(2) Update profile");
            printMessage("(3) Show products (\"3\" or \"3 keyword\")");
            printMessage("(4) Show history orders");
            printMessage("(5) Generate all consumption figures");
            printMessage("(6) Logout");
            String[] in = getUserInput("Please choose an option: ", 2);

            switch (in[0]) {
                case "1":
                    printObject(customer);
                    break;
                case "2":
                    updateProfileFlow(customer);
                    break;
                case "3": {
                    String keyword = in[1];
                    if (keyword.isEmpty()) {
                        browse("Product", page -> {
                            ProductListResult r = ProductOperation.getInstance().getProductList(page);
                            return new PageData(r.getProducts(), r.getCurrentPage(), r.getTotalPages());
                        });
                    } else {
                        List<Product> matches = ProductOperation.getInstance().getProductListByKeyword(keyword);
                        browse("Product", page -> slice(matches, page));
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
                        printErrorMessage("IOInterface.customerMenu", "Invalid option. Please enter 1 to 6.");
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
        printMessage("----- " + listType + " list (" + userRole + ") -----");
        printMessage("Page " + pageNumber + " of " + totalPages);

        if (objectList == null || objectList.isEmpty()) {
            printMessage("(no records)");
            return;
        }
        int start = Math.max(pageNumber - 1, 0) * PAGE_SIZE;
        for (int i = 0; i < objectList.size(); i++) {
            printMessage(String.format("%4d. %s", start + i + 1, objectList.get(i)));
        }
    }

    /**
     * Prints out an error message and shows where the error occurred.
     * @param errorSource  The source of the error
     * @param errorMessage The error message
     */
    public void printErrorMessage(String errorSource, String errorMessage) {
        System.out.println("[Error] " + errorSource + ": " + errorMessage);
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

    private void loginFlow() {
        String[] in = getUserInput("Enter your username and password (separated by a space): ", 2);
        if (in[0].isEmpty() || in[1].isEmpty()) {
            if (!inputClosed) {
                printErrorMessage("IOInterface.login", "Both username and password are required.");
            }
            return;
        }

        User user = UserOperation.getInstance().login(in[0], in[1]);
        if (user == null) {
            printErrorMessage("IOInterface.login", "Wrong username or password.");
            return;
        }

        currentUser = user;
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
                "Enter username, password, email and mobile (separated by spaces): ", 4);
        String name = in[0], password = in[1], email = in[2], mobile = in[3];
        String source = "IOInterface.register";

        UserOperation userOp = UserOperation.getInstance();
        CustomerOperation customerOp = CustomerOperation.getInstance();

        if (inputClosed) {
            return;
        } else if (!userOp.validateUsername(name)) {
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
        String[] in = getUserInput("Enter the attribute name and the new value (separated by a space): ", 2);
        if (in[0].isEmpty() || in[1].isEmpty()) {
            if (!inputClosed) {
                printErrorMessage("IOInterface.updateProfile", "Both the attribute name and the new value are required.");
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
                    "Enter a page number (1-" + data.total + ") or press Enter to go back: ", 1);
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