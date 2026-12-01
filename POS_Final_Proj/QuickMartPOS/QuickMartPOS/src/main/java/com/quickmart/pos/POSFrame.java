package com.quickmart.pos;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.*;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

public class POSFrame extends JFrame {
    private static final Color NAVY = UIStyle.TEAL;
    private static final Color ORANGE = UIStyle.GOLD;
    private static final Color BG = UIStyle.BG;
    private static final Color INK = UIStyle.INK;
    private static final Color MUTED = UIStyle.MUTED;
    private static final int TERMINAL_ID = 1;

    private final Auth.User user;

    private boolean isAdmin() {
        return user != null && "ADMIN".equalsIgnoreCase(user.role());
    }

    private Long activeSessionId;
    private boolean leaving;
    private UIStyle.PillLabel headerSessionPill;

    private final CashierPanel cashierPanel;
    private final ProductsPanel productsPanel;
    private final InventoryPanel inventoryPanel;
    private final CashierSalesHistoryPanel cashierSalesHistoryPanel;
    private final ReportsPanel reportsPanel;
    private final AuditLogsPanel auditLogsPanel;
    private final CardLayout pageLayout = new CardLayout();
    private final JPanel pageContainer = new JPanel(pageLayout);
    private final java.util.List<JButton> navigationButtons = new java.util.ArrayList<>();
    private final java.util.List<String> navigationPages = new java.util.ArrayList<>();

