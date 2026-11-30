public class Main {
    public static void main(String[] args) {
        // 1. Ensure the default admin account exists (admin_user / admin123)
        AdminOperation.getInstance().registerAdmin();

        // 2. Load product records from CSV files into data/products.txt (if available)
        ProductOperation.getInstance().extractProductsFromFiles();

        // 3. Launch the interactive CLI menu
        IOInterface.getInstance().mainMenu();
    }
}