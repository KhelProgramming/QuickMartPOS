package com.quickmart.pos;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

public class LoginFrame extends JFrame {

    private final JTextField username = new JTextField("cashier", 20);
    private final JPasswordField password = new JPasswordField(20);

    public LoginFrame() {
        setTitle("QuickMart POS | Sign in");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(450, 440);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(UIStyle.BG);

        UIStyle.RoundedPanel card = new UIStyle.RoundedPanel(20);
        card.setBorder(new EmptyBorder(32, 36, 32, 36));
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));

        JPanel brandRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        brandRow.setOpaque(false);
        brandRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel icon = new JLabel("🛒");
        icon.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 28));
        JLabel brand = new JLabel("QUICKMART");
        brand.setFont(new Font("SansSerif", Font.BOLD, 24));
        brand.setForeground(UIStyle.TEAL);
        brandRow.add(icon);
        brandRow.add(brand);

        JLabel subtitle = new JLabel("Grocery Point of Sale System  •  Terminal 1");
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 12));
        subtitle.setForeground(UIStyle.MUTED);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        card.add(brandRow);
        card.add(Box.createVerticalStrut(4));
        card.add(subtitle);
        card.add(Box.createVerticalStrut(24));

        card.add(fieldLabel("Username"));
        card.add(Box.createVerticalStrut(6));
        styleInput(username);
        card.add(username);

        card.add(Box.createVerticalStrut(14));

        card.add(fieldLabel("Password"));
        card.add(Box.createVerticalStrut(6));
        styleInput(password);
        char defaultEcho = password.getEchoChar();
        card.add(password);

        JCheckBox showPassword = new JCheckBox("Show password");
        showPassword.setOpaque(false);
        showPassword.setFont(new Font("SansSerif", Font.PLAIN, 11));
        showPassword.setForeground(UIStyle.MUTED);
        showPassword.setAlignmentX(Component.LEFT_ALIGNMENT);
        showPassword.addActionListener(e ->
                password.setEchoChar(showPassword.isSelected() ? (char) 0 : defaultEcho));
        card.add(Box.createVerticalStrut(6));
        card.add(showPassword);

        card.add(Box.createVerticalStrut(20));

        JButton signIn = new JButton("Sign in to POS");
        UIStyle.styleButton(signIn, UIStyle.TEAL, Color.WHITE);
        signIn.setFont(new Font("SansSerif", Font.BOLD, 14));
        signIn.setAlignmentX(Component.LEFT_ALIGNMENT);
        signIn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        signIn.setPreferredSize(new Dimension(320, 44));

        signIn.getModel().addChangeListener(e -> {
            ButtonModel m = signIn.getModel();
            signIn.setBackground((m.isRollover() || m.isPressed())
                    ? UIStyle.TEAL_DARK : UIStyle.TEAL);
        });

        signIn.addActionListener(e -> doLogin());
        password.addActionListener(e -> doLogin());
        card.add(signIn);

        card.add(Box.createVerticalStrut(16));
        JLabel hint = new JLabel("Demo accounts:  cashier / cashier123   •   admin / admin123");
        hint.setFont(new Font("SansSerif", Font.PLAIN, 11));
        hint.setForeground(UIStyle.MUTED);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(hint);

        outer.add(card);
        setContentPane(outer);
    }

    private void styleInput(JTextField field) {
        field.setFont(new Font("SansSerif", Font.PLAIN, 13));
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        field.setPreferredSize(new Dimension(320, 40));
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UIStyle.BORDER),
                new EmptyBorder(8, 12, 8, 12)));
    }

    private JLabel fieldLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("SansSerif", Font.BOLD, 12));
        label.setForeground(UIStyle.INK);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private void logLoginAttempt(Integer userId, String action, String details) {
        String sql = "INSERT INTO audit_logs(user_id,terminal_id,action,details) VALUES(?,?,?,?)";
        try (java.sql.Connection c = DB.getConnection();
             java.sql.PreparedStatement ps = c.prepareStatement(sql)) {
            if (userId == null) {
                ps.setNull(1, java.sql.Types.INTEGER);
            } else {
                ps.setInt(1, userId);
            }
            ps.setInt(2, 1);
            ps.setString(3, action);
            ps.setString(4, details);
            ps.executeUpdate();
        } catch (java.sql.SQLException ex) {
            ex.printStackTrace();
        }
    }

    private void doLogin() {
        try {
            Auth.User user = Auth.login(
                username.getText(),
                new String(password.getPassword())
            );

            if (user == null) {
                logLoginAttempt(null, "LOGIN_FAILED", "Failed login attempt for username: "
                        + username.getText().trim());
                JOptionPane.showMessageDialog(
                    this,
                    "Incorrect username/password or inactive account.",
                    "Sign in failed",
                    JOptionPane.WARNING_MESSAGE
                );
                return;
            }

            POSFrame posFrame = new POSFrame(user);
            logLoginAttempt(user.id(), "LOGIN_SUCCESS", "User " + user.username() + " logged in.");
            posFrame.setVisible(true);
            dispose();

        } catch (Exception ex) {
            JOptionPane.showMessageDialog(
                this,
                ex.getMessage(),
                "Login error",
                JOptionPane.ERROR_MESSAGE
            );
        }
    }
}