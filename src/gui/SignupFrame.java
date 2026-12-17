package gui;

import javax.swing.*;
import java.awt.*;
import service.UserService;
import model.User;

public class SignupFrame extends JFrame {

    private UserService userService = new UserService();

    public SignupFrame() {

        setTitle("She Instagram - Sign Up");
        setSize(450, 670);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);

        JPanel panel = new JPanel(null);
        panel.setBackground(Color.WHITE);

        JLabel heading = new JLabel("Create Account");
        heading.setFont(new Font("Arial", Font.BOLD, 28));
        heading.setBounds(110, 20, 280, 40);
        panel.add(heading);

        JLabel nameLabel = new JLabel("Full Name");
        nameLabel.setBounds(50, 75, 300, 20);
        panel.add(nameLabel);

        JTextField nameField = new JTextField();
        nameField.setBounds(50, 100, 330, 35);
        panel.add(nameField);

        JLabel usernameLabel = new JLabel("Username");
        usernameLabel.setBounds(50, 145, 300, 20);
        panel.add(usernameLabel);

        JTextField usernameField = new JTextField();
        usernameField.setBounds(50, 170, 330, 35);
        panel.add(usernameField);

        JLabel emailLabel = new JLabel("Email");
        emailLabel.setBounds(50, 215, 300, 20);
        panel.add(emailLabel);

        JTextField emailField = new JTextField();
        emailField.setBounds(50, 240, 330, 35);
        panel.add(emailField);

        JLabel cnicLabel = new JLabel("CNIC / B-Form (13 digits - Female Verification)");
        cnicLabel.setBounds(50, 285, 330, 20);
        panel.add(cnicLabel);

        JTextField cnicField = new JTextField();
        cnicField.setToolTipText("e.g., 42101-1234567-2");
        cnicField.setBounds(50, 310, 330, 35);
        panel.add(cnicField);

        JLabel passwordLabel = new JLabel("Password");
        passwordLabel.setBounds(50, 355, 300, 20);
        panel.add(passwordLabel);

        JPasswordField passwordField = new JPasswordField();
        passwordField.setBounds(50, 380, 260, 35);
        panel.add(passwordField);

        JButton showPassword = new JButton("SHOW");
        showPassword.setFont(new Font("Arial", Font.BOLD, 10));
        showPassword.setBounds(315, 380, 65, 35);
        panel.add(showPassword);

        JLabel confirmLabel = new JLabel("Confirm Password");
        confirmLabel.setBounds(50, 425, 300, 20);
        panel.add(confirmLabel);

        JPasswordField confirmField = new JPasswordField();
        confirmField.setBounds(50, 450, 260, 35);
        panel.add(confirmField);

        JButton showConfirm = new JButton("SHOW");
        showConfirm.setFont(new Font("Arial", Font.BOLD, 10));
        showConfirm.setBounds(315, 450, 65, 35);
        panel.add(showConfirm);

        char p1 = passwordField.getEchoChar();
        char p2 = confirmField.getEchoChar();

        showPassword.addActionListener(e -> {
            if (passwordField.getEchoChar() == 0) {
                passwordField.setEchoChar(p1);
                showPassword.setText("SHOW");
            } else {
                passwordField.setEchoChar((char) 0);
                showPassword.setText("HIDE");
            }
        });

        showConfirm.addActionListener(e -> {
            if (confirmField.getEchoChar() == 0) {
                confirmField.setEchoChar(p2);
                showConfirm.setText("SHOW");
            } else {
                confirmField.setEchoChar((char) 0);
                showConfirm.setText("HIDE");
            }
        });

        JButton signupButton = new JButton("Create Account");
        signupButton.setBounds(50, 510, 330, 40);
        panel.add(signupButton);

        JButton loginButton = new JButton("Already have an account? Log In");
        loginButton.setBounds(50, 565, 330, 30);
        panel.add(loginButton);

        signupButton.addActionListener(e -> {
            String name = nameField.getText().trim();
            String username = usernameField.getText().trim();
            String email = emailField.getText().trim();
            String cnic = cnicField.getText().trim();
            String password = new String(passwordField.getPassword());
            String confirm = new String(confirmField.getPassword());

            if (name.isEmpty() || username.isEmpty() || email.isEmpty()
                    || cnic.isEmpty() || password.isEmpty() || confirm.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please fill all fields!");
                return;
            }

            if (!email.matches("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
                JOptionPane.showMessageDialog(this, "Enter a valid email!");
                return;
            }

            String digitsOnly = cnic.replaceAll("-", "");
            if (!digitsOnly.matches("\\d{13}")) {
                JOptionPane.showMessageDialog(this, "CNIC / B-Form must be exactly 13 digits!");
                return;
            }

            if (!userService.isValidFemaleCnic(cnic)) {
                JOptionPane.showMessageDialog(this,
                        "Registration Denied: She Instagram is exclusively for females!",
                        "Gender Verification Failed", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (!password.equals(confirm)) {
                JOptionPane.showMessageDialog(this, "Passwords do not match!");
                return;
            }

            User user = new User(name, username, email, password, cnic);
            if (userService.registerUser(user)) {
                JOptionPane.showMessageDialog(this, "Account created successfully!");
                new LoginFrame();
                dispose();
            } else {
                JOptionPane.showMessageDialog(this, "Username, Email, or CNIC already exists!");
            }
        });

        loginButton.addActionListener(e -> {
            new LoginFrame();
            dispose();
        });

        add(panel);
        setVisible(true);
    }
}