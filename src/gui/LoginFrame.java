package gui;

import javax.swing.*;
import java.awt.*;
import service.UserService;

public class LoginFrame extends JFrame {

    private UserService userService = new UserService();

    public LoginFrame() {
        setTitle("She Instagram - Login");
        setSize(420, 560);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel panel = new JPanel(null);
        panel.setBackground(Theme.BG_LIGHT);

        JLabel heading = new JLabel("She Instagram", SwingConstants.CENTER);
        heading.setFont(Theme.TITLE_FONT);
        heading.setForeground(Theme.PRIMARY_PINK);
        heading.setBounds(40, 30, 340, 45);
        panel.add(heading);

        JLabel sub = new JLabel("Women-Only Safe Social Space", SwingConstants.CENTER);
        sub.setFont(new Font("Arial", Font.ITALIC, 13));
        sub.setForeground(Theme.SECONDARY_PURPLE);
        sub.setBounds(40, 75, 340, 25);
        panel.add(sub);

        JLabel userLabel = new JLabel("Username, Email, or CNIC");
        userLabel.setFont(Theme.SUBTITLE_FONT);
        userLabel.setForeground(Theme.TEXT_DARK);
        userLabel.setBounds(50, 120, 310, 25);
        panel.add(userLabel);

        JTextField identifierField = new JTextField();
        Theme.styleTextField(identifierField);
        identifierField.setBounds(50, 150, 310, 40);
        panel.add(identifierField);

        JLabel passLabel = new JLabel("Password");
        passLabel.setFont(Theme.SUBTITLE_FONT);
        passLabel.setForeground(Theme.TEXT_DARK);
        passLabel.setBounds(50, 205, 300, 25);
        panel.add(passLabel);

        JPasswordField password = new JPasswordField();
        Theme.styleTextField(password);
        password.setBounds(50, 235, 245, 40);
        panel.add(password);

        char echo = password.getEchoChar();

        JButton eyeButton = Theme.secondaryButton("SHOW");
        eyeButton.setBounds(300, 235, 60, 40);
        eyeButton.setFont(new Font("Arial", Font.BOLD, 10));
        panel.add(eyeButton);

        eyeButton.addActionListener(e -> {
            if (password.getEchoChar() == 0) {
                password.setEchoChar(echo);
                eyeButton.setText("SHOW");
            } else {
                password.setEchoChar((char) 0);
                eyeButton.setText("HIDE");
            }
        });

        JButton loginButton = new JButton("Log In");
        loginButton.setBackground(new Color(225, 48, 108));
        loginButton.setForeground(Color.WHITE);
        loginButton.setFont(new Font("Arial", Font.BOLD, 14));
        loginButton.setFocusPainted(false);
        loginButton.setBounds(50, 300, 310, 42);
        panel.add(loginButton);

        JButton forgotButton = new JButton("Forgot Password? Reset via Email & CNIC");
        forgotButton.setFont(new Font("Arial", Font.BOLD, 12));
        forgotButton.setForeground(Theme.SECONDARY_PURPLE);
        forgotButton.setBackground(Theme.BG_LIGHT);
        forgotButton.setBorderPainted(false);
        forgotButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        forgotButton.setBounds(50, 355, 310, 30);
        panel.add(forgotButton);

        JButton signupButton = Theme.secondaryButton("Create New Account (Females Only)");
        signupButton.setBounds(50, 405, 310, 40);
        panel.add(signupButton);

        loginButton.addActionListener(e -> {
            try {
                String inputId = identifierField.getText().trim();
                String pass = new String(password.getPassword());

                if (inputId.isEmpty() || pass.isEmpty()) {
                    JOptionPane.showMessageDialog(this, "Please enter Username/Email/CNIC and password!");
                    return;
                }

                String matchedUsername = userService.authenticateAndGetUsername(inputId, pass);
                if (matchedUsername != null) {
                    new HomeFrame(matchedUsername);
                    dispose();
                } else {
                    JOptionPane.showMessageDialog(this, "Invalid credentials or password! Check users.txt or reset password.");
                }
            } catch (Exception ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(this, "Error opening Home: " + ex.getMessage());
            }
        });

        forgotButton.addActionListener(e -> openResetPasswordDialog());

        signupButton.addActionListener(e -> {
            new SignupFrame();
            dispose();
        });

        add(panel);
        setVisible(true);
    }

    private void openResetPasswordDialog() {
        JTextField emailField = new JTextField();
        JTextField cnicField = new JTextField();
        JPasswordField newPassField = new JPasswordField();

        Object[] fields = {
                "Registered Email:", emailField,
                "Registered CNIC / B-Form (13 digits):", cnicField,
                "New Password:", newPassField
        };

        int option = JOptionPane.showConfirmDialog(this, fields, "Reset Password", JOptionPane.OK_CANCEL_OPTION);
        if (option == JOptionPane.OK_OPTION) {
            String email = emailField.getText().trim();
            String cnic = cnicField.getText().trim();
            String newPass = new String(newPassField.getPassword());

            if (email.isEmpty() || cnic.isEmpty() || newPass.isEmpty()) {
                JOptionPane.showMessageDialog(this, "All fields are required!");
                return;
            }

            if (userService.resetPassword(email, cnic, newPass)) {
                JOptionPane.showMessageDialog(this, "Password reset successfully! You can now log in.");
            } else {
                JOptionPane.showMessageDialog(this, "Email and CNIC do not match any account!", "Verification Failed", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}