    public POSFrame(Auth.User user) throws SQLException {
        this.user = user;
        setTitle("QuickMart POS | Terminal 1");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent event) {
                leavePos(false);
            }
        });
        setMinimumSize(new Dimension(1220, 760));
        setSize(1440, 900);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG);
        UIStyle.installDefaults();

        cashierPanel = new CashierPanel();
        productsPanel = new ProductsPanel();
        inventoryPanel = new InventoryPanel();
        cashierSalesHistoryPanel = new CashierSalesHistoryPanel();
        reportsPanel = new ReportsPanel();
        auditLogsPanel = new AuditLogsPanel();

        setLayout(new BorderLayout());
        add(buildHeader(), BorderLayout.NORTH);
        add(buildSidebar(), BorderLayout.WEST);

        pageContainer.setBackground(BG);
        pageContainer.add(cashierPanel, "cashier");
        pageContainer.add(productsPanel, "products");
        pageContainer.add(inventoryPanel, "inventory");
        pageContainer.add(cashierSalesHistoryPanel, "mySales");
        pageContainer.add(reportsPanel, "reports");
        pageContainer.add(auditLogsPanel, "audit");
        pageContainer.add(buildAboutPanel(), "about");
        add(pageContainer, BorderLayout.CENTER);

        applyModernTheme(this);
        styleNavigation("cashier");
        loadOpenSession();
        syncSessionUI();
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout(18, 0));
        header.setBackground(Color.WHITE);
        header.setPreferredSize(new Dimension(10, 70));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UIStyle.BORDER),
                new EmptyBorder(10, 22, 10, 22)));

        JPanel branding = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        branding.setOpaque(false);
        JLabel logo = new JLabel("🛒");
        logo.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 28));
        logo.setForeground(NAVY);

        JPanel brandText = new JPanel();
        brandText.setOpaque(false);
        brandText.setLayout(new BoxLayout(brandText, BoxLayout.Y_AXIS));
        JLabel brand = new JLabel("QUICKMART");
        brand.setFont(new Font("SansSerif", Font.BOLD, 20));
        brand.setForeground(NAVY);
        JLabel subtitle = new JLabel("GROCERY POINT OF SALE");
        subtitle.setFont(new Font("SansSerif", Font.BOLD, 9));
        subtitle.setForeground(MUTED);
        brandText.add(brand);
        brandText.add(Box.createVerticalStrut(1));
        brandText.add(subtitle);
        branding.add(logo);
        branding.add(brandText);

        // Decluttered right-side header: User badge + Live Session Pill + Session Menu + Sign Out
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 6));
        right.setOpaque(false);

        JLabel who = new JLabel(user.fullName() + "  •  " + user.role().toUpperCase() + "  •  T1");
        who.setForeground(INK);
        who.setFont(new Font("SansSerif", Font.BOLD, 12));

        headerSessionPill = new UIStyle.PillLabel("● No Active Session", UIStyle.WARN_BG, UIStyle.WARN_FG);

        JButton sessionMenuBtn = new JButton("Cashier Session ▾");
        sessionMenuBtn.putClientProperty("quickmart.customButton", Boolean.TRUE);
        UIStyle.styleButton(sessionMenuBtn, new Color(241, 245, 249), INK);

        JPopupMenu sessionMenu = new JPopupMenu();
        JMenuItem miOpen = new JMenuItem("Open New Session");
        JMenuItem miClose = new JMenuItem("Close & Reconcile Session");
        JMenuItem miReconcile = new JMenuItem("View Live Reconciliation");
        JMenuItem miHistory = new JMenuItem("Session History");
        miOpen.addActionListener(e -> openSession());
        miClose.addActionListener(e -> closeSession());
        miReconcile.addActionListener(e -> reconcileSession());
        miHistory.addActionListener(e -> showSessionHistory());
        sessionMenu.add(miOpen);
        sessionMenu.add(miClose);
        sessionMenu.addSeparator();
        sessionMenu.add(miReconcile);
        sessionMenu.add(miHistory);
        sessionMenuBtn.addActionListener(e ->
                sessionMenu.show(sessionMenuBtn, 0, sessionMenuBtn.getHeight() + 4));

        JButton signOut = new JButton("Sign out");
        signOut.putClientProperty("quickmart.customButton", Boolean.TRUE);
        UIStyle.styleButton(signOut, UIStyle.DANGER_BG, UIStyle.DANGER_FG);
        signOut.addActionListener(e -> leavePos(true));

        right.add(who);
        right.add(headerSessionPill);
        right.add(sessionMenuBtn);
        right.add(signOut);

        header.add(branding, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel();
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBackground(NAVY);
        sidebar.setPreferredSize(new Dimension(212, 10));
        sidebar.setBorder(new EmptyBorder(22, 12, 18, 12));

        JLabel menuLabel = new JLabel("MAIN MENU");
        menuLabel.setFont(new Font("SansSerif", Font.BOLD, 10));
        menuLabel.setForeground(new Color(186, 224, 232));
        menuLabel.setBorder(new EmptyBorder(0, 12, 12, 0));
        menuLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(menuLabel);

        addNavigationButton(sidebar, "▣   Cashier POS", "cashier");
        JButton mySalesButton = addNavigationButton(sidebar, "▤   My Sales History", "mySales");
        mySalesButton.setVisible(!isAdmin());

        JButton productsButton = addNavigationButton(sidebar, "▤   Products", "products");
        JButton inventoryButton = addNavigationButton(sidebar, "▦   Inventory Monitor", "inventory");
        JButton reportsButton = addNavigationButton(sidebar, "▥   Sales & Reports", "reports");
        JButton auditButton = addNavigationButton(sidebar, "▤   Audit Logs", "audit");

        productsButton.setVisible(isAdmin());
        inventoryButton.setVisible(isAdmin());
        reportsButton.setVisible(isAdmin());
        auditButton.setVisible(isAdmin());

        sidebar.add(Box.createVerticalStrut(16));
        JSeparator separator = new JSeparator();
        separator.setForeground(new Color(45, 130, 148));
        separator.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        sidebar.add(separator);
        sidebar.add(Box.createVerticalStrut(16));

        JLabel supportLabel = new JLabel("SUPPORT");
        supportLabel.setFont(new Font("SansSerif", Font.BOLD, 10));
        supportLabel.setForeground(new Color(186, 224, 232));
        supportLabel.setBorder(new EmptyBorder(0, 12, 12, 0));
        supportLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(supportLabel);
        addNavigationButton(sidebar, "ⓘ   About & Help", "about");
        sidebar.add(Box.createVerticalGlue());

        JLabel terminal = new JLabel("QUICKMART POS  •  TERMINAL 1", SwingConstants.LEFT);
        terminal.setFont(new Font("SansSerif", Font.BOLD, 9));
        terminal.setForeground(new Color(186, 224, 232));
        terminal.setAlignmentX(Component.LEFT_ALIGNMENT);
        terminal.setBorder(new EmptyBorder(0, 12, 0, 0));
        sidebar.add(terminal);
        return sidebar;
    }

    private JButton addNavigationButton(JPanel sidebar, String text, String page) {
        JButton button = new JButton(text);
        button.putClientProperty("quickmart.navigation", Boolean.TRUE);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        button.setPreferredSize(new Dimension(186, 44));
        button.setFont(new Font("SansSerif", Font.BOLD, 12));
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.addActionListener(e -> {
            if (!isAdmin() && ("products".equals(page) || "inventory".equals(page)
                    || "reports".equals(page) || "audit".equals(page))) {
                info("You do not have permission to access this module.");
                return;
            }
            if ("mySales".equals(page) && isAdmin()) {
                info("My Sales History is available to Cashier accounts.");
                return;
            }
            pageLayout.show(pageContainer, page);
            styleNavigation(page);

            if ("cashier".equals(page)) cashierPanel.refreshCatalog();
            if ("inventory".equals(page)) inventoryPanel.reload();
            if ("reports".equals(page)) reportsPanel.reload();
            if ("audit".equals(page)) auditLogsPanel.reload();
            if ("mySales".equals(page)) cashierSalesHistoryPanel.reload();
        });

        navigationButtons.add(button);
        navigationPages.add(page);
        sidebar.add(button);
        sidebar.add(Box.createVerticalStrut(6));
        return button;
    }

    private void styleNavigation(String activePage) {
        for (int i = 0; i < navigationButtons.size(); i++) {
            boolean active = navigationPages.get(i).equals(activePage);
            JButton button = navigationButtons.get(i);
            button.setUI(new javax.swing.plaf.basic.BasicButtonUI());
            button.setOpaque(true);
            button.setContentAreaFilled(true);
            button.setBorderPainted(false);
            button.setFocusPainted(false);
            button.setBackground(active ? ORANGE : NAVY);
            button.setForeground(active ? new Color(28, 43, 48) : Color.WHITE);
            button.setBorder(new EmptyBorder(0, 14, 0, 8));
        }
    }

    private void applyModernTheme(Component component) {
        if (component instanceof JButton button) {
            if (Boolean.TRUE.equals(button.getClientProperty("quickmart.navigation"))
                    || Boolean.TRUE.equals(button.getClientProperty("quickmart.customButton"))) {
                // Skip custom-styled buttons
            } else {
                String text = button.getText() == null ? "" : button.getText().toLowerCase();
                button.setFont(new Font("SansSerif", Font.BOLD, 11));
                button.setFocusPainted(false);
                button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                button.setOpaque(true);
                button.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(new Color(203, 213, 225)),
                        new EmptyBorder(7, 12, 7, 12)));
                button.setBackground(Color.WHITE);
                button.setForeground(INK);

                if (text.contains("add product") || text.contains("apply filter")
                        || text.contains("apply threshold")) {
                    button.setBackground(NAVY);
                    button.setForeground(Color.WHITE);
                    button.setBorder(new EmptyBorder(8, 14, 8, 14));
                } else if (text.contains("remove") || text.contains("cancel")
                        || text.contains("deactivate") || text.contains("refund")) {
                    button.setForeground(UIStyle.DANGER_FG);
                    button.setBorder(BorderFactory.createCompoundBorder(
                            BorderFactory.createLineBorder(new Color(252, 165, 165)),
                            new EmptyBorder(7, 12, 7, 12)));
                }
            }
        } else if (component instanceof JTable table) {
            UIStyle.styleTable(table);
        } else if (component instanceof JTextField field) {
            field.setFont(new Font("SansSerif", Font.PLAIN, 13));
            field.setForeground(INK);
            field.setBackground(Color.WHITE);
            field.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(203, 213, 225)),
                    new EmptyBorder(7, 10, 7, 10)));
        } else if (component instanceof JComboBox<?> combo) {
            combo.setFont(new Font("SansSerif", Font.PLAIN, 12));
            combo.setBackground(Color.WHITE);
            combo.setForeground(INK);
        } else if (component instanceof JScrollPane scroll) {
            scroll.setBorder(BorderFactory.createLineBorder(UIStyle.BORDER));
            scroll.getViewport().setBackground(Color.WHITE);
        }

        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                applyModernTheme(child);
            }
        }
    }

    private JPanel buildAboutPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BG);
        panel.setBorder(new EmptyBorder(24, 24, 24, 24));

        UIStyle.RoundedPanel card = new UIStyle.RoundedPanel(16);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(28, 32, 28, 32));

        JLabel title = new JLabel("QuickMart POS");
        title.setFont(new Font("SansSerif", Font.BOLD, 24));
        title.setForeground(NAVY);
        JLabel description = new JLabel("A Java and MySQL point-of-sale system for a mini convenience store.");
        description.setForeground(MUTED);
        description.setFont(new Font("SansSerif", Font.PLAIN, 14));

        JLabel featuresTitle = new JLabel("System Features");
        featuresTitle.setFont(new Font("SansSerif", Font.BOLD, 15));
        featuresTitle.setForeground(NAVY);
        JLabel features = new JLabel("• Inventory management, real-time search, barcode lookup, and webcam scanning");
        JLabel features2 = new JLabel("• Checkout with automatic stock deduction, digital receipts, printing, sessions, and audit logs");

        JLabel shortcutsTitle = new JLabel("Keyboard Shortcuts (Cashier POS)");
        shortcutsTitle.setFont(new Font("SansSerif", Font.BOLD, 15));
        shortcutsTitle.setForeground(NAVY);
        JLabel help = new JLabel("• F2 — Focus Barcode Input     |     F12 — Complete Sale     |     Click any product card to add");

        JLabel note = new JLabel("Educational receipt only. This application does not issue official BIR tax invoices.");
        note.setForeground(MUTED);

        for (JLabel label : new JLabel[]{description, featuresTitle, features, features2, shortcutsTitle, help, note}) {
            if (label != featuresTitle && label != shortcutsTitle) {
                label.setFont(new Font("SansSerif", Font.PLAIN, 13));
            }
            label.setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        card.add(title);
        card.add(Box.createVerticalStrut(6));
        card.add(description);
        card.add(Box.createVerticalStrut(24));
        card.add(featuresTitle);
        card.add(Box.createVerticalStrut(8));
        card.add(features);
        card.add(Box.createVerticalStrut(4));
        card.add(features2);
        card.add(Box.createVerticalStrut(22));
        card.add(shortcutsTitle);
        card.add(Box.createVerticalStrut(8));
        card.add(help);
        card.add(Box.createVerticalStrut(24));
        card.add(note);
        panel.add(card, BorderLayout.NORTH);
        return panel;
    }

    private void syncSessionUI() {
        boolean open = activeSessionId != null;
        if (open) {
            headerSessionPill.setText("● Session #" + activeSessionId + " OPEN");
            headerSessionPill.setPillColors(UIStyle.SUCCESS_BG, UIStyle.SUCCESS_FG);
        } else {
            headerSessionPill.setText("● No Active Session");
            headerSessionPill.setPillColors(UIStyle.WARN_BG, UIStyle.WARN_FG);
        }
        cashierPanel.setSessionActive(open);
    }

    private void loadOpenSession() throws SQLException {
        try (Connection connection = DB.getConnection()) {
            CashSession existing = findOpenSession(connection);
            if (existing != null && existing.userId() == user.id()) activeSessionId = existing.id();
        }
    }

    private record CashSession(long id, int userId) {}

    private static final class SessionUnavailable extends SQLException {
        SessionUnavailable() {
            super("This drawer session is no longer open for your account. Open your own session.");
        }
    }

    private CashSession findOpenSession(Connection connection) throws SQLException {
        // Prefer the current cashier's session so old duplicate sessions can each be closed by their owner.
        String sql = "SELECT id,user_id FROM cash_sessions WHERE terminal_id=? "
                + "AND status='OPEN' ORDER BY (user_id=?) DESC,id DESC LIMIT 1";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, TERMINAL_ID);
            ps.setInt(2, user.id());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new CashSession(rs.getLong(1), rs.getInt(2)) : null;
            }
        }
    }

    private void lockTerminal(Connection connection) throws SQLException {
        // Serialize open, close, checkout and refund for this terminal using the existing terminal row.
        try (PreparedStatement ps = connection.prepareStatement("SELECT id FROM terminals WHERE id=? FOR UPDATE")) {
            ps.setInt(1, TERMINAL_ID);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Terminal T1 is missing.");
            }
        }
    }

    private BigDecimal requireOpeningFloat(Connection connection, long sessionId) throws SQLException {
        String sql = "SELECT opening_float FROM cash_sessions WHERE id=? AND terminal_id=? "
                + "AND user_id=? AND status='OPEN'";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            ps.setInt(2, TERMINAL_ID);
            ps.setInt(3, user.id());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SessionUnavailable();
                return rs.getBigDecimal(1);
            }
        }
    }

    private void endLocalSession() {
        activeSessionId = null;
        cashierPanel.resetOrder();
        syncSessionUI();
    }

    private void openSession() {
        try (Connection connection = DB.getConnection()) {
            if (resumeSession(findOpenSession(connection))) return;
        } catch (SQLException ex) {
            error("Could not check the drawer: " + ex.getMessage());
            return;
        }

        String value = JOptionPane.showInputDialog(this, "Enter opening cash float (PHP):", "0.00");
        if (value == null) return;
        try {
            BigDecimal amount = parseCash(value);
            Long sessionId = null;
            CashSession existing;
            try (Connection connection = DB.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    lockTerminal(connection);
                    existing = findOpenSession(connection);
                    if (existing == null) {
                        String sql = "INSERT INTO cash_sessions(user_id,terminal_id,opening_float,status) "
                                + "VALUES(?,?,?,'OPEN')";
                        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                            ps.setInt(1, user.id());
                            ps.setInt(2, TERMINAL_ID);
                            ps.setBigDecimal(3, amount);
                            ps.executeUpdate();
                            try (ResultSet rs = ps.getGeneratedKeys()) {
                                if (!rs.next()) throw new SQLException("Could not obtain the new session ID.");
                                sessionId = rs.getLong(1);
                            }
                        }
                        audit(connection, "OPEN_SESSION", "Opened session #" + sessionId + " with PHP " + amount);
                    }
                    connection.commit();
                } catch (SQLException ex) {
                    connection.rollback();
                    throw ex;
                }
            }
            if (resumeSession(existing)) return;
            activeSessionId = sessionId;
            syncSessionUI();
            info("Session #" + activeSessionId + " opened successfully."
                    + (amount.signum() == 0 ? "\nThe drawer has no opening cash. Ask for exact payment until it has cash for change." : ""));
        } catch (NumberFormatException ex) {
            error("Enter a valid non-negative amount.");
        } catch (SQLException ex) {
            error("Could not open session: " + ex.getMessage());
        }
    }

    private boolean resumeSession(CashSession session) {
        if (activeSessionId != null && (session == null || activeSessionId != session.id())) endLocalSession();
        if (session == null) return false;
        if (session.userId() != user.id()) {
            info("Another user has an open drawer on T1. The session owner must close it first.");
        } else {
            activeSessionId = session.id();
            syncSessionUI();
            info("A cashier session is already open for your account.");
        }
        return true;
    }

    private record DrawerActivity(BigDecimal sales, BigDecimal refunds) {
        BigDecimal netCash() {
            return sales.subtract(refunds);
        }
    }

    private DrawerActivity drawerActivity(Connection connection, long sessionId) throws SQLException {
        // Count cash collected in the sale's original session, then subtract payouts from this drawer.
        String sql = "SELECT (SELECT COALESCE(SUM(s.total),0) FROM sales s WHERE s.session_id=? "
                + "AND (s.status='COMPLETED' OR EXISTS "
                + "(SELECT 1 FROM sale_reversals r WHERE r.sale_id=s.id))) AS cash_sales, "
                + "(SELECT COALESCE(SUM(amount),0) FROM sale_reversals WHERE session_id=?) AS refunds";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            ps.setLong(2, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new DrawerActivity(rs.getBigDecimal("cash_sales"), rs.getBigDecimal("refunds"));
            }
        }
    }

    private void closeSession() {
        if (activeSessionId == null) {
            info("There is no open session for your account.");
            return;
        }
        long sessionId = activeSessionId;
        try {
            BigDecimal expected;
            try (Connection connection = DB.getConnection()) {
                expected = requireOpeningFloat(connection, sessionId).add(drawerActivity(connection, sessionId).netCash());
            }
            String draftWarning = cashierPanel.cartModel.getRowCount() == 0 ? ""
                    : "\nClosing the session will discard the current unsold cart.";
            String value = JOptionPane.showInputDialog(this,
                    "Expected cash: PHP " + money(expected) + draftWarning + "\nEnter actual cash counted:",
                    expected.toPlainString());
            if (value == null) return;
            BigDecimal actual = parseCash(value);
            BigDecimal variance = actual.subtract(expected);
            try (Connection connection = DB.getConnection()) {
                connection.setAutoCommit(false);
                try {
                    lockTerminal(connection);
                    BigDecimal currentExpected = requireOpeningFloat(connection, sessionId)
                            .add(drawerActivity(connection, sessionId).netCash());
                    if (currentExpected.compareTo(expected) != 0) {
                        throw new SQLException("Drawer activity changed while you were counting cash. Reopen the dialog and recount.");
                    }
                    String sql = "UPDATE cash_sessions SET expected_cash=?,actual_cash=?,variance=?,"
                            + "status='CLOSED',closed_at=NOW() WHERE id=? AND status='OPEN' AND user_id=?";
                    try (PreparedStatement ps = connection.prepareStatement(sql)) {
                        ps.setBigDecimal(1, expected);
                        ps.setBigDecimal(2, actual);
                        ps.setBigDecimal(3, variance);
                        ps.setLong(4, sessionId);
                        ps.setInt(5, user.id());
                        if (ps.executeUpdate() != 1) throw new SessionUnavailable();
                    }
                    audit(connection, "CLOSE_SESSION", "Closed session #" + sessionId + "; variance PHP " + variance);
                    connection.commit();
                } catch (SQLException ex) {
                    connection.rollback();
                    throw ex;
                }
            }
            endLocalSession();
            JOptionPane.showMessageDialog(this,
                    "Session closed.\nExpected: PHP " + money(expected)
                    + "\nActual: PHP " + money(actual) + "\nVariance: PHP " + money(variance),
                    "Cash Reconciliation", JOptionPane.INFORMATION_MESSAGE);
        } catch (NumberFormatException ex) {
            error("Enter a valid non-negative amount.");
        } catch (SessionUnavailable ex) {
            endLocalSession();
            error(ex.getMessage());
        } catch (SQLException ex) {
            error("Could not close session: " + ex.getMessage());
        }
    }

    private void reconcileSession() {
        if (activeSessionId == null) {
            info("No active session. Use Session History to review closed sessions.");
            return;
        }
        try {
            BigDecimal openingFloat;
            DrawerActivity activity;
            try (Connection connection = DB.getConnection()) {
                openingFloat = requireOpeningFloat(connection, activeSessionId);
                activity = drawerActivity(connection, activeSessionId);
            }
            BigDecimal expected = openingFloat.add(activity.netCash());
            JOptionPane.showMessageDialog(this,
                    "SESSION RECONCILIATION\n\nSession: #" + activeSessionId
                    + "\nOpening cash: PHP " + money(openingFloat)
                    + "\nCash sales: PHP " + money(activity.sales())
                    + "\nRefunds paid: PHP " + money(activity.refunds())
                    + "\nExpected cash: PHP " + money(expected)
                    + "\n\nUse Close session to enter the actual cash counted.",
                    "Reconcile", JOptionPane.INFORMATION_MESSAGE);
        } catch (SessionUnavailable ex) {
            endLocalSession();
            error(ex.getMessage());
        } catch (SQLException ex) { error(ex.getMessage()); }
    }

    private void showSessionHistory() {
        String sql = "SELECT cs.id,u.username,t.code,cs.opening_float,cs.expected_cash,cs.actual_cash,cs.variance,cs.status,cs.opened_at,cs.closed_at "
                + "FROM cash_sessions cs JOIN users u ON cs.user_id=u.id JOIN terminals t ON cs.terminal_id=t.id "
                + (isAdmin() ? "" : "WHERE cs.user_id=? ")
                + "ORDER BY cs.id DESC LIMIT 100";

        try (Connection c = DB.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            if (!isAdmin()) ps.setInt(1, user.id());
            try (ResultSet rs = ps.executeQuery()) {
                DefaultTableModel m = new DefaultTableModel(new Object[]{
                        "Session","Cashier","Terminal","Opening","Expected","Actual","Variance","Status","Opened","Closed"}, 0);
                while (rs.next()) m.addRow(new Object[]{rs.getLong("id"),rs.getString("username"),rs.getString("code"),
                        rs.getBigDecimal("opening_float"),rs.getBigDecimal("expected_cash"),rs.getBigDecimal("actual_cash"),
                        rs.getBigDecimal("variance"),rs.getString("status"),rs.getTimestamp("opened_at"),rs.getTimestamp("closed_at")});
                JTable table = new JTable(m);
                UIStyle.styleTable(table);
                UIStyle.applyStatusBadgeRenderer(table, 7);
                table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
                for (int col = 0; col < table.getColumnCount(); col++) {
                    table.getColumnModel().getColumn(col).setPreferredWidth(col >= 8 ? 150 : 95);
                }
                JScrollPane pane = new JScrollPane(table);
                pane.setPreferredSize(new Dimension(1020, 380));
                JOptionPane.showMessageDialog(this, pane, "Cashier Session History", JOptionPane.PLAIN_MESSAGE);
            }
        } catch (SQLException ex) { error(ex.getMessage()); }
    }

    private void audit(String action, String details) {
        try (Connection connection = DB.getConnection()) {
            audit(connection, action, details);
        } catch (SQLException ex) { ex.printStackTrace(); }
    }

    private void audit(Connection connection, String action, String details) throws SQLException {
        String sql = "INSERT INTO audit_logs(user_id,terminal_id,action,details) VALUES(?,?,?,?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, user.id());
            ps.setInt(2, TERMINAL_ID);
            ps.setString(3, action);
            ps.setString(4, details);
            ps.executeUpdate();
        }
    }

    private void leavePos(boolean returnToLogin) {
        if (leaving) return;
        leaving = true;
        try {
            if (activeSessionId != null) {
                String action = returnToLogin ? "signing out" : "exiting";
                int answer = JOptionPane.showConfirmDialog(this,
                        "A cashier session is still open. Close it before " + action + "?",
                        "Open session", JOptionPane.YES_NO_OPTION);
                if (answer != JOptionPane.YES_OPTION) return;
                closeSession();
                if (activeSessionId != null) return;
            }

            try (Connection connection = DB.getConnection()) {
                audit(connection, "LOGOUT", "User " + user.username() + " logged out.");
            }
            dispose();
            if (returnToLogin) new LoginFrame().setVisible(true);
        } catch (SQLException ex) {
            error("Could not record logout. Please try again. " + ex.getMessage());
        } finally {
            leaving = false;
        }
    }

    private void info(String text) {
        JOptionPane.showMessageDialog(this, text, "QuickMart POS", JOptionPane.INFORMATION_MESSAGE);
    }
    private void error(String text) {
        JOptionPane.showMessageDialog(this, text, "QuickMart POS", JOptionPane.ERROR_MESSAGE);
    }
    private static BigDecimal parseCash(String value) {
        String text = value.trim();
        if (text.matches("[0-9]{1,3}(,[0-9]{3})+(\\.[0-9]+)?")) text = text.replace(",", "");
        BigDecimal amount = new BigDecimal(text);
        if (amount.signum() < 0) throw new NumberFormatException();
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static String money(BigDecimal value) {
        return new DecimalFormat("#,##0.00").format(value == null ? BigDecimal.ZERO : value);
    }

    private static String discountDescription(BigDecimal regularPrice, BigDecimal discountPercent) {
        if (discountPercent.signum() == 0) return "";
        return " (" + discountPercent.stripTrailingZeros().toPlainString()
                + "% off PHP " + money(regularPrice) + ")";
    }

    private record Product(int id, String barcode, String name, String category,
                           BigDecimal price, BigDecimal discountPercent, int stock) {
        BigDecimal sellingPrice() {
            return price.multiply(BigDecimal.ONE.subtract(discountPercent.movePointLeft(2)))
                    .setScale(2, RoundingMode.HALF_UP);
        }
    }

    private static Product readProduct(ResultSet rs) throws SQLException {
        return new Product(rs.getInt("id"), rs.getString("barcode"), rs.getString("name"),
                rs.getString("category"), rs.getBigDecimal("price"),
                rs.getBigDecimal("discount_percent"), rs.getInt("stock"));
    }

    // =========================================================================
    // 1. CASHIER POS PANEL (Search + 3-Col Clickable Cards + Unified Cart)
    // =========================================================================
    private class CashierPanel extends JPanel {
        private static final String ACTIVE_PRODUCT_BY_ID =
                "SELECT id,barcode,name,category,price,discount_percent,stock FROM products WHERE id=? AND active=1";
        private final JTextField searchField = new JTextField();
        private final JTextField barcodeField = new JTextField();
        private final JTextField cashField = new JTextField();
        private final JLabel subtotalLabel = new JLabel("PHP 0.00");
        private final JLabel discountLabel = new JLabel("PHP 0.00");
        private final JLabel totalLabel = new JLabel("PHP 0.00");
        private final JLabel changeLabel = new JLabel("PHP 0.00");
        private final JPanel sessionBanner = new JPanel(new BorderLayout(10, 0));
        private final JLabel sessionBannerText = new JLabel("No cashier session is open. Open a session before checkout.");

        private final DefaultTableModel cartModel = new DefaultTableModel(
                new Object[]{"ID","Product","Barcode","Price","Qty","Total","Regular price","Discount %"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        private final JTable cartTable = new JTable(cartModel) {
            @Override public String getToolTipText(MouseEvent event) {
                int row = rowAtPoint(event.getPoint());
                int column = columnAtPoint(event.getPoint());
                if (row >= 0 && column >= 0 && convertColumnIndexToModel(column) == 1) {
                    return String.valueOf(getValueAt(row, column));
                }
                return super.getToolTipText(event);
            }
        };
        private final JPanel productGrid = new JPanel(new GridLayout(0, 3, 12, 12));
        private final JPanel categoryBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        private String selectedCategory = "All";

        CashierPanel() {
            setLayout(new BorderLayout(14, 12));
            setBackground(BG);
            setBorder(new EmptyBorder(14, 16, 14, 16));

            // Prominent amber warning banner when session is closed
            sessionBanner.setBackground(UIStyle.WARN_BG);
            sessionBanner.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(252, 211, 77)),
                    new EmptyBorder(8, 14, 8, 14)));
            sessionBannerText.setFont(new Font("SansSerif", Font.BOLD, 12));
            sessionBannerText.setForeground(UIStyle.WARN_FG);
            JButton quickOpenBtn = new JButton("Open Session Now");
            quickOpenBtn.putClientProperty("quickmart.customButton", Boolean.TRUE);
            UIStyle.styleButton(quickOpenBtn, UIStyle.WARN_FG, Color.WHITE);
            quickOpenBtn.setFont(new Font("SansSerif", Font.BOLD, 11));
            quickOpenBtn.setBorder(new EmptyBorder(5, 12, 5, 12));
            quickOpenBtn.addActionListener(e -> openSession());
            sessionBanner.add(sessionBannerText, BorderLayout.WEST);
            sessionBanner.add(quickOpenBtn, BorderLayout.EAST);
            add(sessionBanner, BorderLayout.NORTH);

            JPanel browse = buildProductBrowser();
            JPanel order = buildCartAndCheckoutPanel();
            order.setPreferredSize(new Dimension(440, 10));

            add(browse, BorderLayout.CENTER);
            add(order, BorderLayout.EAST);

            // Configure Cart Table columns
            cartTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            cartTable.getColumnModel().getColumn(0).setMinWidth(0);
            cartTable.getColumnModel().getColumn(0).setMaxWidth(0);
            cartTable.getColumnModel().getColumn(0).setWidth(0);
            cartTable.getColumnModel().getColumn(2).setMinWidth(0);
            cartTable.getColumnModel().getColumn(2).setMaxWidth(0);
            cartTable.getColumnModel().getColumn(2).setWidth(0);
            cartTable.removeColumn(cartTable.getColumnModel().getColumn(7));
            cartTable.removeColumn(cartTable.getColumnModel().getColumn(6));
            cartTable.getColumnModel().getColumn(1).setPreferredWidth(190);
            cartTable.getColumnModel().getColumn(3).setPreferredWidth(68);
            cartTable.getColumnModel().getColumn(4).setPreferredWidth(46);
            cartTable.getColumnModel().getColumn(5).setPreferredWidth(78);

            barcodeField.addActionListener(e -> addBarcode());

            // Live search filter
            searchField.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { reloadProductCards(); }
                @Override public void removeUpdate(DocumentEvent e) { reloadProductCards(); }
                @Override public void changedUpdate(DocumentEvent e) { reloadProductCards(); }
            });

            // Live change calculator as cashier types cash received
            cashField.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { updateChangePreview(); }
                @Override public void removeUpdate(DocumentEvent e) { updateChangePreview(); }
                @Override public void changedUpdate(DocumentEvent e) { updateChangePreview(); }
            });

            // Keyboard shortcuts: F2 -> Focus Barcode, F12 -> Complete Sale
            getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0), "focusBarcode");
            getActionMap().put("focusBarcode", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent e) { barcodeField.requestFocusInWindow(); }
            });
            getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_F12, 0), "completeSale");
            getActionMap().put("completeSale", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent e) { completeSale(); }
            });

            reloadProductCards();
        }

        private JPanel buildProductBrowser() {
            UIStyle.RoundedPanel panel = new UIStyle.RoundedPanel(16);
            panel.setLayout(new BorderLayout(8, 12));
            panel.setBorder(new EmptyBorder(16, 16, 16, 16));

            JPanel north = new JPanel();
            north.setOpaque(false);
            north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));

            // Search bar + Webcam scanner row
            JPanel searchRow = new JPanel(new BorderLayout(8, 0));
            searchRow.setOpaque(false);
            searchRow.setAlignmentX(Component.LEFT_ALIGNMENT);

            JPanel searchWrapper = new JPanel(new BorderLayout(8, 0));
            searchWrapper.setBackground(new Color(248, 250, 252));
            searchWrapper.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UIStyle.BORDER),
                    new EmptyBorder(2, 10, 2, 10)));
            JLabel searchLabel = new JLabel("Search products");
            searchLabel.setLabelFor(searchField);
            searchField.setBorder(new EmptyBorder(6, 4, 6, 4));
            searchField.setBackground(new Color(248, 250, 252));
            searchField.setToolTipText("Type product name or barcode to filter");
            JButton clearSearch = new JButton("✕");
            clearSearch.putClientProperty("quickmart.customButton", Boolean.TRUE);
            clearSearch.setBorderPainted(false);
            clearSearch.setContentAreaFilled(false);
            clearSearch.setForeground(MUTED);
            clearSearch.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            clearSearch.addActionListener(e -> searchField.setText(""));
            searchWrapper.add(searchLabel, BorderLayout.WEST);
            searchWrapper.add(searchField, BorderLayout.CENTER);
            searchWrapper.add(clearSearch, BorderLayout.EAST);

            JButton scannerButton = new JButton("▦  Webcam Scanner");
            scannerButton.putClientProperty("quickmart.customButton", Boolean.TRUE);
            UIStyle.styleButton(scannerButton, UIStyle.TEAL_SOFT, UIStyle.TEAL_DARK);
            scannerButton.addActionListener(e -> showScannerDialog());

            JButton cashierRefundButton = new JButton("Refund / Void");
            cashierRefundButton.setVisible(!isAdmin());
            cashierRefundButton.addActionListener(e -> requestRefundWithAdminApproval());

            JPanel rightTools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
            rightTools.setOpaque(false);
            rightTools.add(cashierRefundButton);
            rightTools.add(scannerButton);

            searchRow.add(searchWrapper, BorderLayout.CENTER);
            searchRow.add(rightTools, BorderLayout.EAST);

            categoryBar.setOpaque(false);
            categoryBar.setAlignmentX(Component.LEFT_ALIGNMENT);

            north.add(searchRow);
            north.add(Box.createVerticalStrut(10));
            north.add(categoryBar);
            panel.add(north, BorderLayout.NORTH);

            // Grid wrapper inside vertical-only JScrollPane so cards never clip horizontally
            JPanel gridHolder = new JPanel(new BorderLayout());
            gridHolder.setOpaque(false);
            productGrid.setOpaque(false);
            gridHolder.add(productGrid, BorderLayout.NORTH);

            JScrollPane scroll = new JScrollPane(gridHolder);
            scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.getVerticalScrollBar().setUnitIncrement(16);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            scroll.getViewport().setBackground(Color.WHITE);
            panel.add(scroll, BorderLayout.CENTER);

            rebuildCategories();
            return panel;
        }

        private void rebuildCategories() {
            categoryBar.removeAll();
            java.util.LinkedHashSet<String> categories = new java.util.LinkedHashSet<>();
            categories.add("All");
            try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(
                    "SELECT DISTINCT COALESCE(NULLIF(TRIM(category),''),'Uncategorized') AS category FROM products WHERE active=1 ORDER BY category");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) categories.add(rs.getString("category"));
            } catch (SQLException ex) { error("Could not load categories: " + ex.getMessage()); }

            for (String category : categories) {
                boolean active = category.equals(selectedCategory);
                JButton button = new JButton(category);
                button.putClientProperty("quickmart.customButton", Boolean.TRUE);
                button.setFont(new Font("SansSerif", Font.BOLD, 11));
                button.setFocusPainted(false);
                button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                button.setBorder(new EmptyBorder(6, 14, 6, 14));
                button.setBackground(active ? NAVY : new Color(241, 245, 249));
                button.setForeground(active ? Color.WHITE : INK);
                button.addActionListener(e -> {
                    selectedCategory = category;
                    rebuildCategories();
                    reloadProductCards();
                });
                categoryBar.add(button);
            }
            categoryBar.revalidate();
            categoryBar.repaint();
        }

        private void reloadProductCards() {
            productGrid.removeAll();
            String query = searchField.getText() == null ? "" : searchField.getText().trim();
            boolean filterCat = !"All".equals(selectedCategory);
            boolean filterSearch = !query.isEmpty();

            String sql = "SELECT id,barcode,name,category,price,discount_percent,stock,photo_jpeg FROM products WHERE active=1 "
                    + (filterCat ? "AND COALESCE(NULLIF(TRIM(category),''),'Uncategorized')=? " : "")
                    + (filterSearch ? "AND (name LIKE ? OR barcode LIKE ?) " : "")
                    + "ORDER BY name";

            try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                int idx = 1;
                if (filterCat) ps.setString(idx++, selectedCategory);
                if (filterSearch) {
                    ps.setString(idx++, "%" + query + "%");
                    ps.setString(idx++, "%" + query + "%");
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        productGrid.add(productCard(readProduct(rs), rs.getBytes("photo_jpeg")));
                    }
                }
            } catch (SQLException ex) { error("Could not load products: " + ex.getMessage()); }

            if (productGrid.getComponentCount() == 0) {
                JLabel empty = new JLabel("No matching products found.");
                empty.setForeground(MUTED);
                productGrid.add(empty);
            }
            productGrid.revalidate();
            productGrid.repaint();
        }

        private JPanel productCard(Product product, byte[] photo) {
            boolean inStock = product.stock() > 0;
            UIStyle.RoundedPanel card = new UIStyle.RoundedPanel(14);
            card.setLayout(new BorderLayout(6, 8));
            card.setBorder(new EmptyBorder(10, 10, 10, 10));
            if (inStock) {
                card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            }

            // Image container with dark-teal price pill
            JPanel imageBox = new JPanel(new BorderLayout());
            imageBox.setBackground(new Color(248, 250, 252));
            imageBox.setBorder(new EmptyBorder(6, 6, 6, 6));

            ImageIcon thumbnail = ProductPhoto.icon(photo, 88);
            JLabel visual = new JLabel(thumbnail == null ? "▣" : "", thumbnail, SwingConstants.CENTER);
            visual.setFont(new Font("SansSerif", Font.PLAIN, 36));
            visual.setForeground(new Color(148, 163, 184));
            visual.setPreferredSize(new Dimension(110, 92));
            imageBox.add(visual, BorderLayout.CENTER);

            JPanel priceRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
            priceRow.setOpaque(false);
            UIStyle.PillLabel pricePill = new UIStyle.PillLabel(
                    "PHP " + money(product.sellingPrice()), UIStyle.TEAL_DARK, Color.WHITE);
            pricePill.setFont(new Font("SansSerif", Font.BOLD, 11));
            priceRow.add(pricePill);
            imageBox.add(priceRow, BorderLayout.SOUTH);

            // Product title + stock pill
            JLabel name = new JLabel("<html><b>" + html(product.name()) + "</b></html>");
            name.setFont(new Font("SansSerif", Font.PLAIN, 12));
            name.setForeground(INK);

            JPanel footerRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
            footerRow.setOpaque(false);
            UIStyle.PillLabel stockPill;
            if (!inStock) {
                stockPill = new UIStyle.PillLabel("Out of stock", UIStyle.DANGER_BG, UIStyle.DANGER_FG);
            } else if (product.stock() <= 10) {
                stockPill = new UIStyle.PillLabel("Low: " + product.stock(), UIStyle.WARN_BG, UIStyle.WARN_FG);
            } else {
                stockPill = new UIStyle.PillLabel("In stock: " + product.stock(), UIStyle.SUCCESS_BG, UIStyle.SUCCESS_FG);
            }
            stockPill.setFont(new Font("SansSerif", Font.BOLD, 10));
            stockPill.setBorder(new EmptyBorder(2, 8, 2, 8));
            footerRow.add(stockPill);

            if (product.discountPercent().signum() > 0) {
                UIStyle.PillLabel discPill = new UIStyle.PillLabel(
                        "-" + product.discountPercent().stripTrailingZeros().toPlainString() + "%",
                        UIStyle.TEAL_SOFT, UIStyle.TEAL_DARK);
                discPill.setFont(new Font("SansSerif", Font.BOLD, 10));
                discPill.setBorder(new EmptyBorder(2, 7, 2, 7));
                footerRow.add(discPill);
            }

            JPanel infoBox = new JPanel(new BorderLayout(0, 6));
            infoBox.setOpaque(false);
            infoBox.add(name, BorderLayout.CENTER);
            infoBox.add(footerRow, BorderLayout.SOUTH);

            card.add(imageBox, BorderLayout.NORTH);
            card.add(infoBox, BorderLayout.CENTER);

            if (inStock) {
                card.addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) {
                        card.setBorderColor(NAVY);
                        card.setBackground(new Color(248, 252, 253));
                    }
                    @Override public void mouseExited(MouseEvent e) {
                        card.setBorderColor(UIStyle.BORDER);
                        card.setBackground(Color.WHITE);
                    }
                    @Override public void mouseClicked(MouseEvent e) {
                        addProductById(product.id());
                    }
                });
            }
            return card;
        }

        private String html(String value) {
            return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }

        private void showScannerDialog() {
            CameraDialog.scan(this, barcode -> addProductByBarcode(barcode, true));
        }

        private JPanel buildCartAndCheckoutPanel() {
            UIStyle.RoundedPanel panel = new UIStyle.RoundedPanel(16);
            panel.setLayout(new BorderLayout(10, 10));
            panel.setBorder(new EmptyBorder(16, 16, 16, 16));

            // Top: Title + Barcode input
            JPanel north = new JPanel();
            north.setOpaque(false);
            north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));

            JPanel titleRow = new JPanel(new BorderLayout());
            titleRow.setOpaque(false);
            titleRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel title = new JLabel("ORDER DETAIL");
            title.setFont(new Font("SansSerif", Font.BOLD, 15));
            title.setForeground(NAVY);
            JButton clearBtn = new JButton("Clear Cart");
            clearBtn.addActionListener(e -> clearCart());
            titleRow.add(title, BorderLayout.WEST);
            titleRow.add(clearBtn, BorderLayout.EAST);

            JPanel barcodeRow = new JPanel(new BorderLayout(6, 0));
            barcodeRow.setOpaque(false);
            barcodeRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel barcodeLabel = new JLabel("Barcode");
            barcodeLabel.setLabelFor(barcodeField);
            barcodeField.setToolTipText("Scan or type barcode and press Enter (F2)");
            JButton addBtn = new JButton("Add");
            JButton findBtn = new JButton("Lookup");
            JPanel barcodeBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
            barcodeBtns.setOpaque(false);
            barcodeBtns.add(addBtn);
            barcodeBtns.add(findBtn);
            barcodeRow.add(barcodeLabel, BorderLayout.WEST);
            barcodeRow.add(barcodeField, BorderLayout.CENTER);
            barcodeRow.add(barcodeBtns, BorderLayout.EAST);

            north.add(titleRow);
            north.add(Box.createVerticalStrut(10));
            north.add(barcodeRow);

            // Center: Cart items table + item actions
            JPanel center = new JPanel(new BorderLayout(0, 8));
            center.setOpaque(false);
            JScrollPane scroll = new JScrollPane(cartTable);
            scroll.setBorder(BorderFactory.createLineBorder(UIStyle.BORDER));

            JPanel itemActions = new JPanel(new GridLayout(1, 2, 6, 0));
            itemActions.setOpaque(false);
            JButton qtyBtn = new JButton("Edit Qty");
            JButton removeBtn = new JButton("Remove Item");
            itemActions.add(qtyBtn);
            itemActions.add(removeBtn);

            center.add(scroll, BorderLayout.CENTER);
            center.add(itemActions, BorderLayout.SOUTH);

            // South: Stacked Totals + Cash Input + Live Change + Complete Sale Button
            JPanel checkoutBox = new JPanel();
            checkoutBox.setBackground(new Color(248, 250, 252));
            checkoutBox.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UIStyle.BORDER),
                    new EmptyBorder(12, 14, 12, 14)));
            checkoutBox.setLayout(new BoxLayout(checkoutBox, BoxLayout.Y_AXIS));

            subtotalLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
            discountLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
            discountLabel.setForeground(UIStyle.SUCCESS_FG);
            totalLabel.setFont(new Font("SansSerif", Font.BOLD, 24));
            totalLabel.setForeground(NAVY);
            changeLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
            changeLabel.setForeground(MUTED);

            checkoutBox.add(summaryRow("Subtotal", subtotalLabel));
            checkoutBox.add(Box.createVerticalStrut(4));
            checkoutBox.add(summaryRow("Discount", discountLabel));
            checkoutBox.add(Box.createVerticalStrut(8));
            JSeparator sep = new JSeparator();
            sep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
            checkoutBox.add(sep);
            checkoutBox.add(Box.createVerticalStrut(8));
            checkoutBox.add(summaryRow("TOTAL", totalLabel));
            checkoutBox.add(Box.createVerticalStrut(10));

            JPanel cashRow = new JPanel(new BorderLayout(8, 0));
            cashRow.setOpaque(false);
            cashRow.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel cashLbl = new JLabel("Cash Received (PHP):");
            cashLbl.setLabelFor(cashField);
            cashLbl.setFont(new Font("SansSerif", Font.BOLD, 12));
            cashField.setHorizontalAlignment(SwingConstants.RIGHT);
            cashField.setFont(new Font("SansSerif", Font.BOLD, 15));
            cashRow.add(cashLbl, BorderLayout.WEST);
            cashRow.add(cashField, BorderLayout.CENTER);
            checkoutBox.add(cashRow);
            checkoutBox.add(Box.createVerticalStrut(8));
            checkoutBox.add(summaryRow("Change Due", changeLabel));
            checkoutBox.add(Box.createVerticalStrut(12));

            JButton complete = new JButton("COMPLETE SALE  (F12)");
            complete.putClientProperty("quickmart.customButton", Boolean.TRUE);
            UIStyle.styleButton(complete, ORANGE, new Color(28, 43, 48));
            complete.setFont(new Font("SansSerif", Font.BOLD, 14));
            complete.setAlignmentX(Component.LEFT_ALIGNMENT);
            complete.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
            complete.setPreferredSize(new Dimension(360, 46));
            complete.addActionListener(e -> completeSale());
            checkoutBox.add(complete);

            panel.add(north, BorderLayout.NORTH);
            panel.add(center, BorderLayout.CENTER);
            panel.add(checkoutBox, BorderLayout.SOUTH);

            addBtn.addActionListener(e -> addBarcode());
            findBtn.addActionListener(e -> findProduct());
            qtyBtn.addActionListener(e -> changeQuantity());
            removeBtn.addActionListener(e -> removeSelected());
            return panel;
        }

        private JPanel summaryRow(String labelText, JLabel valueLabel) {
            JPanel row = new JPanel(new BorderLayout());
            row.setOpaque(false);
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel left = new JLabel(labelText);
            left.setFont(new Font("SansSerif", Font.BOLD, 12));
            left.setForeground(MUTED);
            row.add(left, BorderLayout.WEST);
            row.add(valueLabel, BorderLayout.EAST);
            return row;
        }

        void refreshCatalog() {
            rebuildCategories();
            reloadProductCards();
        }

        void setSessionActive(boolean active) {
            sessionBanner.setVisible(!active);
        }

        private Product getProductByBarcode(String barcode) throws SQLException {
            String sql = "SELECT id,barcode,name,category,price,discount_percent,stock FROM products WHERE barcode=? AND active=1";
            try (Connection c = DB.getConnection();
                 PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, barcode);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? readProduct(rs) : null;
                }
            }
        }

        private void addBarcode() {
            String barcode = barcodeField.getText().trim();
            if (barcode.isEmpty()) return;
            addProductByBarcode(barcode, false);
        }

        private String addProductByBarcode(String barcode, boolean fromCamera) {
            String failure;
            try {
                Product product = getProductByBarcode(barcode);
                if (product == null && barcode.matches("[0-9]{12}")) {
                    product = getProductByBarcode("0" + barcode);
                }
                if (product == null && barcode.matches("0[0-9]{12}")) {
                    product = getProductByBarcode(barcode.substring(1));
                }
                failure = product == null ? "Product not found: " + barcode : addProduct(product);
                if (failure == null) {
                    barcodeField.setText("");
                    return "Added " + product.name() + " to the order.";
                }
            } catch (SQLException ex) {
                failure = "Database error: " + ex.getMessage();
            }
            if (!fromCamera) info(failure);
            return failure;
        }

        private String addProduct(Product product) {
            int row = findCartRow(product.id());
            int quantity = row < 0 ? 1 : (int) cartModel.getValueAt(row, 4) + 1;
            if (quantity > product.stock()) {
                return "Not enough stock for " + product.name() + ". Available: " + product.stock();
            }
            setCartItem(row, product, quantity);
            updateTotal();
            return null;
        }

        private void setCartItem(int row, Product product, int quantity) {
            BigDecimal unitPrice = product.sellingPrice();
            Object[] item = {product.id(), product.name(), product.barcode(), unitPrice, quantity,
                    unitPrice.multiply(BigDecimal.valueOf(quantity)), product.price(), product.discountPercent()};
            if (row < 0) {
                cartModel.addRow(item);
            } else {
                for (int column = 0; column < item.length; column++) {
                    cartModel.setValueAt(item[column], row, column);
                }
            }
        }

        private int findCartRow(int productId) {
            for (int i = 0; i < cartModel.getRowCount(); i++)
                if ((int) cartModel.getValueAt(i, 0) == productId) return i;
            return -1;
        }

        private void updateTotal() {
            BigDecimal gross = BigDecimal.ZERO;
            BigDecimal net = BigDecimal.ZERO;
            for (int i = 0; i < cartModel.getRowCount(); i++) {
                int qty = (int) cartModel.getValueAt(i, 4);
                BigDecimal lineNet = (BigDecimal) cartModel.getValueAt(i, 5);
                BigDecimal regPrice = (BigDecimal) cartModel.getValueAt(i, 6);
                gross = gross.add(regPrice.multiply(BigDecimal.valueOf(qty)));
                net = net.add(lineNet);
            }
            gross = gross.setScale(2, RoundingMode.HALF_UP);
            net = net.setScale(2, RoundingMode.HALF_UP);
            BigDecimal saved = gross.subtract(net).max(BigDecimal.ZERO);

            subtotalLabel.setText("PHP " + money(gross));
            discountLabel.setText(saved.signum() > 0 ? "- PHP " + money(saved) : "PHP 0.00");
            totalLabel.setText("PHP " + money(net));
            updateChangePreview();
        }

        private void updateChangePreview() {
            BigDecimal total = cartTotal();
            String raw = cashField.getText().trim();
            if (raw.isEmpty() || cartModel.getRowCount() == 0) {
                changeLabel.setText("PHP 0.00");
                changeLabel.setForeground(MUTED);
                return;
            }
            try {
                BigDecimal tender = parseCash(raw);
                BigDecimal diff = tender.subtract(total);
                if (diff.signum() < 0) {
                    changeLabel.setText("Short PHP " + money(diff.abs()));
                    changeLabel.setForeground(UIStyle.DANGER_FG);
                } else {
                    changeLabel.setText("PHP " + money(diff));
                    changeLabel.setForeground(UIStyle.SUCCESS_FG);
                }
            } catch (NumberFormatException ex) {
                changeLabel.setText("Invalid amount");
                changeLabel.setForeground(UIStyle.DANGER_FG);
            }
        }

        private BigDecimal cartTotal() {
            BigDecimal total = BigDecimal.ZERO;
            for (int i = 0; i < cartModel.getRowCount(); i++)
                total = total.add((BigDecimal) cartModel.getValueAt(i, 5));
            return total.setScale(2, RoundingMode.HALF_UP);
        }

        private void findProduct() {
            String term = JOptionPane.showInputDialog(this, "Enter product name or barcode:");
            if (term == null || term.isBlank()) return;
            String sql = "SELECT id,barcode,name,category,price,discount_percent,stock FROM products WHERE active=1 AND (name LIKE ? OR barcode LIKE ?) ORDER BY name LIMIT 40";
            try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, "%" + term.trim() + "%");
                ps.setString(2, "%" + term.trim() + "%");
                try (ResultSet rs = ps.executeQuery()) {
                    DefaultTableModel m = new DefaultTableModel(new Object[]{"ID","Barcode","Product","Price","Stock"}, 0);
                    while (rs.next()) {
                        Product product = readProduct(rs);
                        m.addRow(new Object[]{product.id(), product.barcode(), product.name(),
                                product.sellingPrice(), product.stock()});
                    }
                    JTable t = new JTable(m);
                    UIStyle.styleTable(t);
                    int answer = JOptionPane.showConfirmDialog(this, new JScrollPane(t), "Select a product",
                            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
                    if (answer == JOptionPane.OK_OPTION && t.getSelectedRow() >= 0) {
                        int id = (int) m.getValueAt(t.convertRowIndexToModel(t.getSelectedRow()), 0);
                        addProductById(id);
                    }
                }
            } catch (SQLException ex) { error(ex.getMessage()); }
        }

        private void addProductById(int id) {
            try {
                Product product = getProductById(id);
                if (product == null) {
                    info("This product is no longer available.");
                } else {
                    String failure = addProduct(product);
                    if (failure != null) info(failure);
                }
            } catch (SQLException ex) { error(ex.getMessage()); }
        }

        private Product getProductById(int id) throws SQLException {
            try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(ACTIVE_PRODUCT_BY_ID)) {
                return getProductById(ps, id);
            }
        }

        private Product getProductById(PreparedStatement ps, int id) throws SQLException {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? readProduct(rs) : null;
            }
        }

        private void changeQuantity() {
            int viewRow = cartTable.getSelectedRow();
            if (viewRow < 0) { info("Select an item first."); return; }
            int row = cartTable.convertRowIndexToModel(viewRow);
            String value = JOptionPane.showInputDialog(this, "Enter quantity:", cartModel.getValueAt(row, 4));
            if (value == null) return;
            try {
                int qty = Integer.parseInt(value.trim());
                if (qty <= 0) throw new NumberFormatException();
                Product product = getProductById((int) cartModel.getValueAt(row, 0));
                if (product == null || qty > product.stock()) { error("Quantity exceeds available stock."); return; }
                setCartItem(row, product, qty);
                updateTotal();
            } catch (NumberFormatException ex) { error("Enter a whole number greater than zero."); }
            catch (SQLException ex) { error(ex.getMessage()); }
        }

        private void removeSelected() {
            int row = cartTable.getSelectedRow();
            if (row < 0) { info("Select an item first."); return; }
            cartModel.removeRow(cartTable.convertRowIndexToModel(row));
            updateTotal();
        }

        private void clearCart() {
            if (cartModel.getRowCount() == 0) return;
            if (JOptionPane.showConfirmDialog(this, "Clear all items in the current sale?",
                    "Cancel sale", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                resetOrder();
            }
        }

        private void resetOrder() {
            cartModel.setRowCount(0);
            cashField.setText("");
            updateTotal();
        }

        private String checkCartForCheckout(Connection connection) throws SQLException {
            var products = new java.util.ArrayList<Product>();
            try (PreparedStatement ps = connection.prepareStatement(ACTIVE_PRODUCT_BY_ID + " FOR UPDATE")) {
                for (int row = 0; row < cartModel.getRowCount(); row++) {
                    Product product = getProductById(ps, (int) cartModel.getValueAt(row, 0));
                    if (product == null) {
                        cartTable.setRowSelectionInterval(row, row);
                        return cartModel.getValueAt(row, 1) + " is no longer available. Use Remove Item to continue.";
                    }
                    if ((int) cartModel.getValueAt(row, 4) > product.stock()) {
                        cartTable.setRowSelectionInterval(row, row);
                        return "Insufficient stock for " + product.name() + ". Available: " + product.stock()
                                + ". Use Edit Qty or Remove Item to continue.";
                    }
                    products.add(product);
                }
            }

            boolean pricesChanged = false;
            for (int row = 0; row < products.size(); row++) {
                Product product = products.get(row);
                BigDecimal previousPrice = (BigDecimal) cartModel.getValueAt(row, 6);
                BigDecimal previousDiscount = (BigDecimal) cartModel.getValueAt(row, 7);
                if (previousPrice.compareTo(product.price()) != 0 || previousDiscount.compareTo(product.discountPercent()) != 0) {
                    setCartItem(row, product, (int) cartModel.getValueAt(row, 4));
                    pricesChanged = true;
                }
            }
            if (!pricesChanged) return null;
            updateTotal();
            return "Prices or discounts changed. Updated total: PHP " + money(cartTotal())
                    + ".\nReview the cart and cash received, then click Complete Sale again.";
        }

        private void completeSale() {
            if (activeSessionId == null) { error("Open a cashier session first."); return; }
            if (cartModel.getRowCount() == 0) { error("The cart is empty."); return; }

            BigDecimal total;
            BigDecimal tender;
            BigDecimal change;
            String receiptNo = "QM-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                    + "-" + (System.currentTimeMillis() % 10000);
            StringBuilder receipt = new StringBuilder();
            receipt.append("QUICKMART GROCERY\n");
            receipt.append("Receipt: ").append(receiptNo).append("\n");
            receipt.append("Date: ").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("\n");
            receipt.append("Cashier: ").append(user.fullName()).append("\n");
            receipt.append("Terminal: T1 | Session: ").append(activeSessionId).append("\n");
            receipt.append("----------------------------------------\n");

            try (Connection c = DB.getConnection()) {
                c.setAutoCommit(false);
                try {
                    lockTerminal(c);
                    BigDecimal openingCash = requireOpeningFloat(c, activeSessionId);
                    String cartMessage = checkCartForCheckout(c);
                    if (cartMessage != null) {
                        c.rollback();
                        info(cartMessage);
                        return;
                    }
                    total = cartTotal();
                    try {
                        tender = parseCash(cashField.getText());
                    } catch (NumberFormatException ex) {
                        throw new SQLException("Enter a valid cash received amount.");
                    }
                    if (tender.compareTo(total) < 0) throw new SQLException("Cash received is less than the total.");
                    change = tender.subtract(total).setScale(2, RoundingMode.HALF_UP);
                    BigDecimal drawerCash = openingCash.add(drawerActivity(c, activeSessionId).netCash());
                    // Change comes from the drawer before this sale's tender is added.
                    if (change.signum() > 0 && change.compareTo(drawerCash) > 0) {
                        throw new SQLException("Not enough cash in the drawer for PHP " + money(change)
                                + " change. Available: PHP " + money(drawerCash) + ". Ask for exact payment.");
                    }
                    long saleId;
                    String saleSql = "INSERT INTO sales(receipt_no,request_id,session_id,user_id,terminal_id,total,tender,change_amount,status) "
                            + "VALUES(?,?,?,?,?,?,?,?,'COMPLETED')";
                    try (PreparedStatement ps = c.prepareStatement(saleSql, Statement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, receiptNo);
                        ps.setString(2, UUID.randomUUID().toString());
                        ps.setLong(3, activeSessionId);
                        ps.setInt(4, user.id());
                        ps.setInt(5, TERMINAL_ID);
                        ps.setBigDecimal(6, total);
                        ps.setBigDecimal(7, tender);
                        ps.setBigDecimal(8, change);
                        ps.executeUpdate();
                        try (ResultSet rs = ps.getGeneratedKeys()) {
                            rs.next();
                            saleId = rs.getLong(1);
                        }
                    }

                    for (int i = 0; i < cartModel.getRowCount(); i++) {
                        int productId = (int) cartModel.getValueAt(i, 0);
                        String productName = (String) cartModel.getValueAt(i, 1);
                        String barcode = (String) cartModel.getValueAt(i, 2);
                        BigDecimal price = (BigDecimal) cartModel.getValueAt(i, 3);
                        int quantity = (int) cartModel.getValueAt(i, 4);
                        BigDecimal lineTotal = (BigDecimal) cartModel.getValueAt(i, 5);
                        BigDecimal regularPrice = (BigDecimal) cartModel.getValueAt(i, 6);
                        BigDecimal discountPercent = (BigDecimal) cartModel.getValueAt(i, 7);

                        try (PreparedStatement ps = c.prepareStatement(
                                "UPDATE products SET stock=stock-?,version=version+1 WHERE id=? AND active=1 AND stock>=?")) {
                            ps.setInt(1, quantity);
                            ps.setInt(2, productId);
                            ps.setInt(3, quantity);
                            if (ps.executeUpdate() != 1)
                                throw new SQLException("Insufficient stock for " + productName + ". Review the cart.");
                        }

                        try (PreparedStatement ps = c.prepareStatement(
                                "INSERT INTO sale_items(sale_id,product_id,product_name_snapshot,barcode_snapshot,"
                                + "unit_price,quantity,line_total,regular_unit_price,discount_percent) VALUES(?,?,?,?,?,?,?,?,?)")) {
                            ps.setLong(1, saleId);
                            ps.setInt(2, productId);
                            ps.setString(3, productName);
                            ps.setString(4, barcode);
                            ps.setBigDecimal(5, price);
                            ps.setInt(6, quantity);
                            ps.setBigDecimal(7, lineTotal);
                            ps.setBigDecimal(8, regularPrice);
                            ps.setBigDecimal(9, discountPercent);
                            ps.executeUpdate();
                        }

                        try (PreparedStatement ps = c.prepareStatement(
                                "INSERT INTO stock_movements(product_id,user_id,sale_id,movement_type,quantity_delta,reason) "
                                + "VALUES(?,?,?,'SALE',?,'POS sale')")) {
                            ps.setInt(1, productId);
                            ps.setInt(2, user.id());
                            ps.setLong(3, saleId);
                            ps.setInt(4, -quantity);
                            ps.executeUpdate();
                        }

                        receipt.append(productName).append("\n")
                                .append("  ").append(quantity).append(" x PHP ").append(money(price))
                                .append(discountDescription(regularPrice, discountPercent))
                                .append(" = PHP ").append(money(lineTotal)).append("\n");
                    }

                    audit(c, "COMPLETE_SALE", "Sale " + receiptNo + " total PHP " + total);
                    c.commit();
                } catch (Exception ex) {
                    c.rollback();
                    throw ex;
                }
            } catch (SessionUnavailable ex) {
                endLocalSession();
                error("Sale was not completed: " + ex.getMessage());
                return;
            } catch (Exception ex) {
                error("Sale was not completed: " + ex.getMessage());
                return;
            }

            receipt.append("----------------------------------------\n");
            receipt.append("TOTAL:  PHP ").append(money(total)).append("\n");
            receipt.append("CASH:   PHP ").append(money(tender)).append("\n");
            receipt.append("CHANGE: PHP ").append(money(change)).append("\n\n");
            receipt.append("Thank you for shopping!\n");
            receipt.append("Educational receipt; not a tax invoice.\n");

            resetOrder();
            productsPanel.reload();
            reloadProductCards();
            reportsPanel.reload();
            new ReceiptDialog(POSFrame.this, receiptNo, receipt.toString()).setVisible(true);
        }
    }

    // =========================================================================
    // 2. PRODUCTS MANAGEMENT PANEL (Wide Side-by-Side Editor + Status Pills)
    // =========================================================================
    private class ProductsPanel extends JPanel {
        private final DefaultTableModel model = new DefaultTableModel(
                new Object[]{"ID","Barcode","Product name","Category","Regular price","Discount %","Stock","Status"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        private final JTable table = new JTable(model);

        ProductsPanel() {
            setLayout(new BorderLayout(12, 12));
            setBackground(BG);
            setBorder(new EmptyBorder(18, 18, 18, 18));

            JPanel north = new JPanel(new BorderLayout(8, 8));
            north.setOpaque(false);
            JLabel heading = new JLabel("Product Catalog");
            heading.setFont(new Font("SansSerif", Font.BOLD, 22));
            heading.setForeground(NAVY);

            JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            toolbar.setOpaque(false);
            JButton add = new JButton("+ Add product");
            JButton edit = new JButton("Update product");
            JButton stock = new JButton("Adjust stock");
            JButton deactivate = new JButton("Deactivate product");
            JButton refresh = new JButton("Refresh");
            toolbar.add(add); toolbar.add(edit); toolbar.add(stock); toolbar.add(deactivate); toolbar.add(refresh);

            north.add(heading, BorderLayout.WEST);
            north.add(toolbar, BorderLayout.EAST);
            add(north, BorderLayout.NORTH);

            UIStyle.styleTable(table);
            UIStyle.applyStatusBadgeRenderer(table, 7);
            table.getColumnModel().getColumn(0).setPreferredWidth(55);
            table.getColumnModel().getColumn(2).setPreferredWidth(240);
            add(new JScrollPane(table), BorderLayout.CENTER);

            add.addActionListener(e -> editProduct(null));
            edit.addActionListener(e -> editSelected());
            deactivate.addActionListener(e -> deactivateSelected());
            stock.addActionListener(e -> adjustStock());
            refresh.addActionListener(e -> reload());
            reload();
        }

        void reload() {
            model.setRowCount(0);
            if (!isAdmin()) return;

            String sql = "SELECT id,barcode,name,category,price,discount_percent,stock,active FROM products ORDER BY name";
            try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
                while (rs.next()) model.addRow(new Object[]{rs.getInt("id"), rs.getString("barcode"),
                        rs.getString("name"), rs.getString("category"), rs.getBigDecimal("price"),
                        rs.getBigDecimal("discount_percent"), rs.getInt("stock"),
                        rs.getBoolean("active") ? "ACTIVE" : "INACTIVE"});
            } catch (SQLException ex) { error(ex.getMessage()); }
        }

        private Integer selectedId() {
            int row = table.getSelectedRow();
            return row < 0 ? null : (Integer) model.getValueAt(table.convertRowIndexToModel(row), 0);
        }

        private void editSelected() {
            Integer id = selectedId();
            if (id == null) { info("Select a product first."); return; }
            editProduct(id);
        }

        private void editProduct(Integer id) {
            if (!isAdmin()) {
                info("You do not have permission to perform this action.");
                return;
            }

            JTextField barcode = new JTextField(22);
            JTextField name = new JTextField(22);
            JTextField category = new JTextField("General", 22);
            JTextField price = new JTextField("0.00", 22);
            JTextField discount = new JTextField("0.00", 22);
            JTextField stock = new JTextField("0", 22);
            final int oldStock;
            final int originalVersion;
            byte[] existingPhoto = null;

            if (id != null) {
                String sql = "SELECT barcode,name,category,price,discount_percent,stock,photo_jpeg,version FROM products WHERE id=?";
                try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                    ps.setInt(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) return;
                        barcode.setText(rs.getString("barcode"));
                        name.setText(rs.getString("name"));
                        category.setText(rs.getString("category"));
                        price.setText(rs.getBigDecimal("price").toPlainString());
                        discount.setText(rs.getBigDecimal("discount_percent").toPlainString());
                        originalVersion = rs.getInt("version");
                        oldStock = rs.getInt("stock");
                        stock.setText(String.valueOf(oldStock));
                        existingPhoto = rs.getBytes("photo_jpeg");
                    }
                } catch (SQLException ex) { error(ex.getMessage()); return; }
            } else {
                oldStock = 0;
                originalVersion = 0;
            }

            // Side-by-side form so long product names never clip
            JPanel form = new JPanel(new GridBagLayout());
            GridBagConstraints gc = new GridBagConstraints();
            gc.insets = new Insets(6, 6, 6, 10);
            gc.anchor = GridBagConstraints.WEST;
            gc.fill = GridBagConstraints.HORIZONTAL;

            String[] labels = {"Barcode", "Product Name", "Category", "Regular Price (PHP)", "Discount (%)", "Stock Quantity"};
            JTextField[] fields = {barcode, name, category, price, discount, stock};
            for (int i = 0; i < labels.length; i++) {
                gc.gridx = 0; gc.gridy = i; gc.weightx = 0.35;
                JLabel lbl = new JLabel(labels[i]);
                lbl.setFont(new Font("SansSerif", Font.BOLD, 12));
                lbl.setLabelFor(fields[i]);
                form.add(lbl, gc);

                gc.gridx = 1; gc.weightx = 0.65;
                fields[i].setPreferredSize(new Dimension(260, 34));
                form.add(fields[i], gc);
            }

            ProductPhoto photo = new ProductPhoto(existingPhoto);
            photo.setBorder(BorderFactory.createTitledBorder("Product Photo (Optional)"));

            JPanel editor = new JPanel(new BorderLayout(18, 0));
            editor.setBorder(new EmptyBorder(6, 6, 6, 6));
            editor.add(form, BorderLayout.CENTER);
            editor.add(photo, BorderLayout.EAST);

            JButton save = new JButton("Save");
            UIStyle.styleButton(save, NAVY, Color.WHITE);
            JOptionPane pane = new JOptionPane(editor, JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION,
                    null, new Object[]{save, "Cancel"}, save);
            JDialog dialog = pane.createDialog(this, id == null ? "Add Product" : "Update Product");
            dialog.getRootPane().setDefaultButton(save);
            save.addActionListener(e -> {
                try {
                    BigDecimal p = new BigDecimal(price.getText().trim());
                    if (p.signum() < 0) throw new IllegalArgumentException("Enter a non-negative regular price.");
                    p = p.setScale(2, RoundingMode.HALF_UP);
                    BigDecimal discountPercent;
                    try {
                        discountPercent = new BigDecimal(discount.getText().trim());
                    } catch (NumberFormatException ex) {
                        throw new IllegalArgumentException("Enter a discount from 0 to 100 percent.");
                    }
                    if (discountPercent.signum() < 0 || discountPercent.compareTo(BigDecimal.valueOf(100)) > 0) {
                        throw new IllegalArgumentException("Enter a discount from 0 to 100 percent.");
                    }
                    discountPercent = discountPercent.setScale(2, RoundingMode.HALF_UP);
                    int qty = Integer.parseInt(stock.getText().trim());
                    if (barcode.getText().isBlank() || name.getText().isBlank() || qty < 0)
                        throw new IllegalArgumentException("Complete all fields using valid values.");

                    try (Connection c = DB.getConnection()) {
                        c.setAutoCommit(false);
                        try {
                            if (id == null) {
                                try (PreparedStatement ps = c.prepareStatement(
                                        "INSERT INTO products(barcode,name,category,price,discount_percent,stock,photo_jpeg) VALUES(?,?,?,?,?,?,?)")) {
                                    ps.setString(1, barcode.getText().trim());
                                    ps.setString(2, name.getText().trim());
                                    ps.setString(3, category.getText().trim());
                                    ps.setBigDecimal(4, p);
                                    ps.setBigDecimal(5, discountPercent);
                                    ps.setInt(6, qty);
                                    ps.setBytes(7, photo.jpeg());
                                    ps.executeUpdate();
                                }
                                audit(c, "ADD_PRODUCT", name.getText().trim());
                            } else {
                                try (PreparedStatement ps = c.prepareStatement(
                                        "UPDATE products SET barcode=?,name=?,category=?,price=?,discount_percent=?,stock=?,"
                                        + "photo_jpeg=CASE WHEN ? THEN ? ELSE photo_jpeg END,version=version+1 WHERE id=? AND version=?")) {
                                    ps.setString(1, barcode.getText().trim());
                                    ps.setString(2, name.getText().trim());
                                    ps.setString(3, category.getText().trim());
                                    ps.setBigDecimal(4, p);
                                    ps.setBigDecimal(5, discountPercent);
                                    ps.setInt(6, qty);
                                    ps.setBoolean(7, photo.changed());
                                    ps.setBytes(8, photo.jpeg());
                                    ps.setInt(9, id);
                                    ps.setInt(10, originalVersion);
                                    if (ps.executeUpdate() != 1) {
                                        throw new SQLException("This product changed while you were editing. Reopen it and try again.");
                                    }
                                }
                                int delta = qty - oldStock;
                                if (delta != 0) {
                                    try (PreparedStatement ps = c.prepareStatement(
                                            "INSERT INTO stock_movements(product_id,user_id,movement_type,quantity_delta,reason) "
                                            + "VALUES(?,?,'ADJUSTMENT',?,'Stock changed from product editor')")) {
                                        ps.setInt(1, id); ps.setInt(2, user.id()); ps.setInt(3, delta); ps.executeUpdate();
                                    }
                                }
                                audit(c, "UPDATE_PRODUCT", name.getText().trim());
                            }
                            c.commit();
                        } catch (SQLException ex) {
                            c.rollback();
                            throw ex;
                        }
                    }
                    dialog.dispose();
                    reload();
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(dialog, "Could not save product: " + ex.getMessage(),
                            "QuickMart POS", JOptionPane.ERROR_MESSAGE);
                }
            });
            dialog.setVisible(true);
            dialog.dispose();
        }

        private void deactivateSelected() {
            if (!isAdmin()) { info("You do not have permission to perform this action."); return; }
            Integer id = selectedId();
            if (id == null) { info("Select a product first."); return; }
            if (JOptionPane.showConfirmDialog(this, "Deactivate this product? It will no longer appear in barcode search.",
                    "Confirm", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(
                    "UPDATE products SET active=0,version=version+1 WHERE id=?")) {
                ps.setInt(1, id); ps.executeUpdate();
                audit("DEACTIVATE_PRODUCT", "Product id " + id);
                reload();
            } catch (SQLException ex) { error(ex.getMessage()); }
        }

        private void adjustStock() {
            if (!isAdmin()) { info("You do not have permission to perform this action."); return; }
            Integer id = selectedId();
            if (id == null) { info("Select a product first."); return; }
            String value = JOptionPane.showInputDialog(this, "Stock adjustment (+ to add, - to remove):", "0");
            if (value == null) return;
            try {
                int delta = Integer.parseInt(value.trim());
                if (delta == 0) return;
                try (Connection c = DB.getConnection()) {
                    c.setAutoCommit(false);
                    try {
                        try (PreparedStatement ps = c.prepareStatement(
                                "UPDATE products SET stock=stock+?,version=version+1 WHERE id=? AND stock+?>=0")) {
                            ps.setInt(1, delta); ps.setInt(2, id); ps.setInt(3, delta);
                            if (ps.executeUpdate() != 1) throw new SQLException("Stock cannot become negative.");
                        }
                        try (PreparedStatement ps = c.prepareStatement(
                                "INSERT INTO stock_movements(product_id,user_id,movement_type,quantity_delta,reason) "
                                + "VALUES(?,?,'ADJUSTMENT',?,'Manual stock adjustment')")) {
                            ps.setInt(1, id); ps.setInt(2, user.id()); ps.setInt(3, delta); ps.executeUpdate();
                        }
                        c.commit();
                    } catch (Exception ex) {
                        c.rollback();
                        throw ex;
                    } finally {
                        c.setAutoCommit(true);
                    }
                }
                audit("ADJUST_STOCK", "Product " + id + " delta " + delta);
                reload();
            } catch (Exception ex) { error("Stock adjustment failed: " + ex.getMessage()); }
        }
    }

    // =========================================================================
    // 3. INVENTORY MONITORING PANEL (Rounded KPI Cards + Status Pill Column)
    // =========================================================================
    private class InventoryPanel extends JPanel {
        private final JSpinner threshold = new JSpinner(new SpinnerNumberModel(10, 0, 999999, 1));
        private final DefaultTableModel model = new DefaultTableModel(
                new Object[]{"Product", "Barcode", "Category", "Current stock", "Alert"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
            @Override public Class<?> getColumnClass(int column) {
                return column == 3 ? Integer.class : String.class;
            }
        };
        private final JTable table = new JTable(model);
        private final JLabel productsCount = new JLabel("0");
        private final JLabel lowCount = new JLabel("0");
        private final JLabel outCount = new JLabel("0");
        private final JLabel unitsCount = new JLabel("0");
        private final JLabel summary = new JLabel("Inventory status");

        InventoryPanel() {
            setLayout(new BorderLayout(12, 12));
            setBackground(BG);
            setBorder(new EmptyBorder(18, 18, 18, 18));

            JPanel north = new JPanel(new BorderLayout(8, 8));
            north.setOpaque(false);
            JLabel heading = new JLabel("Inventory Monitoring");
            heading.setFont(new Font("SansSerif", Font.BOLD, 22));
            heading.setForeground(NAVY);

            JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
            controls.setOpaque(false);
            controls.add(new JLabel("Low-stock alert when quantity is at or below:"));
            threshold.setPreferredSize(new Dimension(110, 34));
            JSpinner.DefaultEditor thresholdEditor = (JSpinner.DefaultEditor) threshold.getEditor();
            JFormattedTextField thresholdField = thresholdEditor.getTextField();
            thresholdField.setColumns(5);
            thresholdField.setFont(new Font("SansSerif", Font.BOLD, 14));
            thresholdField.setHorizontalAlignment(JTextField.CENTER);
            controls.add(threshold);
            JButton apply = new JButton("Apply threshold");
            JButton refresh = new JButton("Refresh");
            controls.add(apply);
            controls.add(refresh);

            north.add(heading, BorderLayout.NORTH);
            north.add(controls, BorderLayout.SOUTH);
            add(north, BorderLayout.NORTH);

            JPanel metrics = new JPanel(new GridLayout(1, 4, 12, 0));
            metrics.setOpaque(false);
            metrics.add(metricCard("Active products", productsCount, NAVY));
            metrics.add(metricCard("Low-stock products", lowCount, UIStyle.WARN_FG));
            metrics.add(metricCard("Out of stock", outCount, UIStyle.DANGER_FG));
            metrics.add(metricCard("Total units in stock", unitsCount, UIStyle.SUCCESS_FG));

            UIStyle.styleTable(table);
            UIStyle.applyStatusBadgeRenderer(table, 4);
            table.setAutoCreateRowSorter(true);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

            JPanel center = new JPanel(new BorderLayout(10, 10));
            center.setOpaque(false);
            center.add(metrics, BorderLayout.NORTH);
            center.add(new JScrollPane(table), BorderLayout.CENTER);
            add(center, BorderLayout.CENTER);

            summary.setFont(new Font("SansSerif", Font.BOLD, 12));
            summary.setForeground(MUTED);
            add(summary, BorderLayout.SOUTH);
            apply.addActionListener(e -> reload());
            refresh.addActionListener(e -> reload());
            reload();
        }

        void reload() {
            model.setRowCount(0);
            if (!isAdmin()) {
                summary.setText("You do not have permission to view inventory monitoring.");
                return;
            }
            int limit = ((Number) threshold.getValue()).intValue();
            String statsSql = "SELECT COUNT(*) AS product_count, "
                    + "SUM(CASE WHEN stock>0 AND stock<=? THEN 1 ELSE 0 END) AS low_count, "
                    + "SUM(CASE WHEN stock=0 THEN 1 ELSE 0 END) AS out_count, "
                    + "COALESCE(SUM(stock),0) AS units_count FROM products WHERE active=1";
            String listSql = "SELECT name,barcode,category,stock FROM products "
                    + "WHERE active=1 AND stock<=? ORDER BY stock ASC,name ASC";
            try (Connection c = DB.getConnection()) {
                try (PreparedStatement ps = c.prepareStatement(statsSql)) {
                    ps.setInt(1, limit);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            productsCount.setText(String.valueOf(rs.getInt("product_count")));
                            lowCount.setText(String.valueOf(rs.getInt("low_count")));
                            outCount.setText(String.valueOf(rs.getInt("out_count")));
                            unitsCount.setText(String.valueOf(rs.getLong("units_count")));
                        }
                    }
                }
                try (PreparedStatement ps = c.prepareStatement(listSql)) {
                    ps.setInt(1, limit);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            int stock = rs.getInt("stock");
                            model.addRow(new Object[]{rs.getString("name"), rs.getString("barcode"),
                                    rs.getString("category"), stock,
                                    stock == 0 ? "OUT OF STOCK" : "LOW STOCK"});
                        }
                    }
                }
                summary.setText("Showing active products with stock at or below " + limit
                        + " units. Products with zero stock are marked OUT OF STOCK.");
            } catch (SQLException ex) {
                error("Could not load inventory monitoring: " + ex.getMessage());
            }
        }
    }

    private JPanel metricCard(String title, JLabel value, Color accent) {
        UIStyle.RoundedPanel card = new UIStyle.RoundedPanel(14);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        JLabel label = new JLabel(title.toUpperCase());
        label.setForeground(MUTED);
        label.setFont(new Font("SansSerif", Font.BOLD, 10));
        value.setForeground(accent);
        value.setFont(new Font("SansSerif", Font.BOLD, 24));
        card.add(label);
        card.add(Box.createVerticalStrut(6));
        card.add(value);
        return card;
    }

    // =========================================================================
    // 4. CASHIER SALES HISTORY PANEL
    // =========================================================================
    private class CashierSalesHistoryPanel extends JPanel {
        private final DefaultTableModel model = new DefaultTableModel(
                new Object[]{"Receipt Number", "Date & Time", "Items", "Total (PHP)", "Status"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
            @Override public Class<?> getColumnClass(int column) {
                return switch (column) {
                    case 2 -> Integer.class;
                    case 3 -> BigDecimal.class;
                    default -> Object.class;
                };
            }
        };
        private final JTable table = new JTable(model);
        private final JLabel summary = new JLabel("Your transaction history");

        CashierSalesHistoryPanel() {
            setLayout(new BorderLayout(12, 12));
            setBackground(BG);
            setBorder(new EmptyBorder(18, 18, 18, 18));

            JLabel heading = new JLabel("My Sales History");
            heading.setFont(new Font("SansSerif", Font.BOLD, 22));
            heading.setForeground(NAVY);
            JLabel hint = new JLabel("Double-click any receipt to view item details.");
            hint.setForeground(MUTED);
            JPanel titlePanel = new JPanel();
            titlePanel.setOpaque(false);
            titlePanel.setLayout(new BoxLayout(titlePanel, BoxLayout.Y_AXIS));
            titlePanel.add(heading);
            titlePanel.add(Box.createVerticalStrut(4));
            titlePanel.add(hint);

            JButton refresh = new JButton("Refresh");
            JButton viewReceipt = new JButton("View Receipt Details");
            JButton refund = new JButton("Request Refund / Void");
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            actions.setOpaque(false);
            actions.add(refresh);
            actions.add(viewReceipt);
            actions.add(refund);

            JPanel north = new JPanel(new BorderLayout());
            north.setOpaque(false);
            north.add(titlePanel, BorderLayout.WEST);
            north.add(actions, BorderLayout.EAST);
            add(north, BorderLayout.NORTH);

            UIStyle.styleTable(table);
            UIStyle.applyStatusBadgeRenderer(table, 4);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.setAutoCreateRowSorter(true);
            add(new JScrollPane(table), BorderLayout.CENTER);
            summary.setFont(new Font("SansSerif", Font.BOLD, 13));
            summary.setForeground(INK);
            add(summary, BorderLayout.SOUTH);

            refresh.addActionListener(e -> reload());
            viewReceipt.addActionListener(e -> showSelectedReceipt());
            refund.addActionListener(e -> requestSelectedRefund());
            table.addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2) showSelectedReceipt();
                }
            });
            reload();
        }

        void reload() {
            model.setRowCount(0);
            if (isAdmin()) {
                summary.setText("This screen is reserved for Cashier accounts.");
                return;
            }
            String sql = "SELECT s.receipt_no, s.created_at, COALESCE(SUM(si.quantity),0) AS item_count, "
                    + "s.total, s.status FROM sales s LEFT JOIN sale_items si ON si.sale_id=s.id "
                    + "WHERE s.user_id=? GROUP BY s.id ORDER BY s.created_at DESC";
            BigDecimal total = BigDecimal.ZERO;
            int count = 0;
            try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, user.id());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        BigDecimal saleTotal = rs.getBigDecimal("total");
                        model.addRow(new Object[]{rs.getString("receipt_no"), rs.getTimestamp("created_at"),
                                rs.getInt("item_count"), saleTotal, rs.getString("status")});
                        if ("COMPLETED".equalsIgnoreCase(rs.getString("status"))) total = total.add(saleTotal);
                        count++;
                    }
                }
                summary.setText("Transactions: " + count + "     Completed sales total: PHP " + money(total));
            } catch (SQLException ex) {
                error("Could not load your sales history: " + ex.getMessage());
            }
        }

        private String selectedReceipt() {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) { info("Select a transaction first."); return null; }
            int row = table.convertRowIndexToModel(viewRow);
            return String.valueOf(model.getValueAt(row, 0));
        }

        private void showSelectedReceipt() {
            String receipt = selectedReceipt();
            if (receipt == null) return;
            String sql = "SELECT s.created_at, s.total, s.tender, s.change_amount, s.status, "
                    + "si.product_name_snapshot, si.barcode_snapshot, si.quantity, si.unit_price, si.line_total "
                    + "FROM sales s LEFT JOIN sale_items si ON si.sale_id=s.id "
                    + "WHERE s.receipt_no=? AND s.user_id=? ORDER BY si.id";
            try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, receipt);
                ps.setInt(2, user.id());
                try (ResultSet rs = ps.executeQuery()) {
                    StringBuilder receiptText = new StringBuilder();
                    boolean found = false;
                    BigDecimal receiptTotal = BigDecimal.ZERO;
                    BigDecimal tender = BigDecimal.ZERO;
                    BigDecimal change = BigDecimal.ZERO;
                    while (rs.next()) {
                        if (!found) {
                            found = true;
                            receiptTotal = rs.getBigDecimal("total");
                            tender = rs.getBigDecimal("tender");
                            change = rs.getBigDecimal("change_amount");
                            receiptText.append("QUICKMART GROCERY\nReceipt: ").append(receipt)
                                    .append("\nDate: ").append(rs.getTimestamp("created_at"))
                                    .append("\nCashier: ").append(user.fullName())
                                    .append("\nStatus: ").append(rs.getString("status"))
                                    .append("\n----------------------------------------\n");
                        }
                        String product = rs.getString("product_name_snapshot");
                        if (product != null) receiptText.append(product).append(" | ")
                                .append(rs.getInt("quantity")).append(" x PHP ")
                                .append(money(rs.getBigDecimal("unit_price"))).append(" = PHP ")
                                .append(money(rs.getBigDecimal("line_total"))).append("\n");
                    }
                    if (!found) { info("Transaction was not found in your sales history."); return; }
                    receiptText.append("----------------------------------------\nTOTAL: PHP ")
                            .append(money(receiptTotal)).append("\nCASH: PHP ").append(money(tender))
                            .append("\nCHANGE: PHP ").append(money(change));
                    JTextArea area = new JTextArea(receiptText.toString(), 20, 58);
                    area.setEditable(false);
                    area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
                    JOptionPane.showMessageDialog(this, new JScrollPane(area), "Receipt Details - " + receipt,
                            JOptionPane.INFORMATION_MESSAGE);
                }
            } catch (SQLException ex) {
                error("Could not load receipt details: " + ex.getMessage());
            }
        }

        private void requestSelectedRefund() {
            String receipt = selectedReceipt();
            if (receipt == null) return;
            int row = table.convertRowIndexToModel(table.getSelectedRow());
            String status = String.valueOf(model.getValueAt(row, 4));
            if (!"COMPLETED".equalsIgnoreCase(status)) {
                info("Only completed transactions can be refunded. Current status: " + status);
                return;
            }
            requestRefundWithAdminApproval(receipt);
            reload();
        }
    }

    // =========================================================================
    // 5. SALES & REPORTS PANEL (4 KPI Summary Cards + Structured Refund Modal)
    // =========================================================================
    private class ReportsPanel extends JPanel {
        private final DefaultTableModel model = new DefaultTableModel(
                new Object[]{"Receipt","Date","Cashier","Lines","Total","Tender","Change","Status"}, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        private final JTable table = new JTable(model);
        private final JLabel txCountLbl = new JLabel("0");
        private final JLabel grossSalesLbl = new JLabel("PHP 0.00");
        private final JLabel refundedSalesLbl = new JLabel("PHP 0.00");
        private final JLabel netSalesLbl = new JLabel("PHP 0.00");
        private final JTextField from = new JTextField(LocalDate.now().toString(), 10);
        private final JTextField to = new JTextField(LocalDate.now().toString(), 10);

        ReportsPanel() {
            setLayout(new BorderLayout(12, 12));
            setBackground(BG);
            setBorder(new EmptyBorder(18, 18, 18, 18));

            JPanel north = new JPanel(new BorderLayout(8, 8));
            north.setOpaque(false);
            JLabel heading = new JLabel("Sales & Reports");
            heading.setFont(new Font("SansSerif", Font.BOLD, 22));
            heading.setForeground(NAVY);

            JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
            filterBar.setOpaque(false);
            filterBar.add(new JLabel("From (YYYY-MM-DD):"));
            filterBar.add(from);
            filterBar.add(new JLabel("To:"));
            filterBar.add(to);
            JButton apply = new JButton("Apply filter");
            JButton today = new JButton("Today");
            JButton details = new JButton("View sale details");
            JButton refund = new JButton("Refund / void sale");
            filterBar.add(apply); filterBar.add(today); filterBar.add(details); filterBar.add(refund);

            north.add(heading, BorderLayout.NORTH);
            north.add(filterBar, BorderLayout.SOUTH);
            add(north, BorderLayout.NORTH);

            JPanel metrics = new JPanel(new GridLayout(1, 4, 12, 0));
            metrics.setOpaque(false);
            metrics.add(metricCard("Transactions", txCountLbl, NAVY));
            metrics.add(metricCard("Sales Before Refunds", grossSalesLbl, UIStyle.SUCCESS_FG));
            metrics.add(metricCard("Refunds Paid", refundedSalesLbl, UIStyle.DANGER_FG));
            metrics.add(metricCard("Net Cash Sales", netSalesLbl, UIStyle.TEAL_DARK));

            UIStyle.styleTable(table);
            UIStyle.applyStatusBadgeRenderer(table, 7);

            JPanel center = new JPanel(new BorderLayout(10, 10));
            center.setOpaque(false);
            center.add(metrics, BorderLayout.NORTH);
            center.add(new JScrollPane(table), BorderLayout.CENTER);
            add(center, BorderLayout.CENTER);

            apply.addActionListener(e -> reload());
            today.addActionListener(e -> {
                from.setText(LocalDate.now().toString());
                to.setText(LocalDate.now().toString());
                reload();
            });
            details.addActionListener(e -> showSaleDetails());
            refund.addActionListener(e -> refundSelectedSale());
            reload();
        }

        void reload() {
            if (!isAdmin()) return;

            try {
                LocalDate d1 = LocalDate.parse(from.getText().trim());
                LocalDate d2 = LocalDate.parse(to.getText().trim());
                if (d2.isBefore(d1)) throw new IllegalArgumentException("To date must not be before From date.");
                String sql = "SELECT s.receipt_no,s.created_at,u.username,COUNT(si.id) AS line_count,"
                        + "s.total,s.tender,s.change_amount,s.status "
                        + "FROM sales s JOIN users u ON s.user_id=u.id "
                        + "LEFT JOIN sale_items si ON s.id=si.sale_id "
                        + "WHERE DATE(s.created_at) BETWEEN ? AND ? GROUP BY s.id ORDER BY s.created_at DESC";
                String refundSql = "SELECT COALESCE(SUM(amount),0) FROM sale_reversals "
                        + "WHERE created_at >= ? AND created_at < DATE_ADD(?, INTERVAL 1 DAY)";
                BigDecimal gross = BigDecimal.ZERO;
                BigDecimal refunded;
                var rows = new java.util.ArrayList<Object[]>();
                try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(sql);
                        PreparedStatement refund = c.prepareStatement(refundSql)) {
                    ps.setDate(1, java.sql.Date.valueOf(d1));
                    ps.setDate(2, java.sql.Date.valueOf(d2));
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            BigDecimal rowTotal = rs.getBigDecimal("total");
                            String st = rs.getString("status");
                            rows.add(new Object[]{rs.getString("receipt_no"), rs.getTimestamp("created_at"),
                                    rs.getString("username"), rs.getInt("line_count"), rowTotal,
                                    rs.getBigDecimal("tender"), rs.getBigDecimal("change_amount"), st});
                            if ("COMPLETED".equals(st) || "REFUNDED".equals(st)) gross = gross.add(rowTotal);
                        }
                    }
                    refund.setDate(1, java.sql.Date.valueOf(d1));
                    refund.setDate(2, java.sql.Date.valueOf(d2));
                    try (ResultSet rs = refund.executeQuery()) {
                        rs.next();
                        refunded = rs.getBigDecimal(1);
                    }
                }
                model.setRowCount(0);
                rows.forEach(model::addRow);
                txCountLbl.setText(String.valueOf(rows.size()));
                grossSalesLbl.setText("PHP " + money(gross));
                refundedSalesLbl.setText("PHP " + money(refunded));
                netSalesLbl.setText("PHP " + money(gross.subtract(refunded)));
            } catch (Exception ex) { error("Report error: " + ex.getMessage()); }
        }

        private void showSaleDetails() {
            if (!isAdmin()) { info("You do not have permission to view sale details."); return; }
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) { info("Select a sale first."); return; }
            int row = table.convertRowIndexToModel(viewRow);
            String receipt = (String) model.getValueAt(row, 0);
            String sql = "SELECT product_name_snapshot,barcode_snapshot,unit_price,quantity,line_total,"
                    + "COALESCE(regular_unit_price, unit_price) AS regular_price, discount_percent "
                    + "FROM sale_items si JOIN sales s ON si.sale_id=s.id WHERE s.receipt_no=?";
            try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, receipt);
                try (ResultSet rs = ps.executeQuery()) {
                    StringBuilder b = new StringBuilder("Receipt: ").append(receipt).append("\n\n");
                    while (rs.next()) b.append(rs.getString(1)).append(" | ").append(rs.getString(2))
                            .append(" | ").append(rs.getInt(4)).append(" x PHP ").append(money(rs.getBigDecimal(3)))
                            .append(discountDescription(rs.getBigDecimal("regular_price"), rs.getBigDecimal("discount_percent")))
                            .append(" = PHP ").append(money(rs.getBigDecimal(5))).append("\n");
                    JTextArea area = new JTextArea(b.toString(), 16, 60);
                    area.setEditable(false);
                    area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
                    JOptionPane.showMessageDialog(this, new JScrollPane(area), "Sale Details", JOptionPane.PLAIN_MESSAGE);
                }
            } catch (SQLException ex) { error(ex.getMessage()); }
        }

        private void refundSelectedSale() {
            if (!isAdmin()) { info("Only an Admin can process a refund."); return; }
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) { info("Select a sale first."); return; }
            int row = table.convertRowIndexToModel(viewRow);
            String receipt = String.valueOf(model.getValueAt(row, 0));
            String status = String.valueOf(model.getValueAt(row, 7));
            if (!"COMPLETED".equalsIgnoreCase(status)) {
                info("Only completed sales can be refunded. This sale is currently " + status + ".");
                return;
            }

            String reason = promptRefundReason(receipt);
            if (reason == null) return;

            int confirm = JOptionPane.showConfirmDialog(this,
                    "Refund the full sale " + receipt + "?\n\n"
                    + "The sale will be marked REFUNDED and sold quantities will return to inventory.\n"
                    + "Reason: " + reason,
                    "Confirm Refund", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (confirm != JOptionPane.YES_OPTION) return;

            processRefund(receipt, reason, user.id(), user.id());
        }
    }

    private String promptRefundReason(String receipt) {
        JComboBox<String> presets = new JComboBox<>(new String[]{
                "Damaged / Defective Item",
                "Wrong Item Scanned",
                "Customer Changed Mind",
                "Pricing / Discount Error",
                "Other (Specify below)"
        });
        JTextField notes = new JTextField(24);
        JPanel panel = new JPanel(new GridLayout(0, 1, 6, 6));
        panel.setBorder(new EmptyBorder(4, 4, 4, 4));
        panel.add(new JLabel("Receipt: " + receipt));
        panel.add(new JLabel("Select Refund Reason:"));
        panel.add(presets);
        panel.add(new JLabel("Additional Details (optional):"));
        panel.add(notes);

        int res = JOptionPane.showConfirmDialog(this, panel,
                "Refund / Void Reason", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (res != JOptionPane.OK_OPTION) return null;

        String selected = String.valueOf(presets.getSelectedItem());
        String extra = notes.getText().trim();
        String combined = extra.isEmpty() ? selected : selected + " - " + extra;
        if (!checkRefundReasonLength(combined)) return null;
        return combined;
    }

    private void requestRefundWithAdminApproval() {
        requestRefundWithAdminApproval(null);
    }

    private void requestRefundWithAdminApproval(String preselectedReceipt) {
        if (isAdmin()) {
            info("Admins can process refunds from Sales & Reports.");
            return;
        }

        JTextField receiptField = new JTextField(preselectedReceipt == null ? "" : preselectedReceipt, 18);
        receiptField.setEditable(preselectedReceipt == null);
        JTextField reasonField = new JTextField(24);
        JPanel requestPanel = new JPanel(new GridLayout(0, 1, 5, 5));
        requestPanel.add(new JLabel("Receipt number:"));
        requestPanel.add(receiptField);
        requestPanel.add(new JLabel("Reason for refund / void:"));
        requestPanel.add(reasonField);
        int requestResult = JOptionPane.showConfirmDialog(this, requestPanel,
                "Cashier Refund / Void Request", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (requestResult != JOptionPane.OK_OPTION) return;

        String receipt = receiptField.getText().trim();
        String reason = reasonField.getText().trim();
        if (receipt.isEmpty() || reason.isEmpty()) {
            info("Receipt number and refund reason are required.");
            return;
        }
        if (!checkRefundReasonLength(reason)) return;

        try (Connection c = DB.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT status,user_id FROM sales WHERE receipt_no=?")) {
            ps.setString(1, receipt);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) { info("Receipt number was not found."); return; }
                if (rs.getInt("user_id") != user.id()) {
                    info("You can only request a refund for a sale made by your cashier account.");
                    return;
                }
                if (!"COMPLETED".equalsIgnoreCase(rs.getString("status"))) {
                    info("Only completed sales can be refunded. This sale is currently " + rs.getString("status") + ".");
                    return;
                }
            }
        } catch (SQLException ex) { error("Could not verify the sale: " + ex.getMessage()); return; }

        int confirm = JOptionPane.showConfirmDialog(this,
                "Request a full refund for receipt " + receipt + "?\n\n"
                + "An Admin must enter their credentials to authorize this action.\n\nReason: " + reason,
                "Confirm Refund Request", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (confirm != JOptionPane.YES_OPTION) return;

        Auth.User authorizer = promptForAdminAuthorization();
        if (authorizer == null) return;
        processRefund(receipt, reason, user.id(), authorizer.id());
    }

    private Auth.User promptForAdminAuthorization() {
        JTextField usernameField = new JTextField(18);
        JPasswordField passwordField = new JPasswordField(18);
        JPanel authPanel = new JPanel(new GridLayout(0, 1, 5, 5));
        authPanel.add(new JLabel("Admin username:"));
        authPanel.add(usernameField);
        authPanel.add(new JLabel("Admin password:"));
        authPanel.add(passwordField);

        int result = JOptionPane.showConfirmDialog(this, authPanel,
                "Admin Authorization Required", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return null;

        String username = usernameField.getText().trim();
        char[] passwordChars = passwordField.getPassword();
        if (username.isEmpty() || passwordChars.length == 0) {
            info("Admin username and password are required.");
            java.util.Arrays.fill(passwordChars, '\0');
            return null;
        }

        try {
            Auth.User authorizer = Auth.login(username, new String(passwordChars));
            if (authorizer == null || !"ADMIN".equalsIgnoreCase(authorizer.role())) {
                info("Authorization failed. Please enter valid credentials for an active Admin account.");
                return null;
            }
            return authorizer;
        } catch (Exception ex) {
            error("Could not verify Admin credentials: " + ex.getMessage());
            return null;
        } finally {
            java.util.Arrays.fill(passwordChars, '\0');
            passwordField.setText("");
        }
    }

    private boolean checkRefundReasonLength(String reason) {
        if (reason.codePointCount(0, reason.length()) <= 255) return true;
        info("The full refund reason must be 255 characters or fewer.");
        return false;
    }

    private void processRefund(String receipt, String reason, int requesterId, int authorizerId) {
        if (activeSessionId == null) {
            info("Open a drawer session before paying a cash refund.");
            return;
        }

        long refundSessionId = activeSessionId;
        BigDecimal amount;
        BigDecimal expectedCash;
        Connection c = null;
        try {
            c = DB.getConnection();
            c.setAutoCommit(false);
            lockTerminal(c);
            BigDecimal available = requireOpeningFloat(c, refundSessionId)
                    .add(drawerActivity(c, refundSessionId).netCash());

            long saleId;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id,total,status FROM sales WHERE receipt_no=? AND terminal_id=? FOR UPDATE")) {
                ps.setString(1, receipt);
                ps.setInt(2, TERMINAL_ID);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new SQLException("Sale receipt was not found.");
                    saleId = rs.getLong("id");
                    amount = rs.getBigDecimal("total");
                    if (!"COMPLETED".equalsIgnoreCase(rs.getString("status")))
                        throw new SQLException("This sale has already been refunded or voided.");
                }
            }

            if (amount.signum() > 0 && amount.compareTo(available) > 0) {
                throw new SQLException("Not enough cash in the drawer to pay this refund. Available: PHP " + money(available));
            }

            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO sale_reversals(sale_id,session_id,requester_id,authorizer_id,amount,reason) "
                    + "VALUES(?,?,?,?,?,?)")) {
                ps.setLong(1, saleId);
                ps.setLong(2, refundSessionId);
                ps.setInt(3, requesterId);
                ps.setInt(4, authorizerId);
                ps.setBigDecimal(5, amount);
                ps.setString(6, reason);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT product_id,product_name_snapshot,quantity FROM sale_items WHERE sale_id=? ORDER BY product_id")) {
                ps.setLong(1, saleId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int productId = rs.getInt("product_id");
                        int quantity = rs.getInt("quantity");
                        String productName = rs.getString("product_name_snapshot");

                        try (PreparedStatement update = c.prepareStatement(
                                "UPDATE products SET stock=stock+?,version=version+1 WHERE id=?")) {
                            update.setInt(1, quantity);
                            update.setInt(2, productId);
                            if (update.executeUpdate() != 1)
                                throw new SQLException("Could not restore stock for " + productName + ".");
                        }

                        try (PreparedStatement movement = c.prepareStatement(
                                "INSERT INTO stock_movements(product_id,user_id,sale_id,movement_type,quantity_delta,reason) "
                                + "VALUES(?,?,?,'RETURN',?,?)")) {
                            movement.setInt(1, productId);
                            movement.setInt(2, requesterId);
                            movement.setLong(3, saleId);
                            movement.setInt(4, quantity);
                            movement.setString(5, "Refund of receipt " + receipt + " (authorized by user ID "
                                    + authorizerId + ")");
                            movement.executeUpdate();
                        }
                    }
                }
            }

            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE sales SET status='REFUNDED' WHERE id=? AND status='COMPLETED'")) {
                ps.setLong(1, saleId);
                if (ps.executeUpdate() != 1)
                    throw new SQLException("Sale status changed before the refund could be completed.");
            }

            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO audit_logs(user_id,terminal_id,action,details) VALUES(?,?,'REFUND_SALE',?)")) {
                ps.setInt(1, authorizerId);
                ps.setInt(2, TERMINAL_ID);
                ps.setString(3, "Refunded receipt " + receipt + " for PHP " + amount
                        + ". Requested by user ID " + requesterId + "; authorized by user ID "
                        + authorizerId + ". Paid from session #" + refundSessionId + ". Reason: " + reason);
                ps.executeUpdate();
            }

            expectedCash = available.subtract(amount);
            c.commit();
        } catch (Exception ex) {
            if (c != null) {
                try { c.rollback(); } catch (SQLException rollbackEx) { ex.addSuppressed(rollbackEx); }
            }
            if (ex instanceof SessionUnavailable) endLocalSession();
            error("Refund was not completed: " + ex.getMessage());
            return;
        } finally {
            if (c != null) {
                try { c.close(); } catch (SQLException closeEx) { closeEx.printStackTrace(); }
            }
        }
        info("Sale " + receipt + " was successfully refunded."
                + "\nCash paid out: PHP " + money(amount)
                + "\nExpected cash in this drawer: PHP " + money(expectedCash)
                + "\nInventory quantities have been restored.");
        reportsPanel.reload();
        cashierPanel.reloadProductCards();
    }

    // =========================================================================
    // 6. AUDIT LOGS PANEL (Status Pills on Action Column)
    // =========================================================================
    private class AuditLogsPanel extends JPanel {
        private final DefaultTableModel model = new DefaultTableModel(
                new Object[]{"ID", "Date & Time", "User", "Terminal", "Action", "Details"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
            @Override public Class<?> getColumnClass(int column) {
                return column == 0 ? Long.class : Object.class;
            }
        };
        private final JTable table = new JTable(model);
        private final JTextField from = new JTextField(LocalDate.now().minusDays(30).toString(), 10);
        private final JTextField to = new JTextField(LocalDate.now().toString(), 10);
        private final JComboBox<String> actionFilter = new JComboBox<>(new String[]{"ALL"});
        private final JLabel summary = new JLabel("Audit activity");

        AuditLogsPanel() {
            setLayout(new BorderLayout(12, 12));
            setBackground(BG);
            setBorder(new EmptyBorder(18, 18, 18, 18));

            JPanel north = new JPanel(new BorderLayout(8, 8));
            north.setOpaque(false);
            JLabel heading = new JLabel("System Audit Logs");
            heading.setFont(new Font("SansSerif", Font.BOLD, 22));
            heading.setForeground(NAVY);

            JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
            top.setOpaque(false);
            top.add(new JLabel("From (YYYY-MM-DD):"));
            top.add(from);
            top.add(new JLabel("To:"));
            top.add(to);
            top.add(new JLabel("Action:"));
            actionFilter.setPreferredSize(new Dimension(175, 32));
            top.add(actionFilter);

            JButton apply = new JButton("Apply filter");
            JButton today = new JButton("Today");
            JButton refresh = new JButton("Refresh");
            top.add(apply);
            top.add(today);
            top.add(refresh);

            north.add(heading, BorderLayout.NORTH);
            north.add(top, BorderLayout.SOUTH);
            add(north, BorderLayout.NORTH);

            UIStyle.styleTable(table);
            UIStyle.applyStatusBadgeRenderer(table, 4);
            table.setAutoCreateRowSorter(true);
            table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            table.getColumnModel().getColumn(0).setPreferredWidth(55);
            table.getColumnModel().getColumn(1).setPreferredWidth(155);
            table.getColumnModel().getColumn(2).setPreferredWidth(110);
            table.getColumnModel().getColumn(3).setPreferredWidth(80);
            table.getColumnModel().getColumn(4).setPreferredWidth(160);
            table.getColumnModel().getColumn(5).setPreferredWidth(430);
            add(new JScrollPane(table), BorderLayout.CENTER);

            summary.setFont(new Font("SansSerif", Font.BOLD, 12));
            summary.setForeground(MUTED);
            add(summary, BorderLayout.SOUTH);

            apply.addActionListener(e -> reload());
            refresh.addActionListener(e -> reload());
            today.addActionListener(e -> {
                from.setText(LocalDate.now().toString());
                to.setText(LocalDate.now().toString());
                reload();
            });
            reload();
        }

        private void loadActionFilters(Connection connection) throws SQLException {
            String selected = (String) actionFilter.getSelectedItem();
            DefaultComboBoxModel<String> choices = new DefaultComboBoxModel<>(new String[]{"ALL"});
            String sql = "SELECT DISTINCT action FROM audit_logs ORDER BY action";
            try (PreparedStatement ps = connection.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) choices.addElement(rs.getString("action"));
            }
            if (choices.getIndexOf(selected) >= 0) choices.setSelectedItem(selected);
            actionFilter.setModel(choices);
        }

        void reload() {
            if (!isAdmin()) {
                summary.setText("You do not have permission to view audit logs.");
                return;
            }

            try {
                LocalDate start = LocalDate.parse(from.getText().trim());
                LocalDate end = LocalDate.parse(to.getText().trim());
                if (end.isBefore(start)) throw new IllegalArgumentException("To date must not be before From date.");
                String sql = "SELECT al.id, al.created_at, u.username, t.code, al.action, al.details "
                        + "FROM audit_logs al LEFT JOIN users u ON al.user_id=u.id "
                        + "LEFT JOIN terminals t ON al.terminal_id=t.id "
                        + "WHERE DATE(al.created_at) BETWEEN ? AND ? "
                        + "AND (?='ALL' OR al.action=?) ORDER BY al.created_at DESC, al.id DESC LIMIT 1000";
                var rows = new java.util.ArrayList<Object[]>();
                try (Connection c = DB.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                    loadActionFilters(c);
                    String selectedAction = (String) actionFilter.getSelectedItem();
                    ps.setDate(1, java.sql.Date.valueOf(start));
                    ps.setDate(2, java.sql.Date.valueOf(end));
                    ps.setString(3, selectedAction);
                    ps.setString(4, selectedAction);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            rows.add(new Object[]{rs.getLong("id"), rs.getTimestamp("created_at"),
                                    rs.getString("username") == null ? "(unknown)" : rs.getString("username"),
                                    rs.getString("code"), rs.getString("action"),
                                    rs.getString("details")});
                        }
                    }
                }
                model.setRowCount(0);
                rows.forEach(model::addRow);
                summary.setText("Audit records: " + rows.size() + "  •  Maximum displayed: 1,000");
            } catch (Exception ex) {
                error("Audit log error: " + ex.getMessage());
            }
        }
    }

    private class ReceiptDialog extends JDialog {
        ReceiptDialog(JFrame owner, String receiptNumber, String receipt) {
            super(owner, "Transaction Receipt", true);
            JTextArea area = new JTextArea(receipt, 24, 42);
            area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            area.setEditable(false);
            area.setBorder(new EmptyBorder(12, 14, 12, 14));

            JButton save = new JButton("Save .txt");
            JButton print = new JButton("Print Receipt");
            JButton close = new JButton("Done");
            UIStyle.styleButton(print, NAVY, Color.WHITE);
            UIStyle.styleButton(save, new Color(241, 245, 249), INK);
            UIStyle.styleButton(close, ORANGE, INK);

            save.addActionListener(e -> {
                JFileChooser chooser = new JFileChooser();
                chooser.setSelectedFile(new java.io.File(receiptNumber + ".txt"));
                if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                    try {
                        Path destination = chooser.getSelectedFile().toPath();
                        try {
                            Files.writeString(destination, area.getText(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                        } catch (FileAlreadyExistsException ex) {
                            int answer = JOptionPane.showConfirmDialog(this,
                                    "Replace the existing file " + destination.getFileName() + "?",
                                    "Replace receipt file?", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                            if (answer != JOptionPane.YES_OPTION) return;
                            Files.writeString(destination, area.getText(), StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
                        }
                        JOptionPane.showMessageDialog(this, "Receipt saved.");
                    } catch (Exception ex) { error("Could not save receipt: " + ex.getMessage()); }
                }
            });
            print.addActionListener(e -> {
                try { area.print(); }
                catch (Exception ex) { error("Printing failed: " + ex.getMessage()); }
            });
            close.addActionListener(e -> dispose());

            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));
            buttons.setBackground(Color.WHITE);
            buttons.add(save);
            buttons.add(print);
            buttons.add(close);
            add(new JScrollPane(area), BorderLayout.CENTER);
            add(buttons, BorderLayout.SOUTH);
            pack();
            setLocationRelativeTo(owner);
        }
    }
}



