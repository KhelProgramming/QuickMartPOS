package com.quickmart.pos;

import java.awt.*;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;

public final class UIStyle {
    private UIStyle() {}

    // Unified QuickMart Palette
    public static final Color TEAL = new Color(10, 103, 124);
    public static final Color TEAL_DARK = new Color(7, 80, 97);
    public static final Color TEAL_SOFT = new Color(224, 242, 246);
    public static final Color GOLD = new Color(244, 197, 66);
    public static final Color GOLD_HOVER = new Color(234, 182, 42);
    public static final Color BG = new Color(241, 245, 248);
    public static final Color CARD_BG = Color.WHITE;
    public static final Color BORDER = new Color(222, 230, 236);
    public static final Color INK = new Color(24, 38, 44);
    public static final Color MUTED = new Color(71, 85, 105);

    public static final Color SUCCESS_BG = new Color(220, 252, 231);
    public static final Color SUCCESS_FG = new Color(22, 101, 52);
    public static final Color WARN_BG = new Color(254, 243, 199);
    public static final Color WARN_FG = new Color(180, 83, 9);
    public static final Color DANGER_BG = new Color(254, 226, 226);
    public static final Color DANGER_FG = new Color(185, 28, 28);

    public static void installDefaults() {
        UIManager.put("Panel.background", BG);
        UIManager.put("OptionPane.background", Color.WHITE);
        UIManager.put("OptionPane.messageAreaBackground", Color.WHITE);
        UIManager.put("OptionPane.messageForeground", INK);
        UIManager.put("Label.foreground", INK);
        UIManager.put("Button.foreground", INK);
        UIManager.put("Button.background", Color.WHITE);
        UIManager.put("Button.disabledText", MUTED);
        UIManager.put("CheckBox.foreground", INK);
        UIManager.put("ComboBox.foreground", INK);
        UIManager.put("ComboBox.background", Color.WHITE);
        UIManager.put("ComboBox.selectionForeground", TEAL_DARK);
        UIManager.put("ComboBox.selectionBackground", TEAL_SOFT);
        for (String type : new String[]{"TextField", "FormattedTextField", "PasswordField", "TextArea"}) {
            UIManager.put(type + ".foreground", INK);
            UIManager.put(type + ".background", Color.WHITE);
            UIManager.put(type + ".caretForeground", INK);
            UIManager.put(type + ".inactiveForeground", MUTED);
            UIManager.put(type + ".selectionForeground", TEAL_DARK);
            UIManager.put(type + ".selectionBackground", TEAL_SOFT);
        }
        UIManager.put("Button.font", new Font("SansSerif", Font.BOLD, 12));
        UIManager.put("Label.font", new Font("SansSerif", Font.PLAIN, 12));
        UIManager.put("TextField.font", new Font("SansSerif", Font.PLAIN, 13));
        UIManager.put("Table.font", new Font("SansSerif", Font.PLAIN, 12));
        UIManager.put("TableHeader.font", new Font("SansSerif", Font.BOLD, 11));
    }

    /** Rounded white container card with a clean 1px border. */
    public static class RoundedPanel extends JPanel {
        private final int radius;
        private Color borderColor;

        public RoundedPanel(int radius) {
            this(radius, BORDER);
        }

        public RoundedPanel(int radius, Color borderColor) {
            this.radius = radius;
            this.borderColor = borderColor;
            setOpaque(false);
            setBackground(CARD_BG);
        }

        public void setBorderColor(Color borderColor) {
            this.borderColor = borderColor;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getBackground());
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Pill-shaped badge label for prices, stock levels, and session status. */
    public static class PillLabel extends JLabel {
        private Color pillBg;
        private Color pillFg;

        public PillLabel(String text, Color bg, Color fg) {
            super(text, SwingConstants.CENTER);
            this.pillBg = bg;
            this.pillFg = fg;
            setOpaque(false);
            setFont(new Font("SansSerif", Font.BOLD, 11));
            setForeground(fg);
            setBorder(new EmptyBorder(4, 10, 4, 10));
        }

