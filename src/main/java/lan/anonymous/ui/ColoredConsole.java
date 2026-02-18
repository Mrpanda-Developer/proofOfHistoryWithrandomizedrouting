package lan.anonymous.ui;

/**
 * ColoredConsole provides static utility methods for colored console output.
 * This class can be used anywhere in the application for consistent
 * color formatting without needing a full UIManager instance.
 */
/*This is based on my previous implementation of the networking project :)*/
public class ColoredConsole {
    
    // ============ ANSI COLOR CODES ============
    
    /** Reset all formatting */
    public static final String RESET = "\u001B[0m";
    
    /** Regular colors */
    public static final String BLACK = "\u001B[30m";
    public static final String RED = "\u001B[31m";
    public static final String GREEN = "\u001B[32m";
    public static final String YELLOW = "\u001B[33m";
    public static final String BLUE = "\u001B[34m";
    public static final String PURPLE = "\u001B[35m";
    public static final String CYAN = "\u001B[36m";
    public static final String WHITE = "\u001B[37m";
    
    /** Bright colors */
    public static final String BRIGHT_BLACK = "\u001B[90m";
    public static final String BRIGHT_RED = "\u001B[91m";
    public static final String BRIGHT_GREEN = "\u001B[92m";
    public static final String BRIGHT_YELLOW = "\u001B[93m";
    public static final String BRIGHT_BLUE = "\u001B[94m";
    public static final String BRIGHT_PURPLE = "\u001B[95m";
    public static final String BRIGHT_CYAN = "\u001B[96m";
    public static final String BRIGHT_WHITE = "\u001B[97m";
    
    /** Background colors */
    public static final String BG_BLACK = "\u001B[40m";
    public static final String BG_RED = "\u001B[41m";
    public static final String BG_GREEN = "\u001B[42m";
    public static final String BG_YELLOW = "\u001B[43m";
    public static final String BG_BLUE = "\u001B[44m";
    public static final String BG_PURPLE = "\u001B[45m";
    public static final String BG_CYAN = "\u001B[46m";
    public static final String BG_WHITE = "\u001B[47m";
    
    /** Text styles */
    public static final String BOLD = "\u001B[1m";
    public static final String DIM = "\u001B[2m";
    public static final String ITALIC = "\u001B[3m";
    public static final String UNDERLINE = "\u001B[4m";
    public static final String BLINK = "\u001B[5m";
    public static final String REVERSE = "\u001B[7m";
    public static final String HIDDEN = "\u001B[8m";
    public static final String STRIKETHROUGH = "\u001B[9m";
    
    /** Global flag to enable/disable colors */
    private static boolean colorsEnabled = true;
    
    
    // ============ CONFIGURATION ============
    
    /**
     * Enables or disables colored output globally.
     * 
     * @param enabled true to enable colors
     */
    public static void setColorsEnabled(boolean enabled) {
        colorsEnabled = enabled;
    }
    
    /**
     * Checks if colors are enabled.
     * 
     * @return true if colors are enabled
     */
    public static boolean isColorsEnabled() {
        return colorsEnabled;
    }
    
    
    // ============ COLORED OUTPUT METHODS ============
    
    /**
     * Applies color to text.
     * 
     * @param color The ANSI color code
     * @param text The text to color
     * @return Colored text string
     */
    public static String colorize(String color, String text) {
        if (colorsEnabled) {
            return color + text + RESET;
        }
        return text;
    }
    
    /**
     * Prints text in the specified color.
     * 
     * @param color The ANSI color code
     * @param text The text to print
     */
    public static void print(String color, String text) {
        System.out.print(colorize(color, text));
    }
    
    /**
     * Prints text in the specified color followed by a newline.
     * 
     * @param color The ANSI color code
     * @param text The text to print
     */
    public static void println(String color, String text) {
        System.out.println(colorize(color, text));
    }
    
    /**
     * Prints an info message in cyan.
     * 
     * @param message The message to print
     */
    public static void info(String message) {
        System.out.println(colorize(CYAN, "ℹ " + message));
    }
    