        public void setPillColors(Color bg, Color fg) {
            this.pillBg = bg;
            this.pillFg = fg;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(pillBg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Styles a JTable with zebra rows, comfortable row height, and clean headers. */
    public static void styleTable(JTable table) {
        table.setRowHeight(34);
        table.setFont(new Font("SansSerif", Font.PLAIN, 12));
        table.setForeground(INK);
        table.setBackground(Color.WHITE);
        table.setSelectionBackground(TEAL_SOFT);
        table.setSelectionForeground(TEAL_DARK);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(new Color(238, 242, 246));
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setFillsViewportHeight(true);

        table.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 11));
        table.getTableHeader().setBackground(new Color(248, 250, 252));
        table.getTableHeader().setForeground(MUTED);
        table.getTableHeader().setPreferredSize(new Dimension(0, 38));
        table.getTableHeader().setReorderingAllowed(false);

        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                JLabel c = (JLabel) super.getTableCellRendererComponent(
                        t, value, isSelected, hasFocus, row, column);
                c.setBorder(new EmptyBorder(0, 10, 0, 10));
                if (!isSelected) {
                    c.setBackground(row % 2 == 0 ? Color.WHITE : new Color(249, 251, 252));
                    c.setForeground(INK);
                }
                if (value instanceof BigDecimal bd) {
                    c.setHorizontalAlignment(SwingConstants.RIGHT);
                    c.setText(new DecimalFormat("#,##0.00").format(bd));
                } else if (value instanceof Number) {
                    c.setHorizontalAlignment(SwingConstants.RIGHT);
                } else {
                    c.setHorizontalAlignment(SwingConstants.LEFT);
                }
                return c;
            }
        };
        table.setDefaultRenderer(Object.class, renderer);
        table.setDefaultRenderer(Number.class, renderer);
    }

    /** Renders status/alert/action columns as colored pill badges inside JTables. */
    public static void applyStatusBadgeRenderer(JTable table, int columnIndex) {
        table.getColumnModel().getColumn(columnIndex).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                JPanel wrapper = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 5));
                wrapper.setBackground(isSelected
                        ? TEAL_SOFT
                        : (row % 2 == 0 ? Color.WHITE : new Color(249, 251, 252)));

                String text = value == null ? "" : value.toString();
                if ("true".equalsIgnoreCase(text)) text = "ACTIVE";
                if ("false".equalsIgnoreCase(text)) text = "INACTIVE";

                Color bg = new Color(241, 245, 249);
                Color fg = INK;
                String upper = text.toUpperCase();

                if (upper.contains("COMPLETE") || upper.contains("SUCCESS")
                        || upper.equals("ACTIVE") || upper.equals("OPEN")) {
                    bg = SUCCESS_BG;
                    fg = SUCCESS_FG;
                } else if (upper.contains("LOW") || upper.contains("ADJUST")
                        || upper.contains("UPDATE") || upper.contains("SESSION")) {
                    bg = WARN_BG;
                    fg = WARN_FG;
                } else if (upper.contains("OUT") || upper.contains("REFUND")
                        || upper.contains("FAIL") || upper.contains("DEACTIVATE")
                        || upper.equals("INACTIVE") || upper.equals("CLOSED")) {
                    bg = DANGER_BG;
                    fg = DANGER_FG;
                } else if (upper.contains("ADD") || upper.contains("LOGOUT")) {
                    bg = TEAL_SOFT;
                    fg = TEAL_DARK;
                }

                PillLabel pill = new PillLabel(text, bg, fg);
                pill.setFont(new Font("SansSerif", Font.BOLD, 10));
                pill.setBorder(new EmptyBorder(3, 9, 3, 9));
                wrapper.add(pill);
                return wrapper;
            }
        });
    }

    public static void styleButton(JButton button, Color bg, Color fg) {
        button.setBackground(bg);
        button.setForeground(fg);
        button.setFont(new Font("SansSerif", Font.BOLD, 12));
        button.setFocusPainted(false);
        button.setOpaque(true);
        button.setContentAreaFilled(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(new EmptyBorder(8, 14, 8, 14));
    }
}