    /**
     * Prints a success message in green.
     * 
     * @param message The message to print
     */
    public static void success(String message) {
        System.out.println(colorize(GREEN, "✓ " + message));
    }
    
    /**
     * Prints a warning message in yellow.
     * 
     * @param message The message to print
     */
    public static void warning(String message) {
        System.out.println(colorize(YELLOW, "⚠ " + message));
    }
    
    /**
     * Prints an error message in red.
     * 
     * @param message The message to print
     */
    public static void error(String message) {
        System.out.println(colorize(RED, "✗ " + message));
    }
    
    /**
     * Prints a debug message in dim white (only if debug mode is enabled).
     * 
     * @param message The message to print
     * @param debugEnabled Whether debug mode is enabled
     */
    public static void debug(String message, boolean debugEnabled) {
        if (debugEnabled) {
            System.out.println(colorize(DIM + WHITE, " " + message));
        }
    }
    
    
    // ============ FORMATTED OUTPUT ============
    
    /**
     * Prints a formatted table row.
     * 
     * @param columns The column values
     */
    public static void printTableRow(String... columns) {
        StringBuilder sb = new StringBuilder();
        for (String col : columns) {
            sb.append(String.format("%-20s", col));
        }
        System.out.println(sb.toString());
    }
    
    /**
     * Prints a header with underline.
     * 
     * @param title The header title
     */
    public static void printHeader(String title) {
        System.out.println(colorize(BOLD + CYAN, "\n" + title));
        System.out.println(colorize(CYAN, "─".repeat(title.length())));
    }
    
    /**
     * Prints a horizontal line.
     */
    public static void printLine() {
        System.out.println(colorize(DIM, "─".repeat(50)));
    }
    
    /**
     * Prints a boxed message.
     * 
     * @param message The message to box
     */
    public static void printBox(String message) {
        String line = "┌" + "─".repeat(message.length() + 2) + "┐";
        String mid = "│ " + message + " │";
        String bottom = "└" + "─".repeat(message.length() + 2) + "┘";
        
        System.out.println(colorize(CYAN, line));
        System.out.println(colorize(CYAN + BOLD, mid));
        System.out.println(colorize(CYAN, bottom));
    }
    
    
    // ============ PROGRESS INDICATORS ============
    
    /**
     * Prints a progress bar.
     * 
     * @param current Current value
     * @param total Total value
     * @param width Width of the progress bar
     */
    public static void printProgress(int current, int total, int width) {
        double percentage = (current * 100.0) / total;
        int filled = (int) (width * percentage / 100);
        
        StringBuilder bar = new StringBuilder("[");
        for (int i = 0; i < width; i++) {
            if (i < filled) {
                bar.append(colorize(GREEN, "█"));
            } else {
                bar.append(colorize(DIM, "░"));
            }
        }
        bar.append("] ").append(String.format("%.1f%%", percentage));
        
        System.out.print("\r" + bar.toString());
        if (current == total) {
            System.out.println();
        }
    }
    
    /**
     * Prints a spinning cursor to indicate activity.
     * 
     * @param active Whether the spinner should be active
     */
    private static int spinnerFrame = 0;
    private static final String[] SPINNER = {"⠋", "⠙", "⠹", "⠸", "⠼", "⠴", "⠦", "⠧", "⠇", "⠏"};
    
    public static void printSpinner(boolean active) {
        if (active) {
            System.out.print("\r" + colorize(CYAN, SPINNER[spinnerFrame % SPINNER.length]) + " ");
            spinnerFrame++;
        } else {
            System.out.print("\r" + colorize(GREEN, "✓") + " ");
        }
    }
    
    
    // ============ CLEAR SCREEN ============
    
    /**
     * Clears the console screen.
     */
    public static void clearScreen() {
        if (colorsEnabled) {
            System.out.print("\033[H\033[2J");
            System.out.flush();
        } else {
            for (int i = 0; i < 50; i++) System.out.println();
        }
    }
}